package com.wtmt.voicechanger.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wtmt.voicechanger.BuildConfig
import com.wtmt.voicechanger.WtmVoiceApp
import com.wtmt.voicechanger.adb.AdbPairingService
import com.wtmt.voicechanger.adb.AdbPairingUiState
import com.wtmt.voicechanger.adapter.LanguageTarget
import com.wtmt.voicechanger.adapter.MatchConfidence
import com.wtmt.voicechanger.adapter.PcAdaptSession
import com.wtmt.voicechanger.adapter.PcVoicePackAdapter
import com.wtmt.voicechanger.data.AppConfig
import com.wtmt.voicechanger.data.BackupManifest
import com.wtmt.voicechanger.data.GameSoundItem
import com.wtmt.voicechanger.data.PackContentDetector
import com.wtmt.voicechanger.data.PackSourceType
import com.wtmt.voicechanger.data.PcPackHint
import com.wtmt.voicechanger.data.PreloadedBankGuard
import com.wtmt.voicechanger.data.ThemeAccent
import com.wtmt.voicechanger.data.ThemeMode
import com.wtmt.voicechanger.data.VoicePack
import com.wtmt.voicechanger.fmod.AudioDecoder
import com.wtmt.voicechanger.fmod.AudioPreviewPlayer
import com.wtmt.voicechanger.fmod.DecodedAudio
import com.wtmt.voicechanger.fmod.FmodBankInfo
import com.wtmt.voicechanger.fmod.FmodBankParser
import com.wtmt.voicechanger.fmod.FmodBankRepacker
import com.wtmt.voicechanger.fmod.Fsb5ContainerInfo
import com.wtmt.voicechanger.fmod.Fsb5Mode
import com.wtmt.voicechanger.fmod.Fsb5SampleInfo
import com.wtmt.voicechanger.fmod.FsbAudioCodec
import com.wtmt.voicechanger.fmod.FsbVorbisBatchDecoder
import com.wtmt.voicechanger.fmod.FsbVorbisRebuilder
import com.wtmt.voicechanger.fmod.NativeAudioBridge
import com.wtmt.voicechanger.network.WtLiveCategory
import com.wtmt.voicechanger.network.WtLiveClient
import com.wtmt.voicechanger.network.WtLiveSoundItem
import com.wtmt.voicechanger.network.WtLiveSort
import com.wtmt.voicechanger.fmod.SampleDecoderSession
import com.wtmt.voicechanger.fmod.VolumeBoostPreset
import com.wtmt.voicechanger.service.HotSwapService
import com.wtmt.voicechanger.service.HotSwapStatus
import com.wtmt.voicechanger.storage.AccessMode
import com.wtmt.voicechanger.storage.GameFileEntry
import com.wtmt.voicechanger.storage.PathSafetyGuard
import com.wtmt.voicechanger.storage.SafStorageProvider
import com.wtmt.voicechanger.storage.StorageOverview
import com.wtmt.voicechanger.studio.ReplacedSlotAudio
import com.wtmt.voicechanger.studio.StudioDraftStore
import com.wtmt.voicechanger.studio.StudioDraftSummary
import com.wtmt.voicechanger.ui.components.OnboardingQuizResult
import com.wtmt.voicechanger.update.AppReleaseInfo
import com.wtmt.voicechanger.update.UpdateCheckOutcome
import com.wtmt.voicechanger.update.UpdateChecker
import com.wtmt.voicechanger.util.AppLogger
import com.wtmt.voicechanger.util.DiagnosticLogStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

enum class ToastLevel {
    INFO,
    SUCCESS,
    WARNING,
    ERROR
}

data class UiToastEvent(
    val message: String,
    val level: ToastLevel
)

enum class AppTab(val label: String) {
    HOME("首页"),
    WORKSHOP("工坊"),
    FILES("文件"),
    SETTINGS("设置")
}

enum class WorkshopSubTab(val label: String) {
    PC_ADAPTER("PC 适配"),
    STUDIO("自制工坊"),
    WT_LIVE("资源浏览")
}

data class WtLiveUiState(
    val items: List<WtLiveSoundItem> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val page: Int = 0,
    val hasMore: Boolean = false,
    val sort: WtLiveSort = WtLiveSort.DOWNLOADS,
    val query: String = "",
    val selectedCategory: WtLiveCategory? = null,
    val hasLoadedOnce: Boolean = false,
    val isShowingCachedData: Boolean = false,
    val downloadingItemId: Long? = null,
    val downloadProgress: Float = -1f,
    val downloadStatusText: String = "",
    val downloadSpeedBytesPerSec: Long = 0L
)

data class SmartZipPrompt(
    val uri: Uri? = null,
    val folderUri: Uri? = null,
    val bankUris: List<Uri> = emptyList(),
    val packName: String = "",
    val hint: PcPackHint
)

data class BusyTask(
    val title: String,
    val message: String,
    val progress: Float = -1f,
    val cancellable: Boolean = false
)

data class UpdateUiState(
    val isChecking: Boolean = false,
    val availableRelease: AppReleaseInfo? = null,
    val showReleaseSheet: Boolean = false,
    val statusText: String = "点击检查 GitHub Releases 最新版本",
    val isError: Boolean = false
)

data class StudioState(
    val sourceFile: File? = null,
    val sourceFileName: String = "",
    val targetBankRelativePath: String = "",
    val bankInfo: FmodBankInfo? = null,
    val selectedBlockIndex: Int = 0,
    val replacementsByBlock: Map<Int, Map<Int, ReplacedSlotAudio>> = emptyMap(),
    val outputMode: Fsb5Mode = Fsb5Mode.FADPCM,
    val volumeBoost: VolumeBoostPreset = VolumeBoostPreset.ORIGINAL,
    val playingSlotIndex: Int? = null,
    val decodingSlotIndex: Int? = null,
    val searchQuery: String = "",
    val draftSummary: StudioDraftSummary? = null
) {
    val activeBlock: Fsb5ContainerInfo?
        get() = bankInfo?.fsb5Blocks?.getOrNull(selectedBlockIndex)

    val replacements: Map<Int, ReplacedSlotAudio>
        get() = replacementsByBlock[selectedBlockIndex].orEmpty()

    val totalReplacedAcrossBlocks: Int
        get() = replacementsByBlock.values.sumOf { it.size }

    val isPreloadedBank: Boolean
        get() {
            val targetName = targetBankRelativePath.replace('\\', '/').substringAfterLast('/').lowercase()
            val srcName = sourceFileName.ifBlank { sourceFile?.name.orEmpty() }
                .replace('\\', '/').substringAfterLast('/').lowercase()
            return targetName in PreloadedBankGuard.PRELOADED_BANK_NAMES ||
                srcName in PreloadedBankGuard.PRELOADED_BANK_NAMES
        }
}
