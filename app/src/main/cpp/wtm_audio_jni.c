#include <jni.h>
#include <limits.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <math.h>

#define STB_VORBIS_HEADER_ONLY
#include "stb_vorbis.c"

#define WTM_MODE_PCM16  2
#define WTM_MODE_FADPCM 16

#define FADPCM_FRAME_BYTES       140
#define FADPCM_SAMPLES_PER_FRAME 256

#define WTM_MAX_CHANNELS      16
#define WTM_MAX_TOTAL_SAMPLES (128 * 1024 * 1024)
#define WTM_MAX_OUTPUT_BYTES  (256 * 1024 * 1024)

static const int32_t FADPCM_COEF1[8] = { 0, 60, 122, 115, 98, 0, 0, 0 };
static const int32_t FADPCM_COEF2[8] = { 0,  0,  60,  52, 55, 0, 0, 0 };

static const float TARGET_ACTIVE_RMS      = 0.211f;  // ~ -13.5 dBFS
static const float SILENCE_GATE_AMPLITUDE = 0.0056f; // ~ -45 dBFS
static const float MIN_MEANINGFUL_RMS     = 0.004f;  // ~ -48 dBFS
static const float AUTO_MIN_GAIN_DB       = -3.0f;
static const float AUTO_MAX_GAIN_DB       = 12.0f;

static const float LIMITER_THRESHOLD      = 0.78f;
static const float LIMITER_CEILING        = 0.90f;  // ~ -0.92 dBFS headroom to prevent post-FADPCM clipping
static const float LIMITER_HEADROOM       = 0.12f;

static inline void write_s16_le(uint8_t *dst, size_t offset, int32_t v) {
    dst[offset]     = (uint8_t)(v & 0xFF);
    dst[offset + 1] = (uint8_t)((v >> 8) & 0xFF);
}

static inline void write_u32_le(uint8_t *dst, size_t offset, uint32_t v) {
    dst[offset]     = (uint8_t)(v & 0xFF);
    dst[offset + 1] = (uint8_t)((v >> 8) & 0xFF);
    dst[offset + 2] = (uint8_t)((v >> 16) & 0xFF);
    dst[offset + 3] = (uint8_t)((v >> 24) & 0xFF);
}

static float compute_auto_gain(const int16_t *pcm, int total_samples) {
    if (total_samples <= 0 || total_samples > WTM_MAX_TOTAL_SAMPLES) return 1.0f;
    double active_sum_sq = 0.0;
    int64_t active_count = 0;
    double total_sum_sq = 0.0;

    for (int i = 0; i < total_samples; i++) {
        double x = (double)pcm[i] * (1.0 / 32768.0);
        double sq = x * x;
        total_sum_sq += sq;
        if (fabs(x) >= (double)SILENCE_GATE_AMPLITUDE) {
            active_sum_sq += sq;
            active_count++;
        }
    }

    float rms = (active_count >= 64)
        ? (float)sqrt(active_sum_sq / (double)active_count)
        : (float)sqrt(total_sum_sq / (double)total_samples);

    if (rms < MIN_MEANINGFUL_RMS) return 1.0f;

    float raw_db = 20.0f * log10f(TARGET_ACTIVE_RMS / rms);
    if (raw_db < AUTO_MIN_GAIN_DB) raw_db = AUTO_MIN_GAIN_DB;
    if (raw_db > AUTO_MAX_GAIN_DB) raw_db = AUTO_MAX_GAIN_DB;
    return powf(10.0f, raw_db / 20.0f);
}

static int compare_floats(const void *a, const void *b) {
    float fa = *(const float *)a;
    float fb = *(const float *)b;
    return (fa > fb) - (fa < fb);
}

static void apply_loudness_inplace(
    int16_t *pcm,
    int total_samples,
    int channels,
    int sample_rate,
    float gain_db,
    int auto_normalize,
    int suppress_noise
) {
    if (total_samples <= 0 || total_samples > WTM_MAX_TOTAL_SAMPLES) return;
    if (!auto_normalize && fabsf(gain_db) < 0.01f) return;

    int ch = (channels > 0) ? channels : 1;
    if (ch > WTM_MAX_CHANNELS) return;
    int sr = (sample_rate > 0) ? sample_rate : 44100;
    int total_frames = total_samples / ch;
    if (total_frames <= 0) return;

    float linear_gain = auto_normalize
        ? compute_auto_gain(pcm, total_samples)
        : powf(10.0f, gain_db / 20.0f);

    if (fabsf(linear_gain - 1.0f) < 0.01f) return;

    const float inv_32768 = 1.0f / 32768.0f;
    const float inv_headroom = 1.0f / LIMITER_HEADROOM;
    int use_denoise = (suppress_noise && linear_gain > 1.25f) ? 1 : 0;

    float *frame_target_gain = NULL;
    int frame_len = sr / 100;
    if (frame_len < 64) frame_len = 64;
    if (frame_len > 512) frame_len = 512;
    int num_frames_rms = (total_frames + frame_len - 1) / frame_len;
    const float pi = 3.14159265358979323846f;
    float hp_alpha = 1.0f / (1.0f + (2.0f * pi * 75.0f) / (float)sr);

    if (use_denoise) {
        float *frame_rms = (float *)malloc((size_t)num_frames_rms * sizeof(float));
        float *nz_rms = (float *)malloc((size_t)num_frames_rms * sizeof(float));
        frame_target_gain = (float *)malloc((size_t)num_frames_rms * sizeof(float));

        if (!frame_rms || !nz_rms || !frame_target_gain) {
            free(frame_rms);
            free(nz_rms);
            free(frame_target_gain);
            frame_target_gain = NULL;
            use_denoise = 0;
        } else {
            // Pass 1: streaming 75 Hz high-pass filter + adaptive noise floor (~10 ms frames, zero hp_buf copy)
            float prev_x_stack[8] = {0};
            float prev_y_stack[8] = {0};
            float *prev_x = (ch <= 8) ? prev_x_stack : (float *)calloc((size_t)ch, sizeof(float));
            float *prev_y = (ch <= 8) ? prev_y_stack : (float *)calloc((size_t)ch, sizeof(float));

            int nz_count = 0;
            for (int blk = 0; blk < num_frames_rms; blk++) {
                int f_start = blk * frame_len;
                int f_end = f_start + frame_len;
                if (f_end > total_frames) f_end = total_frames;
                double sum_sq = 0.0;
                int64_t cnt = 0;
                if (prev_x && prev_y) {
                    for (int f = f_start; f < f_end; f++) {
                        size_t base = (size_t)f * (size_t)ch;
                        for (int c = 0; c < ch; c++) {
                            float x = (float)pcm[base + (size_t)c] * inv_32768;
                            float y = hp_alpha * (prev_y[c] + x - prev_x[c]);
                            prev_x[c] = x;
                            prev_y[c] = y;
                            double s = (double)y;
                            sum_sq += s * s;
                            cnt++;
                        }
                    }
                } else {
                    for (int f = f_start; f < f_end; f++) {
                        size_t base = (size_t)f * (size_t)ch;
                        for (int c = 0; c < ch; c++) {
                            double s = (double)((float)pcm[base + (size_t)c] * inv_32768);
                            sum_sq += s * s;
                            cnt++;
                        }
                    }
                }
                float rms = (cnt > 0) ? (float)sqrt(sum_sq / (double)cnt) : 0.0f;
                frame_rms[blk] = rms;
                if (rms > 0.0f) {
                    nz_rms[nz_count++] = rms;
                }
            }

            if (ch > 8) {
                free(prev_x);
                free(prev_y);
            }

            float noise_floor = 0.0005f;
            if (nz_count > 0) {
                qsort(nz_rms, (size_t)nz_count, sizeof(float), compare_floats);
                int pct_idx = (int)((double)(nz_count - 1) * 0.15);
                if (pct_idx < 0) pct_idx = 0;
                if (pct_idx >= nz_count) pct_idx = nz_count - 1;
                noise_floor = nz_rms[pct_idx];
            }
            if (noise_floor < 0.0005f) noise_floor = 0.0005f;
            if (noise_floor > 0.0125f) noise_floor = 0.0125f;

            // Soft downward expander target gain per frame
            float gate_thresh = noise_floor * 2.0f;
            for (int blk = 0; blk < num_frames_rms; blk++) {
                float r = frame_rms[blk];
                float g;
                if (r >= gate_thresh) {
                    g = 1.0f;
                } else {
                    float ratio = (gate_thresh > 1e-9f) ? (r / gate_thresh) : 0.0f;
                    g = powf(ratio, 1.5f);
                    if (g < 0.22f) g = 0.22f;
                }
                frame_target_gain[blk] = g;
            }

            free(frame_rms);
            free(nz_rms);
        }
    }

    if (use_denoise && frame_target_gain) {
        // Pass 2: reset HPF state to 0, re-run inline 75 Hz HPF + per-sample envelope smoothing + soft limiter
        float prev_x_stack[8] = {0};
        float prev_y_stack[8] = {0};
        float *prev_x = (ch <= 8) ? prev_x_stack : (float *)calloc((size_t)ch, sizeof(float));
        float *prev_y = (ch <= 8) ? prev_y_stack : (float *)calloc((size_t)ch, sizeof(float));

        float atk_coeff = expf(-1.0f / ((float)sr * 0.005f));
        float rel_coeff = expf(-1.0f / ((float)sr * 0.060f));
        float env_gain = frame_target_gain[0];

        for (int f = 0; f < total_frames; f++) {
            int blk = f / frame_len;
            if (blk >= num_frames_rms) blk = num_frames_rms - 1;
            float target_g = frame_target_gain[blk];
            float coeff = (target_g > env_gain) ? atk_coeff : rel_coeff;
            env_gain = coeff * env_gain + (1.0f - coeff) * target_g;

            float eff_gain = linear_gain * env_gain;
            size_t base = (size_t)f * (size_t)ch;
            for (int c = 0; c < ch; c++) {
                float x = (float)pcm[base + (size_t)c] * inv_32768;
                float y;
                if (prev_x && prev_y) {
                    y = hp_alpha * (prev_y[c] + x - prev_x[c]);
                    prev_x[c] = x;
                    prev_y[c] = y;
                } else {
                    y = x;
                }
                float boosted = y * eff_gain;
                float ax = fabsf(boosted);
                float limited;
                if (ax <= LIMITER_THRESHOLD) {
                    limited = boosted;
                } else {
                    float excess = (ax - LIMITER_THRESHOLD) * inv_headroom;
                    float comp = LIMITER_THRESHOLD + LIMITER_HEADROOM * tanhf(excess);
                    if (comp > LIMITER_CEILING) comp = LIMITER_CEILING;
                    limited = (boosted >= 0.0f) ? comp : -comp;
                }
                int32_t out_i = (int32_t)lrintf(limited * 32767.0f);
                if (out_i < -32768) out_i = -32768;
                else if (out_i > 32767) out_i = 32767;
                pcm[base + (size_t)c] = (int16_t)out_i;
            }
        }
        if (ch > 8) {
            free(prev_x);
            free(prev_y);
        }
        free(frame_target_gain);
        return;
    }

    for (int i = 0; i < total_samples; i++) {
        float boosted = (float)pcm[i] * inv_32768 * linear_gain;
        float ax = fabsf(boosted);
        float limited;
        if (ax <= LIMITER_THRESHOLD) {
            limited = boosted;
        } else {
            float excess = (ax - LIMITER_THRESHOLD) * inv_headroom;
            float comp = LIMITER_THRESHOLD + LIMITER_HEADROOM * tanhf(excess);
            if (comp > LIMITER_CEILING) comp = LIMITER_CEILING;
            limited = (boosted >= 0.0f) ? comp : -comp;
        }
        int32_t out_i = (int32_t)lrintf(limited * 32767.0f);
        if (out_i < -32768) out_i = -32768;
        else if (out_i > 32767) out_i = 32767;
        pcm[i] = (int16_t)out_i;
    }
}

static int16_t *convert_pcm_format(
    const int16_t *src,
    int src_frames,
    int src_ch,
    int src_sr,
    int dst_ch,
    int dst_sr,
    int *out_frames
) {
    if (src_frames <= 0) return NULL;
    if (src_ch <= 0) src_ch = 1;
    if (dst_ch <= 0) dst_ch = src_ch;
    if (src_sr <= 0) src_sr = 44100;
    if (dst_sr <= 0) dst_sr = src_sr;
    if (src_ch > WTM_MAX_CHANNELS || dst_ch > WTM_MAX_CHANNELS) return NULL;
    if (src_sr > 384000 || dst_sr > 384000) return NULL;
    if ((int64_t)src_frames * (int64_t)src_ch > WTM_MAX_TOTAL_SAMPLES ||
        (int64_t)src_frames * (int64_t)dst_ch > WTM_MAX_TOTAL_SAMPLES) return NULL;

    // Step 1: channel remap if needed
    const int16_t *ch_buf = src;
    int16_t *ch_alloc = NULL;
    if (src_ch != dst_ch) {
        ch_alloc = (int16_t *)malloc((size_t)src_frames * (size_t)dst_ch * sizeof(int16_t));
        if (!ch_alloc) return NULL;
        for (int f = 0; f < src_frames; f++) {
            size_t src_base = (size_t)f * (size_t)src_ch;
            size_t dst_base = (size_t)f * (size_t)dst_ch;
            if (dst_ch == 1) {
                int32_t sum = 0;
                for (int c = 0; c < src_ch; c++) sum += src[src_base + (size_t)c];
                ch_alloc[f] = (int16_t)(sum / src_ch);
            } else if (src_ch == 1) {
                int16_t v = src[f];
                for (int c = 0; c < dst_ch; c++) ch_alloc[dst_base + (size_t)c] = v;
            } else {
                for (int c = 0; c < dst_ch; c++) {
                    ch_alloc[dst_base + (size_t)c] = (c < src_ch) ? src[src_base + (size_t)c] : src[src_base];
                }
            }
        }
        ch_buf = ch_alloc;
    }

    // Step 2: linear resample if needed
    if (src_sr == dst_sr) {
        *out_frames = src_frames;
        if (ch_alloc) return ch_alloc;
        int16_t *copy = (int16_t *)malloc((size_t)src_frames * (size_t)dst_ch * sizeof(int16_t));
        if (copy) memcpy(copy, ch_buf, (size_t)src_frames * (size_t)dst_ch * sizeof(int16_t));
        return copy;
    }

    int64_t new_frames64 = ((int64_t)src_frames * (int64_t)dst_sr) / (int64_t)src_sr;
    if (new_frames64 < 1) new_frames64 = 1;
    if (new_frames64 > INT_MAX || new_frames64 * (int64_t)dst_ch > WTM_MAX_TOTAL_SAMPLES) {
        free(ch_alloc);
        return NULL;
    }
    int new_frames = (int)new_frames64;
    int16_t *res = (int16_t *)malloc((size_t)new_frames * (size_t)dst_ch * sizeof(int16_t));
    if (!res) {
        free(ch_alloc);
        return NULL;
    }

    double ratio = (double)src_sr / (double)dst_sr;
    if (ratio > 1.05) {
        // Anti-aliasing Hann-windowed low-pass downsample kernel to prevent high-frequency foldback hiss
        int half_width = (int)ceil(ratio);
        if (half_width < 1) half_width = 1;
        if (half_width > 8) half_width = 8;
        const double inv_half = 1.0 / (double)(half_width + 1);
        const double pi = 3.14159265358979323846;

        for (int f = 0; f < new_frames; f++) {
            double center = (double)f * ratio;
            int center_idx = (int)floor(center + 0.5);
            int k_start = center_idx - half_width;
            int k_end = center_idx + half_width;
            if (k_start < 0) k_start = 0;
            if (k_end >= src_frames) k_end = src_frames - 1;

            double w_sum = 0.0;
            double acc[8] = {0};
            int ch_cap = (dst_ch <= 8) ? dst_ch : 8;
            for (int k = k_start; k <= k_end; k++) {
                double dist = fabs((double)k - center) * inv_half;
                if (dist >= 1.0) continue;
                double w = 0.5 * (1.0 + cos(pi * dist));
                w_sum += w;
                size_t base = (size_t)k * (size_t)dst_ch;
                for (int c = 0; c < ch_cap; c++) {
                    acc[c] += (double)ch_buf[base + (size_t)c] * w;
                }
            }
            size_t out_base = (size_t)f * (size_t)dst_ch;
            if (w_sum <= 1e-9) {
                int idx = center_idx;
                if (idx < 0) idx = 0;
                if (idx >= src_frames) idx = src_frames - 1;
                size_t idx_base = (size_t)idx * (size_t)dst_ch;
                for (int c = 0; c < dst_ch; c++) {
                    res[out_base + (size_t)c] = ch_buf[idx_base + (size_t)c];
                }
            } else {
                double inv_w = 1.0 / w_sum;
                size_t ks_base = (size_t)k_start * (size_t)dst_ch;
                for (int c = 0; c < dst_ch; c++) {
                    double val = (c < ch_cap) ? (acc[c] * inv_w) : (double)ch_buf[ks_base + (size_t)c];
                    int32_t v = (int32_t)llround(val);
                    if (v < -32768) v = -32768;
                    else if (v > 32767) v = 32767;
                    res[out_base + (size_t)c] = (int16_t)v;
                }
            }
        }
    } else {
        for (int f = 0; f < new_frames; f++) {
            double src_pos = (double)f * ratio;
            int idx0 = (int)src_pos;
            int idx1 = idx0 + 1;
            if (idx0 >= src_frames) idx0 = src_frames - 1;
            if (idx1 >= src_frames) idx1 = src_frames - 1;
            double frac = src_pos - (double)idx0;
            size_t out_base = (size_t)f * (size_t)dst_ch;
            size_t b0 = (size_t)idx0 * (size_t)dst_ch;
            size_t b1 = (size_t)idx1 * (size_t)dst_ch;
            for (int c = 0; c < dst_ch; c++) {
                double s0 = (double)ch_buf[b0 + (size_t)c];
                double s1 = (double)ch_buf[b1 + (size_t)c];
                int32_t v = (int32_t)llround(s0 + (s1 - s0) * frac);
                if (v < -32768) v = -32768;
                else if (v > 32767) v = 32767;
                res[out_base + (size_t)c] = (int16_t)v;
            }
        }
    }

    free(ch_alloc);
    *out_frames = new_frames;
    return res;
}

static void encode_fadpcm_single_frame(
    const int16_t *samples,
    int32_t *hist1_ptr,
    int32_t *hist2_ptr,
    uint8_t *dst,
    size_t dst_offset
) {
    uint32_t coefs_word = 0;
    uint32_t shifts_word = 0;
    int32_t hist1 = *hist1_ptr;
    int32_t hist2 = *hist2_ptr;

    write_s16_le(dst, dst_offset + 8, hist1);
    write_s16_le(dst, dst_offset + 10, hist2);

    size_t data_pos = dst_offset + 12;

    for (int group = 0; group < 8; group++) {
        int group_start = group * 32;

        // Short-circuit near-silent groups to avoid second-order predictor self-oscillation hiss
        int32_t group_peak = 0;
        for (int i = 0; i < 32; i++) {
            int32_t a = (int32_t)samples[group_start + i];
            if (a < 0) a = -a;
            if (a > group_peak) group_peak = a;
        }

        int best_coef = 0;
        int best_raw_shift = 0;
        int32_t best_hist1 = hist1;
        int32_t best_hist2 = hist2;
        uint32_t best_words[4] = {0, 0, 0, 0};

        if (group_peak <= 2) {
            int32_t ph1 = hist1;
            int32_t ph2 = hist2;
            for (int w = 0; w < 4; w++) {
                uint32_t packed = 0;
                for (int n = 0; n < 8; n++) {
                    int32_t target = (int32_t)samples[group_start + w * 8 + n];
                    int32_t q = target;
                    if (q < -8) q = -8;
                    else if (q > 7) q = 7;
                    packed |= ((uint32_t)(q & 0x0F)) << (n * 4);
                    ph2 = ph1;
                    ph1 = q;
                }
                best_words[w] = packed;
            }
            best_hist1 = ph1;
            best_hist2 = ph2;
        } else {
            // Closed-loop MSE search over predictor coefs (0..4) and candidate shifts (baseShift..min(12, baseShift+1))
            int64_t best_mse = INT64_MAX;
            for (int coef_idx = 0; coef_idx <= 4; coef_idx++) {
                int32_t c1 = FADPCM_COEF1[coef_idx];
                int32_t c2 = FADPCM_COEF2[coef_idx];
                int32_t oh1 = hist1;
                int32_t oh2 = hist2;
                int32_t max_abs = 0;
                for (int i = 0; i < 32; i++) {
                    int32_t target = (int32_t)samples[group_start + i];
                    int32_t pred = (oh1 * c1 - oh2 * c2 + 32) >> 6;
                    int32_t diff = target - pred;
                    if (diff < 0) diff = -diff;
                    if (diff > max_abs) max_abs = diff;
                    oh2 = oh1;
                    oh1 = target;
                }

                int base_shift = 0;
                while (base_shift < 12 && (7 << base_shift) < max_abs) {
                    base_shift++;
                }
                int max_cand_shift = (base_shift < 12) ? (base_shift + 1) : 12;

                for (int cand_shift = base_shift; cand_shift <= max_cand_shift; cand_shift++) {
                    int32_t ph1 = hist1;
                    int32_t ph2 = hist2;
                    int32_t half_step = (cand_shift > 0) ? (1 << (cand_shift - 1)) : 0;
                    int32_t recon_mul = 1 << (6 + cand_shift);
                    int64_t mse = 0;
                    uint32_t words[4];

                    int sample_idx = group_start;
                    for (int w = 0; w < 4; w++) {
                        uint32_t packed = 0;
                        for (int n = 0; n < 8; n++) {
                            int32_t target = (int32_t)samples[sample_idx++];
                            int32_t pred_base = ph1 * c1 - ph2 * c2 + 32;
                            int32_t res = target - (pred_base >> 6);
                            int32_t q = (res >= 0)
                                ? ((res + half_step) >> cand_shift)
                                : -(((-res) + half_step) >> cand_shift);
                            if (q < -8) q = -8;
                            else if (q > 7) q = 7;

                            uint32_t nibble4 = (uint32_t)(q & 0x0F);
                            packed |= (nibble4 << (n * 4));

                            int32_t recon_step = q * recon_mul;
                            int32_t recon = (recon_step + pred_base) >> 6;
                            if (recon < -32768) recon = -32768;
                            else if (recon > 32767) recon = 32767;
                            int64_t err = (int64_t)target - (int64_t)recon;
                            mse += err * err;
                            ph2 = ph1;
                            ph1 = recon;
                        }
                        words[w] = packed;
                        if (mse >= best_mse) break;
                    }

                    if (mse < best_mse) {
                        best_mse = mse;
                        best_coef = coef_idx;
                        best_raw_shift = cand_shift;
                        best_hist1 = ph1;
                        best_hist2 = ph2;
                        for (int w = 0; w < 4; w++) best_words[w] = words[w];
                    }
                }
            }
        }

        coefs_word |= ((uint32_t)(best_coef & 0x07)) << (group * 4);
        shifts_word |= ((uint32_t)(best_raw_shift & 0x0F)) << (group * 4);
        for (int w = 0; w < 4; w++) {
            write_u32_le(dst, data_pos, best_words[w]);
            data_pos += 4;
        }
        hist1 = best_hist1;
        hist2 = best_hist2;
    }

    write_u32_le(dst, dst_offset, coefs_word);
    write_u32_le(dst, dst_offset + 4, shifts_word);
    *hist1_ptr = hist1;
    *hist2_ptr = hist2;
}

static uint8_t *encode_pcm_to_fsb(const int16_t *pcm, int num_frames, int channels, int output_mode, int *out_len) {
    if (num_frames <= 0) return NULL;
    int ch = (channels > 0) ? channels : 1;
    if (ch > WTM_MAX_CHANNELS) return NULL;
    if (output_mode == WTM_MODE_PCM16) {
        int64_t total_samples64 = (int64_t)num_frames * (int64_t)ch;
        int64_t byte_len64 = total_samples64 * 2;
        if (total_samples64 <= 0 || total_samples64 > WTM_MAX_TOTAL_SAMPLES ||
            byte_len64 <= 0 || byte_len64 > WTM_MAX_OUTPUT_BYTES || byte_len64 > INT_MAX) {
            return NULL;
        }
        uint8_t *out = (uint8_t *)malloc((size_t)byte_len64);
        if (!out) return NULL;
        size_t total_samples = (size_t)total_samples64;
        for (size_t i = 0; i < total_samples; i++) {
            write_s16_le(out, i * 2, pcm[i]);
        }
        *out_len = (int)byte_len64;
        return out;
    }

    // FADPCM encoding
    int64_t num_blocks64 = ((int64_t)num_frames + FADPCM_SAMPLES_PER_FRAME - 1) / FADPCM_SAMPLES_PER_FRAME;
    if (num_blocks64 < 1) num_blocks64 = 1;
    int64_t byte_len64 = num_blocks64 * (int64_t)ch * (int64_t)FADPCM_FRAME_BYTES;
    if (byte_len64 <= 0 || byte_len64 > WTM_MAX_OUTPUT_BYTES || byte_len64 > INT_MAX) {
        return NULL;
    }
    int num_blocks = (int)num_blocks64;
    uint8_t *out = (uint8_t *)malloc((size_t)byte_len64);
    if (!out) return NULL;

    int16_t slice[FADPCM_SAMPLES_PER_FRAME];
    int32_t hist1_arr[8] = {0};
    int32_t hist2_arr[8] = {0};
    int32_t *hist1 = (ch <= 8) ? hist1_arr : (int32_t *)calloc((size_t)ch, sizeof(int32_t));
    int32_t *hist2 = (ch <= 8) ? hist2_arr : (int32_t *)calloc((size_t)ch, sizeof(int32_t));
    if (!hist1 || !hist2) {
        if (ch > 8) { free(hist1); free(hist2); }
        free(out);
        return NULL;
    }

    for (int block = 0; block < num_blocks; block++) {
        int base_frame = block * FADPCM_SAMPLES_PER_FRAME;
        for (int c = 0; c < ch; c++) {
            if (ch == 1) {
                int copy_len = num_frames - base_frame;
                if (copy_len > FADPCM_SAMPLES_PER_FRAME) copy_len = FADPCM_SAMPLES_PER_FRAME;
                if (copy_len < 0) copy_len = 0;
                if (copy_len > 0) {
                    memcpy(slice, pcm + base_frame, (size_t)copy_len * sizeof(int16_t));
                }
                if (copy_len < FADPCM_SAMPLES_PER_FRAME) {
                    memset(slice + copy_len, 0, (size_t)(FADPCM_SAMPLES_PER_FRAME - copy_len) * sizeof(int16_t));
                }
            } else {
                for (int s = 0; s < FADPCM_SAMPLES_PER_FRAME; s++) {
                    int f = base_frame + s;
                    slice[s] = (f < num_frames) ? pcm[(size_t)f * (size_t)ch + (size_t)c] : 0;
                }
            }
            size_t frame_offset = ((size_t)block * (size_t)ch + (size_t)c) * (size_t)FADPCM_FRAME_BYTES;
            encode_fadpcm_single_frame(slice, &hist1[c], &hist2[c], out, frame_offset);
        }
    }

    if (ch > 8) {
        free(hist1);
        free(hist2);
    }
    *out_len = (int)byte_len64;
    return out;
}

JNIEXPORT jshortArray JNICALL
Java_com_wtmt_voicechanger_fmod_NativeAudioBridge_nativeDecodeOggVorbisToPcm16(
    JNIEnv *env,
    jobject thiz,
    jbyteArray oggBytes,
    jintArray outMeta
) {
    (void)thiz;
    if (!oggBytes) return NULL;
    jsize ogg_len = (*env)->GetArrayLength(env, oggBytes);
    if (ogg_len <= 0) return NULL;

    jbyte *ogg_ptr = (*env)->GetByteArrayElements(env, oggBytes, NULL);
    if (!ogg_ptr) return NULL;

    int channels = 0;
    int sample_rate = 0;
    short *pcm = NULL;
    int num_frames = stb_vorbis_decode_memory(
        (const unsigned char *)ogg_ptr,
        (int)ogg_len,
        &channels,
        &sample_rate,
        &pcm
    );
    (*env)->ReleaseByteArrayElements(env, oggBytes, ogg_ptr, JNI_ABORT);

    if (num_frames <= 0 || !pcm || channels <= 0 || channels > WTM_MAX_CHANNELS || sample_rate <= 0) {
        free(pcm);
        return NULL;
    }

    int64_t total_samples64 = (int64_t)num_frames * (int64_t)channels;
    if (total_samples64 <= 0 || total_samples64 > WTM_MAX_TOTAL_SAMPLES || total_samples64 > INT_MAX) {
        free(pcm);
        return NULL;
    }

    if (outMeta && (*env)->GetArrayLength(env, outMeta) >= 2) {
        jint meta[2] = { sample_rate, channels };
        (*env)->SetIntArrayRegion(env, outMeta, 0, 2, meta);
    }

    int total_samples = (int)total_samples64;
    jshortArray result = (*env)->NewShortArray(env, total_samples);
    if (result) {
        (*env)->SetShortArrayRegion(env, result, 0, total_samples, (const jshort *)pcm);
    }
    free(pcm);
    return result;
}

JNIEXPORT jbyteArray JNICALL
Java_com_wtmt_voicechanger_fmod_NativeAudioBridge_nativeTranscodeOggVorbisBoosted(
    JNIEnv *env,
    jobject thiz,
    jbyteArray oggBytes,
    jint targetSampleRate,
    jint targetChannels,
    jfloat gainDb,
    jboolean autoNormalize,
    jboolean suppressNoise,
    jint outputMode,
    jintArray outMeta
) {
    (void)thiz;
    if (!oggBytes) return NULL;
    jsize ogg_len = (*env)->GetArrayLength(env, oggBytes);
    if (ogg_len <= 0) return NULL;

    jbyte *ogg_ptr = (*env)->GetByteArrayElements(env, oggBytes, NULL);
    if (!ogg_ptr) return NULL;

    int dec_ch = 0;
    int dec_sr = 0;
    short *dec_pcm = NULL;
    int dec_frames = stb_vorbis_decode_memory(
        (const unsigned char *)ogg_ptr,
        (int)ogg_len,
        &dec_ch,
        &dec_sr,
        &dec_pcm
    );
    (*env)->ReleaseByteArrayElements(env, oggBytes, ogg_ptr, JNI_ABORT);

    if (dec_frames <= 0 || !dec_pcm || dec_ch <= 0 || dec_ch > WTM_MAX_CHANNELS || dec_sr <= 0 || dec_sr > 384000) {
        free(dec_pcm);
        return NULL;
    }

    int final_ch = (targetChannels > 0) ? targetChannels : dec_ch;
    int final_sr = (targetSampleRate > 0) ? targetSampleRate : dec_sr;
    if (final_ch <= 0 || final_ch > WTM_MAX_CHANNELS || final_sr <= 0 || final_sr > 384000) {
        free(dec_pcm);
        return NULL;
    }
    int final_frames = dec_frames;
    int16_t *work_pcm = (int16_t *)dec_pcm;
    int work_owned_separately = 0;

    if (dec_ch != final_ch || dec_sr != final_sr) {
        int16_t *converted = convert_pcm_format(
            (const int16_t *)dec_pcm,
            dec_frames,
            dec_ch,
            dec_sr,
            final_ch,
            final_sr,
            &final_frames
        );
        free(dec_pcm);
        if (!converted) return NULL;
        work_pcm = converted;
        work_owned_separately = 1;
    }

    int64_t final_total_samples64 = (int64_t)final_frames * (int64_t)final_ch;
    if (final_total_samples64 <= 0 || final_total_samples64 > WTM_MAX_TOTAL_SAMPLES || final_total_samples64 > INT_MAX) {
        free(work_pcm);
        return NULL;
    }

    apply_loudness_inplace(
        work_pcm,
        (int)final_total_samples64,
        final_ch,
        final_sr,
        (float)gainDb,
        autoNormalize ? 1 : 0,
        suppressNoise ? 1 : 0
    );

    int encoded_len = 0;
    uint8_t *encoded = encode_pcm_to_fsb(work_pcm, final_frames, final_ch, (int)outputMode, &encoded_len);
    free(work_pcm);
    (void)work_owned_separately;

    if (!encoded || encoded_len <= 0) {
        free(encoded);
        return NULL;
    }

    if (outMeta && (*env)->GetArrayLength(env, outMeta) >= 3) {
        jint meta[3] = { final_sr, final_ch, final_frames };
        (*env)->SetIntArrayRegion(env, outMeta, 0, 3, meta);
    }

    jbyteArray out_arr = (*env)->NewByteArray(env, encoded_len);
    if (out_arr) {
        (*env)->SetByteArrayRegion(env, out_arr, 0, encoded_len, (const jbyte *)encoded);
    }
    free(encoded);
    return out_arr;
}

JNIEXPORT jbyteArray JNICALL
Java_com_wtmt_voicechanger_fmod_NativeAudioBridge_nativeBoostAndEncodePcm16(
    JNIEnv *env,
    jobject thiz,
    jshortArray pcmArray,
    jint channels,
    jint sampleRate,
    jfloat gainDb,
    jboolean autoNormalize,
    jboolean suppressNoise,
    jint outputMode
) {
    (void)thiz;
    if (!pcmArray) return NULL;
    jsize total_samples = (*env)->GetArrayLength(env, pcmArray);
    if (total_samples <= 0 || total_samples > WTM_MAX_TOTAL_SAMPLES) return NULL;

    int ch = (channels > 0) ? channels : 1;
    if (ch > WTM_MAX_CHANNELS) return NULL;
    int num_frames = total_samples / ch;
    if (num_frames <= 0) return NULL;

    int16_t *work = (int16_t *)malloc((size_t)total_samples * sizeof(int16_t));
    if (!work) return NULL;
    (*env)->GetShortArrayRegion(env, pcmArray, 0, total_samples, (jshort *)work);

    apply_loudness_inplace(
        work,
        total_samples,
        ch,
        (int)sampleRate,
        (float)gainDb,
        autoNormalize ? 1 : 0,
        suppressNoise ? 1 : 0
    );

    int encoded_len = 0;
    uint8_t *encoded = encode_pcm_to_fsb(work, num_frames, ch, (int)outputMode, &encoded_len);
    free(work);

    if (!encoded || encoded_len <= 0) {
        free(encoded);
        return NULL;
    }

    jbyteArray out_arr = (*env)->NewByteArray(env, encoded_len);
    if (out_arr) {
        (*env)->SetByteArrayRegion(env, out_arr, 0, encoded_len, (const jbyte *)encoded);
    }
    free(encoded);
    return out_arr;
}
