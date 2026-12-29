package com.wtmt.voicechanger.data

import android.content.Context
import com.wtmt.voicechanger.storage.AccessMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    DARK("深色"),
    LIGHT("浅色")
}

@Serializable
enum class ThemeAccent(val label: String) {
    SILVER_FROST("钛银白"),
    AMBER_GOLD("琥珀金"),
    ELECTRIC_CYAN("极光蓝"),
    EMERALD_SIGNAL("战术绿"),
    NEBULA_VIOLET("星云紫"),
    CRIMSON_FLARE("绯红焰")
}

@Serializable
data class AppConfig(
    val packageName: String = DEFAULT_PACKAGE_NAME,
    val soundSubPath: String = DEFAULT_SOUND_SUB_PATH,
    val preferredAccessMode: AccessMode = AccessMode.SHIZUKU,
    val safTreeUri: String? = null,
    val autoBackupBeforeApply: Boolean = true,
    val activePackId: String? = null,
    val selectedPackId: String? = null,
    val activeCannonPackId: String? = null,
    val selectedCannonPackId: String? = null,
    val customSoundRootOverride: String? = null,
    val enableFloatingOverlay: Boolean = true,
    val autoRestoreBeforeLaunch: Boolean = true,
    val autoRestoreOnGameExit: Boolean = true,
    val enableLiquidGlass: Boolean = true,
    val enableFloatingBottomBar: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val themeAccent: ThemeAccent = ThemeAccent.SILVER_FROST,
    val autoCheckUpdates: Boolean = true,
    val onboardingDismissed: Boolean = false,
    val launchGuideShown: Boolean = false,
    val heroFlowTipDismissed: Boolean = false,
    val disclaimerAccepted: Boolean = false,
    val wtLiveDisclaimerAccepted: Boolean = false,
    val wtLiveSearchHistory: List<String> = emptyList(),
    val wtLiveAlsoSaveToDownloads: Boolean = false,
    val wtLiveNoImageMode: Boolean = false,
    val wtLiveCustomProxy: String = "",
    val integrityBannerDismissed: Boolean = false,
    val enableDiagnosticLogging: Boolean = false,
    val adbDaemonPort: Int = 41937,
    val adbDaemonToken: String = "",
    val adbPairedOnce: Boolean = false
) {
    val hasActiveReplacement: Boolean
        get() = activePackId != null || activeCannonPackId != null

    val resolvedSoundDir: String
        get() {
            val override = customSoundRootOverride?.trim()?.trimEnd('/')
            if (!override.isNullOrEmpty()) return override
            val cleanPkg = packageName.trim().ifEmpty { DEFAULT_PACKAGE_NAME }
            val cleanSub = soundSubPath.trim().trim('/')
            return if (cleanSub.isEmpty()) {
                "/storage/emulated/0/Android/data/$cleanPkg"
            } else {
                "/storage/emulated/0/Android/data/$cleanPkg/$cleanSub"
            }
        }

    companion object {
        const val DEFAULT_PACKAGE_NAME = "com.gaijingames.wtm"
        const val DEFAULT_SOUND_SUB_PATH = "files/sound"
        const val DEFAULT_SOUND_DIR = "/storage/emulated/0/Android/data/com.gaijingames.wtm/files/sound"
    }
}

class ConfigStore(context: Context) {
    private val prefs = context.getSharedPreferences("wtm_voice_config", Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }
    private val configLock = Any()

    private val _config = MutableStateFlow(load())
    val config: StateFlow<AppConfig> = _config.asStateFlow()

    val current: AppConfig get() = _config.value

    private fun load(): AppConfig {
        val raw = prefs.getString(KEY_CONFIG_JSON, null) ?: return AppConfig()
        return runCatching { json.decodeFromString<AppConfig>(raw) }.getOrDefault(AppConfig())
    }

    fun update(transform: (AppConfig) -> AppConfig) {
        synchronized(configLock) {
            val next = transform(_config.value)
            _config.value = next
            prefs.edit().putString(KEY_CONFIG_JSON, json.encodeToString(next)).apply()
        }
    }

    companion object {
        private const val KEY_CONFIG_JSON = "app_config_v1"
    }
}
