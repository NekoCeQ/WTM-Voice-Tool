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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean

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

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as WtmVoiceApp
    private val configStore = app.configStore
    private val storageManager = app.storageManager
    private val repository = app.voicePackRepository
    private val pcAdapter = app.pcVoicePackAdapter
    private val previewPlayer = AudioPreviewPlayer()
    private val studioDraftStore = StudioDraftStore(app)

    val config: StateFlow<AppConfig> = configStore.config
    val storageOverview: StateFlow<StorageOverview> = storageManager.overview
    val packs: StateFlow<List<VoicePack>> = repository.packs
    val backupManifest: StateFlow<BackupManifest> = repository.backupManifest
    val hotSwapStatus: StateFlow<HotSwapStatus> = HotSwapService.status
    val adbPairingState: StateFlow<AdbPairingUiState> = AdbPairingService.state

    private val _selectedTab = MutableStateFlow(AppTab.HOME)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _workshopSubTab = MutableStateFlow(WorkshopSubTab.PC_ADAPTER)
    val workshopSubTab: StateFlow<WorkshopSubTab> = _workshopSubTab.asStateFlow()

    private val _pendingSmartZip = MutableStateFlow<SmartZipPrompt?>(null)
    val pendingSmartZip: StateFlow<SmartZipPrompt?> = _pendingSmartZip.asStateFlow()

    private val _corruptedImportPack = MutableStateFlow<VoicePack?>(null)
    val corruptedImportPack: StateFlow<VoicePack?> = _corruptedImportPack.asStateFlow()

    private val _gameFiles = MutableStateFlow<List<GameSoundItem>>(emptyList())
    val gameFiles: StateFlow<List<GameSoundItem>> = _gameFiles.asStateFlow()

    private val _isScanningGameDir = MutableStateFlow(false)
    val isScanningGameDir: StateFlow<Boolean> = _isScanningGameDir.asStateFlow()

    private val _pcSession = MutableStateFlow<PcAdaptSession?>(null)
    val pcSession: StateFlow<PcAdaptSession?> = _pcSession.asStateFlow()

    private val _pcSuggestedAuthor = MutableStateFlow<String?>(null)
    val pcSuggestedAuthor: StateFlow<String?> = _pcSuggestedAuthor.asStateFlow()

    private val _wtLiveState = MutableStateFlow(WtLiveUiState())
    val wtLiveState: StateFlow<WtLiveUiState> = _wtLiveState.asStateFlow()

    private var wtLiveFetchJob: Job? = null
    private var wtLiveDownloadJob: Job? = null

    private val _studioState = MutableStateFlow(StudioState())
    val studioState: StateFlow<StudioState> = _studioState.asStateFlow()

    private val _busyTask = MutableStateFlow<BusyTask?>(null)
    val busyTask: StateFlow<BusyTask?> = _busyTask.asStateFlow()

    @Volatile
    private var activeCancelFlag: AtomicBoolean? = null
    private var activeCancellableJob: Job? = null
    private val exclusiveTaskRunning = AtomicBoolean(false)

    private fun tryAcquireExclusiveTask(): Boolean {
        if (_busyTask.value != null || !exclusiveTaskRunning.compareAndSet(false, true)) {
            toast("已有任务正在进行，请等待完成或先取消")
            return false
        }
        return true
    }

    private fun releaseExclusiveTask() {
        _busyTask.value = null
        exclusiveTaskRunning.set(false)
    }

    fun cancelCurrentTask() {
        val flag = activeCancelFlag
        val job = activeCancellableJob
        if (flag == null && job == null) {
            releaseExclusiveTask()
            return
        }
        flag?.set(true)
        job?.cancel()
        _busyTask.value = _busyTask.value?.copy(message = "正在等待后台任务安全收尾...", cancellable = false)
        // Safety timeout: if a blocking native/IO call ignores cancellation, unlock UI after 2.5s
        viewModelScope.launch {
            delay(2500L)
            if (activeCancelFlag === flag && activeCancellableJob === job) {
                activeCancelFlag = null
                activeCancellableJob = null
                releaseExclusiveTask()
            }
        }
        toast("正在终止当前任务")
    }

    private val _updateState = MutableStateFlow(UpdateUiState())
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    private val _logStats = MutableStateFlow(DiagnosticLogStats())
    val logStats: StateFlow<DiagnosticLogStats> = _logStats.asStateFlow()

    private val _logPreviewText = MutableStateFlow<String?>(null)
    val logPreviewText: StateFlow<String?> = _logPreviewText.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<UiToastEvent>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<UiToastEvent> = _snackbarEvents.asSharedFlow()

    private val _shareFileEvent = MutableSharedFlow<Pair<File, String>>(extraBufferCapacity = 4)
    val shareFileEvent: SharedFlow<Pair<File, String>> = _shareFileEvent.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.reloadAll()
            refreshStorageAndGameDir()
            refreshLogStats()
            refreshStudioDraftSummary()
            if (repository.hasPendingInstalledFiles() && !hotSwapStatus.value.isRunning) {
                toast(
                    "检测到上次尚有未还原的语音包修改文件，如进游戏校验异常请先点「还原原版」",
                    ToastLevel.WARNING
                )
            }
        }
        if (configStore.current.autoCheckUpdates) {
            checkForUpdates(manual = false)
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun selectWorkshopSubTab(subTab: WorkshopSubTab) {
        _workshopSubTab.value = subTab
    }

    private fun selectPackAutoSlot(pack: VoicePack) {
        // Only auto-select when adding the very first pack into an empty library
        if (packs.value.any { it.id != pack.id }) return
        configStore.update { cfg ->
            when {
                PackContentDetector.isCannonOnlyPack(pack) ->
                    cfg.copy(selectedCannonPackId = pack.id)
                PackContentDetector.hasCannonContent(pack) ->
                    cfg.copy(selectedPackId = pack.id, selectedCannonPackId = null)
                else ->
                    cfg.copy(selectedPackId = pack.id)
            }
        }
    }

    fun selectVoicePack(packId: String) {
        val pack = packs.value.firstOrNull { it.id == packId } ?: return
        val cfg = configStore.current
        when {
            PackContentDetector.isCannonOnlyPack(pack) -> {
                if (cfg.selectedCannonPackId == packId) {
                    if (cfg.selectedPackId != null) {
                        configStore.update { it.copy(selectedCannonPackId = null) }
                        toast("已取消叠加音效包「${pack.name}」")
                    }
                } else {
                    configStore.update { it.copy(selectedCannonPackId = packId) }
                    if (cfg.selectedPackId != null) {
                        toast("已叠加音效包「${pack.name}」，将与当前语音包同时生效")
                    }
                }
            }
            PackContentDetector.hasCannonContent(pack) -> {
                configStore.update { it.copy(selectedPackId = packId, selectedCannonPackId = null) }
            }
            else -> {
                if (cfg.selectedPackId == packId && cfg.selectedCannonPackId != null) {
                    configStore.update { it.copy(selectedPackId = null) }
                    toast("已取消选择语音包「${pack.name}」，当前仅保留音效包")
                } else {
                    configStore.update { it.copy(selectedPackId = packId) }
                }
            }
        }
    }

    fun clearSelectedVoiceSlot() {
        if (configStore.current.selectedCannonPackId != null) {
            configStore.update { it.copy(selectedPackId = null) }
        }
    }

    fun clearSelectedCannonSlot() {
        configStore.update { it.copy(selectedCannonPackId = null) }
    }

    fun dismissSmartZipPrompt() {
        _pendingSmartZip.value = null
    }

    fun dismissCorruptedImportPrompt() {
        _corruptedImportPack.value = null
    }

    private fun currentPreloadedReferenceSizes(): Map<String, Long> {
        val cfg = configStore.current
        return PreloadedBankGuard.buildReferenceSizes(
            backupManifest = repository.backupManifest.value,
            gameFiles = _gameFiles.value.map { it.entry },
            hasActivePack = cfg.activePackId != null || cfg.activeCannonPackId != null
        )
    }

    private fun isBankOrFsbName(name: String): Boolean {
        val low = name.lowercase()
        return low.endsWith(".bank") || low.endsWith(".fsb")
    }

    private fun isUnsupportedArchiveName(name: String): Boolean {
        val low = name.lowercase()
        return low.endsWith(".rar") || low.endsWith(".7z")
    }

    fun smartImportZip(uri: Uri) {
        viewModelScope.launch {
            val displayName = withContext(Dispatchers.IO) { queryDisplayName(uri).orEmpty() }
            if (displayName.isNotBlank()) {
                if (isBankOrFsbName(displayName)) {
                    toast("检测到所选为 .bank/.fsb 音频文件，已自动转入「导入 .bank 文件」流程")
                    importBankFiles(listOf(uri), displayName.substringBeforeLast('.').ifBlank { "导入 Bank 语音包" })
                    return@launch
                }
                if (isUnsupportedArchiveName(displayName)) {
                    toast("当前选择的是 RAR/7z 压缩包，暂不支持直接解压；请先用解压软件解压后改用「导入文件夹」")
                    return@launch
                }
            }
            if (!tryAcquireExclusiveTask()) return@launch
            try {
                _busyTask.value = BusyTask("检测压缩包结构", "正在识别语音包格式...")
                val hint = repository.detectPcPackSignature(uri, currentPreloadedReferenceSizes())
                releaseExclusiveTask()
                if (hint.isLikelyPcPack) {
                    _pendingSmartZip.value = SmartZipPrompt(uri = uri, hint = hint)
                } else {
                    importZipPack(uri)
                }
            } finally {
                if (exclusiveTaskRunning.get()) releaseExclusiveTask()
            }
        }
    }

    fun acceptSmartZipAsPcAdapter() {
        val prompt = _pendingSmartZip.value ?: return
        _pendingSmartZip.value = null
        _selectedTab.value = AppTab.WORKSHOP
        _workshopSubTab.value = WorkshopSubTab.PC_ADAPTER
        when {
            prompt.uri != null -> inspectPcZip(prompt.uri)
            prompt.folderUri != null -> inspectPcFolder(prompt.folderUri)
            prompt.bankUris.isNotEmpty() -> inspectPcBankUris(prompt.bankUris, prompt.packName)
        }
    }

    fun acceptSmartZipAsMobilePack() {
        val prompt = _pendingSmartZip.value ?: return
        _pendingSmartZip.value = null
        when {
            prompt.uri != null -> importZipPack(prompt.uri)
            prompt.folderUri != null -> performImportFolderPack(prompt.folderUri)
            prompt.bankUris.isNotEmpty() -> performImportBankFiles(prompt.bankUris, prompt.packName)
        }
    }

    private fun toast(msg: String, level: ToastLevel? = null) {
        val resolved = level ?: inferToastLevel(msg)
        AppLogger.i("UI", msg)
        _snackbarEvents.tryEmit(UiToastEvent(message = msg, level = resolved))
    }

    private fun inferToastLevel(msg: String): ToastLevel {
        val normalized = msg.replace(Regex("\\b0\\s*个?失败"), "")
        return when {
            normalized.contains("失败") || normalized.contains("错误") ||
                normalized.contains("异常") || normalized.contains("无法") ||
                normalized.contains("未通过") || normalized.contains("不存在") ||
                normalized.contains("已禁止") -> ToastLevel.ERROR
            normalized.contains("检测到上次尚有未还原") || normalized.contains("未完成") ||
                normalized.contains("正在进行") || normalized.contains("请至少") ||
                normalized.contains("请选择") || normalized.contains("必须保持") ||
                normalized.contains("不支持") || normalized.contains("不包含") -> ToastLevel.WARNING
            normalized.contains("已自动转入") || normalized.contains("已自动载入") ||
                normalized.contains("已丢弃") || normalized.contains("已停止") ||
                normalized.contains("正在终止") || normalized.contains("已关闭") -> ToastLevel.INFO
            normalized.startsWith("已") || normalized.contains("成功") ||
                normalized.contains("完成") || normalized.contains("已导入") ||
                normalized.contains("已获取") || normalized.contains("已保存") ||
                normalized.contains("已生成") || normalized.contains("已应用") ||
                normalized.contains("已恢复") -> ToastLevel.SUCCESS
            else -> ToastLevel.INFO
        }
    }

    // ==================== Storage & Permissions ====================

    fun verifyStorageOnResume() {
        if (!storageOverview.value.isReady) {
            refreshStorageAndGameDir()
            return
        }
        viewModelScope.launch {
            val alive = storageManager.isActiveProviderStillAlive()
            if (!alive) {
                _gameFiles.value = emptyList()
                AppLogger.w("Storage", "active provider went offline on resume")
            }
        }
    }

    fun refreshStorageAndGameDir() {
        viewModelScope.launch {
            val overview = storageManager.refreshStatuses()
            val selectedStatus = overview.statuses[overview.selectedMode]
            AppLogger.i(
                "Storage",
                "refreshStatuses: selected=${overview.selectedMode.name}, ready=${overview.isReady}, " +
                    "state=${selectedStatus?.state}, msg=${selectedStatus?.message}"
            )
            if (overview.isReady) {
                scanGameSoundDir(silent = true)
            } else {
                _gameFiles.value = emptyList()
            }
        }
    }

    fun requestRootAccess() {
        viewModelScope.launch {
            _busyTask.value = BusyTask("检测 Root 权限", "正在请求 su 授权，请在弹窗中允许...")
            val overview = storageManager.requestRootAndRefresh()
            _busyTask.value = null
            if (overview.statuses[AccessMode.ROOT]?.isReady == true) {
                toast("Root 权限已获取")
                scanGameSoundDir(silent = true)
            } else {
                toast(overview.statuses[AccessMode.ROOT]?.message ?: "Root 授权失败")
            }
        }
    }

    fun requestShizukuPermission() {
        storageManager.requestShizukuPermission()
    }

    fun onShizukuBinderDead() {
        storageManager.onShizukuBinderDead()
        refreshStorageAndGameDir()
    }

    fun startWirelessAdbNotificationPairing() {
        AdbPairingService.startPairingSearch(app)
        toast("已开启通知栏配对监听，请在系统「无线调试」中点「使用配对码配对设备」")
    }

    fun stopWirelessAdbNotificationPairing() {
        AdbPairingService.stopPairingSearch(app)
        toast("已停止配对监听")
    }

    fun pairAndActivateWirelessAdbManual(host: String, pairingPort: Int, pairingCode: String) {
        viewModelScope.launch {
            _busyTask.value = BusyTask("无线调试配对", "正在与本机 adbd 建立 TLS 配对...")
            val pairRes = storageManager.pairWirelessAdb(host, pairingPort, pairingCode)
            if (pairRes.isFailure) {
                _busyTask.value = null
                toast("配对失败: ${pairRes.exceptionOrNull()?.message ?: "未知错误"}")
                return@launch
            }
            _busyTask.value = BusyTask("激活离线保活", "配对成功，正在启动独立离线守护进程...")
            val actRes = storageManager.activateWirelessAdbDaemon()
            _busyTask.value = null
            actRes.onSuccess { msg ->
                toast(msg)
                scanGameSoundDir(silent = true)
            }.onFailure { e ->
                toast("配对成功，但自动激活未完成: ${e.message}（可手动点「一键激活保活」）")
            }
        }
    }

    fun activateWirelessAdbDaemon(manualHost: String? = null, manualPort: Int? = null) {
        viewModelScope.launch {
            _busyTask.value = BusyTask("激活无线 ADB 保活", "正在连接本机无线调试并启动独立守护进程...")
            val res = storageManager.activateWirelessAdbDaemon(manualHost, manualPort)
            _busyTask.value = null
            res.onSuccess { msg ->
                toast(msg)
                scanGameSoundDir(silent = true)
            }.onFailure { e ->
                toast("激活失败: ${e.message}")
            }
        }
    }

    fun stopWirelessAdbDaemon() {
        viewModelScope.launch {
            _busyTask.value = BusyTask("停止保活守护进程", "正在优雅关闭本机 ADB 守护进程...")
            storageManager.stopWirelessAdbDaemon()
            _busyTask.value = null
            toast("已停止离线保活守护进程")
        }
    }

    fun onSafTreeGranted(uri: Uri) {
        viewModelScope.launch {
            _busyTask.value = BusyTask("校验 SAF 目录", "正在检查所选目录是否为游戏语音目录...")
            val checkRes = withContext(Dispatchers.IO) {
                runCatching {
                    val doc = DocumentFile.fromTreeUri(app, uri)
                        ?: error("无法读取所选目录")
                    require(doc.canWrite()) { "所选目录不可写，请重新授权" }
                    val children = doc.listFiles().mapNotNull { it.name }
                    PathSafetyGuard.validateSafDirectory(
                        uriString = uri.toString(),
                        docName = doc.name,
                        topLevelChildNames = children,
                        expectedPackageName = configStore.current.packageName
                    ).getOrThrow()
                }
            }
            _busyTask.value = null

            checkRes.onFailure { e ->
                toast(e.message ?: "所选 SAF 目录未通过安全校验，请重新选择游戏 files/sound 目录")
                return@launch
            }

            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                app.contentResolver.takePersistableUriPermission(uri, flags)
            }
            configStore.update { it.copy(safTreeUri = uri.toString()) }
            storageManager.selectExplicitMode(AccessMode.SAF)
            refreshStorageAndGameDir()
            toast("SAF 目录安全校验通过，已切换为 SAF 引擎")
        }
    }

    fun setPreferredAccessMode(mode: AccessMode) {
        if (mode == AccessMode.SAF && SafStorageProvider.isRestrictedByOs()) {
            toast("Android 13 及以上系统已禁止 SAF 访问 Android/data，请改用内置无线 ADB、Shizuku 或 Root")
            return
        }
        storageManager.selectExplicitMode(mode)
        refreshStorageAndGameDir()
        toast("已切换为「${mode.shortLabel}」权限引擎")
    }

    fun updateGamePathConfig(packageName: String, soundSubPath: String, customOverride: String) {
        val candidate = configStore.current.copy(
            packageName = packageName.trim().ifEmpty { AppConfig.DEFAULT_PACKAGE_NAME },
            soundSubPath = soundSubPath.trim().trim('/'),
            customSoundRootOverride = customOverride.trim().ifEmpty { null }
        )
        val validation = PathSafetyGuard.validateGameSoundPath(candidate.resolvedSoundDir)
        if (validation.isFailure) {
            toast(validation.exceptionOrNull()?.message ?: "目标游戏路径未通过安全校验")
            return
        }
        configStore.update { candidate }
        refreshStorageAndGameDir()
        toast("目标路径已通过校验并更新")
    }

    fun resetGamePathToDefault() {
        configStore.update {
            it.copy(
                packageName = AppConfig.DEFAULT_PACKAGE_NAME,
                soundSubPath = AppConfig.DEFAULT_SOUND_SUB_PATH,
                customSoundRootOverride = null
            )
        }
        refreshStorageAndGameDir()
        toast("已恢复默认路径: ${AppConfig.DEFAULT_SOUND_DIR}")
    }

    fun setAutoBackup(enabled: Boolean) {
        configStore.update { it.copy(autoBackupBeforeApply = enabled) }
    }

    fun setEnableFloatingOverlay(enabled: Boolean) {
        configStore.update { it.copy(enableFloatingOverlay = enabled) }
    }

    fun setAutoRestoreBeforeLaunch(enabled: Boolean) {
        configStore.update { it.copy(autoRestoreBeforeLaunch = enabled) }
    }

    fun setAutoRestoreOnGameExit(enabled: Boolean) {
        configStore.update { it.copy(autoRestoreOnGameExit = enabled) }
    }

    fun setEnableLiquidGlass(enabled: Boolean) {
        configStore.update { it.copy(enableLiquidGlass = enabled) }
    }

    fun setEnableFloatingBottomBar(enabled: Boolean) {
        configStore.update { it.copy(enableFloatingBottomBar = enabled) }
    }

    fun setThemeAccent(accent: ThemeAccent) {
        configStore.update { it.copy(themeAccent = accent) }
    }

    fun setThemeMode(mode: ThemeMode) {
        configStore.update { it.copy(themeMode = mode) }
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        configStore.update { it.copy(autoCheckUpdates = enabled) }
    }

    fun setOnboardingDismissed(dismissed: Boolean) {
        configStore.update { it.copy(onboardingDismissed = dismissed) }
    }

    fun markLaunchGuideShown() {
        configStore.update { it.copy(launchGuideShown = true) }
    }

    fun dismissHeroFlowTipPermanently() {
        configStore.update { it.copy(heroFlowTipDismissed = true) }
        toast("已永久关闭主卡片提示，可随时点顶部「?」或「设置 -> 关于与更新」查看")
    }

    fun acceptDisclaimer() {
        configStore.update { it.copy(disclaimerAccepted = true) }
    }

    fun applyOnboardingQuizResult(
        result: OnboardingQuizResult,
        markDisclaimerAccepted: Boolean = false
    ) {
        val targetMode = if (result.accessMode in AccessMode.selectableModes) {
            result.accessMode
        } else {
            AccessMode.SHIZUKU
        }
        configStore.update {
            it.copy(
                preferredAccessMode = targetMode,
                enableFloatingOverlay = result.enableFloatingOverlay,
                autoRestoreBeforeLaunch = result.autoRestoreBeforeLaunch,
                autoRestoreOnGameExit = result.autoRestoreOnGameExit,
                autoBackupBeforeApply = result.autoBackupBeforeApply,
                disclaimerAccepted = if (markDisclaimerAccepted) true else it.disclaimerAccepted
            )
        }
        storageManager.selectExplicitMode(targetMode)
        refreshStorageAndGameDir()
    }

    fun dismissIntegrityBannerPermanently() {
        configStore.update { it.copy(integrityBannerDismissed = true) }
    }

    // ==================== Diagnostic Logging ====================

    fun setDiagnosticLoggingEnabled(enabled: Boolean) {
        configStore.update { it.copy(enableDiagnosticLogging = enabled) }
        AppLogger.setEnabled(enabled)
        refreshLogStats()
        toast(if (enabled) "已开启诊断日志记录（复现问题后可在此导出）" else "已关闭诊断日志记录")
    }

    fun refreshLogStats() {
        viewModelScope.launch {
            _logStats.value = withContext(Dispatchers.IO) { AppLogger.getStats() }
        }
    }

    fun openLogPreview() {
        viewModelScope.launch {
            val preview = withContext(Dispatchers.IO) { AppLogger.readPreview() }
            _logStats.value = withContext(Dispatchers.IO) { AppLogger.getStats() }
            _logPreviewText.value = preview.ifBlank {
                "当前暂无日志记录。\n\n如需排查问题，请先开启「诊断日志」，复现一次遇到的问题后再点击查看或导出。"
            }
        }
    }

    fun dismissLogPreview() {
        _logPreviewText.value = null
    }

    fun exportDiagnosticLogs() {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val cfg = configStore.current
                    val ov = storageOverview.value
                    val extra = buildString {
                        appendLine("权限引擎: ${cfg.preferredAccessMode.name} (就绪=${ov.isReady})")
                        appendLine("目标路径: ${cfg.resolvedSoundDir}")
                        appendLine("原生音频引擎: ${if (NativeAudioBridge.isAvailable) "libwtm_audio.so 已加载" else "未加载 (回退模式)"}")
                        appendLine("语音包数量: ${packs.value.size} | 备份文件数: ${backupManifest.value.entries.size} | 诊断日志开关: ${cfg.enableDiagnosticLogging}")
                    }
                    val outDir = File(app.filesDir, "exports").apply { mkdirs() }
                    AppLogger.exportToFile(outDir, extra)
                }
            }
            refreshLogStats()
            res.onSuccess { file ->
                _shareFileEvent.tryEmit(file to "text/plain")
            }.onFailure { e ->
                AppLogger.e("Log", "导出日志失败", e)
                toast("导出日志失败: ${e.message}")
            }
        }
    }

    fun clearDiagnosticLogs() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { AppLogger.clearAll() }
            _logPreviewText.value = null
            refreshLogStats()
            toast("已清空所有诊断日志")
        }
    }

    fun dismissUpdateSheet() {
        _updateState.value = _updateState.value.copy(showReleaseSheet = false)
    }

    fun reopenUpdateSheet() {
        if (_updateState.value.availableRelease != null) {
            _updateState.value = _updateState.value.copy(showReleaseSheet = true)
        }
    }

    fun checkForUpdates(manual: Boolean) {
        if (_updateState.value.isChecking) return
        viewModelScope.launch {
            _updateState.value = _updateState.value.copy(
                isChecking = true,
                statusText = "正在查询 GitHub Releases...",
                isError = false
            )
            when (val outcome = UpdateChecker.checkLatestRelease(BuildConfig.VERSION_NAME)) {
                is UpdateCheckOutcome.UpdateAvailable -> {
                    _updateState.value = UpdateUiState(
                        isChecking = false,
                        availableRelease = outcome.release,
                        showReleaseSheet = true,
                        statusText = "发现新版本 v${outcome.release.versionName}",
                        isError = false
                    )
                }
                is UpdateCheckOutcome.UpToDate -> {
                    _updateState.value = UpdateUiState(
                        isChecking = false,
                        availableRelease = null,
                        showReleaseSheet = false,
                        statusText = "当前已是最新版本 (v${outcome.currentVersion})",
                        isError = false
                    )
                    if (manual) {
                        toast("当前已是最新版本 v${outcome.currentVersion}")
                    }
                }
                is UpdateCheckOutcome.Error -> {
                    _updateState.value = _updateState.value.copy(
                        isChecking = false,
                        statusText = if (manual) outcome.message else "点击检查 GitHub Releases 最新版本",
                        isError = manual
                    )
                    if (manual) {
                        toast(outcome.message)
                    }
                }
            }
        }
    }

    fun startSafeLaunchHotSwap(packIds: List<String>, launchGame: Boolean = true) {
        val selected = packIds.distinct().mapNotNull { id -> packs.value.firstOrNull { it.id == id } }
        if (selected.isEmpty()) return
        val combinedName = selected.joinToString(" + ") { it.name }
        HotSwapService.startHotSwap(
            context = app,
            packIds = selected.map { it.id },
            packName = combinedName,
            launchGame = launchGame
        )
        toast(
            if (launchGame) {
                "正在启动游戏与热替换悬浮窗，请等进入游戏主界面后点替换"
            } else {
                "热替换悬浮窗与通知栏控制已开启"
            }
        )
    }

    fun startSafeLaunchHotSwap(packId: String, launchGame: Boolean = true) {
        startSafeLaunchHotSwap(listOf(packId), launchGame)
    }

    fun stopHotSwapSession() {
        HotSwapService.stopHotSwap(app)
        toast("已关闭热替换助手")
    }

    fun triggerHotSwapReplaceNow() {
        HotSwapService.triggerReplaceNow(app)
    }

    fun triggerHotSwapRestoreNow() {
        HotSwapService.triggerRestoreAndStop(app)
    }

    fun scanGameSoundDir(silent: Boolean = false) {
        viewModelScope.launch {
            _isScanningGameDir.value = true
            val res = repository.scanGameSoundDir()
            _isScanningGameDir.value = false
            res.onSuccess { items ->
                _gameFiles.value = items
                AppLogger.i("Storage", "scanGameSoundDir ok: ${items.size} files in ${configStore.current.resolvedSoundDir}")
                if (!silent) toast("扫描完成：共 ${items.size} 个文件")
            }.onFailure { err ->
                AppLogger.e("Storage", "scanGameSoundDir failed", err)
                if (!silent) toast("扫描目录失败: ${err.message}")
            }
        }
    }

    // ==================== Voice Packs ====================

    fun importZipPack(uri: Uri) {
        if (!tryAcquireExclusiveTask()) return
        viewModelScope.launch {
            try {
                _busyTask.value = BusyTask("导入语音包", "正在解析 ZIP 文件...", 0f)
                val res = repository.importFromZipUri(uri) { p, msg ->
                    _busyTask.value = BusyTask("导入语音包", msg, p)
                }
                res.onSuccess { pack ->
                    handleImportedPackSuccess(pack)
                }.onFailure { e ->
                    toast("导入失败: ${e.message}")
                }
            } finally {
                releaseExclusiveTask()
            }
        }
    }

    private fun handleImportedPackSuccess(pack: VoicePack) {
        selectPackAutoSlot(pack)
        val catHint = PackContentDetector.formatSummary(
            PackContentDetector.detectFromPackFiles(pack.files)
        )?.let { " · 包含：$it" }.orEmpty()
        val hasOffsetMismatch = PreloadedBankGuard.findOffsetMismatchFiles(
            pack,
            currentPreloadedReferenceSizes()
        ).isNotEmpty()
        val needsRepair = pack.hasCorruptedFiles || hasOffsetMismatch
        val corruptHint = when {
            pack.hasCorruptedFiles -> " · 警告：含损坏文件，直接替换易爆音，请改用「PC 适配」重铸"
            hasOffsetMismatch -> " · 警告：含旧版非原位文件，请改用「PC 适配」重铸防爆音"
            else -> ""
        }
        toast("已导入「${pack.name}」(${pack.files.size} 个文件$catHint)$corruptHint")
        if (needsRepair) {
            _corruptedImportPack.value = pack
        }
    }

    fun importBankFiles(uris: List<Uri>, packName: String) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val namedUris = withContext(Dispatchers.IO) {
                uris.map { it to (queryDisplayName(it).orEmpty()) }
            }
            if (namedUris.size == 1 && namedUris.first().second.lowercase().endsWith(".zip")) {
                toast("检测到所选为 ZIP 压缩包，已自动转入「导入 ZIP 压缩包」流程")
                smartImportZip(namedUris.first().first)
                return@launch
            }
            val validUris = namedUris
                .filter { (_, name) -> name.isBlank() || isBankOrFsbName(name) }
                .map { it.first }
            if (validUris.isEmpty()) {
                val hasArchive = namedUris.any { (_, name) ->
                    val low = name.lowercase()
                    low.endsWith(".zip") || isUnsupportedArchiveName(low)
                }
                if (hasArchive) {
                    toast("仅支持 .bank / .fsb 音频文件，压缩包请改用「导入 ZIP 压缩包」或解压后「导入文件夹」")
                } else {
                    toast("未找到有效的 .bank / .fsb 音频文件，请重新选择")
                }
                return@launch
            }
            val skippedCount = uris.size - validUris.size
            if (skippedCount > 0) {
                toast("已自动过滤 $skippedCount 个非 .bank/.fsb 文件")
            }
            if (!tryAcquireExclusiveTask()) return@launch
            val hint = try {
                _busyTask.value = BusyTask("检测音频文件", "正在识别语音包格式...")
                repository.detectPcPackSignatureFromUris(validUris, packName, currentPreloadedReferenceSizes())
            } finally {
                releaseExclusiveTask()
            }
            if (hint.isLikelyPcPack) {
                _pendingSmartZip.value = SmartZipPrompt(bankUris = validUris, packName = packName, hint = hint)
            } else {
                performImportBankFiles(validUris, packName)
            }
        }
    }

    private fun performImportBankFiles(uris: List<Uri>, packName: String) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _busyTask.value = BusyTask("导入 Bank 文件", "正在复制并校验...", 0f)
            val res = repository.importFromBankUris(uris, packName) { p, msg ->
                _busyTask.value = BusyTask("导入 Bank 文件", msg, p)
            }
            _busyTask.value = null
            res.onSuccess(::handleImportedPackSuccess).onFailure { e ->
                toast("导入失败: ${e.message}")
            }
        }
    }

    fun importFolderPack(treeUri: Uri) {
        viewModelScope.launch {
            _busyTask.value = BusyTask("检测文件夹结构", "正在识别语音包格式...")
            val hint = repository.detectPcPackSignatureFromFolder(treeUri, currentPreloadedReferenceSizes())
            _busyTask.value = null
            if (hint.isLikelyPcPack) {
                _pendingSmartZip.value = SmartZipPrompt(folderUri = treeUri, hint = hint)
            } else {
                performImportFolderPack(treeUri)
            }
        }
    }

    private fun performImportFolderPack(treeUri: Uri) {
        viewModelScope.launch {
            _busyTask.value = BusyTask("导入文件夹语音包", "正在扫描文件夹...", 0f)
            val res = repository.importFromFolderUri(treeUri) { p, msg ->
                _busyTask.value = BusyTask("导入文件夹语音包", msg, p)
            }
            _busyTask.value = null
            res.onSuccess(::handleImportedPackSuccess).onFailure { e ->
                toast("导入失败: ${e.message}")
            }
        }
    }

    fun applyVoicePack(packId: String) {
        if (!tryAcquireExclusiveTask()) return
        viewModelScope.launch {
            try {
                _busyTask.value = BusyTask("应用语音包", "正在准备文件...", 0f)
                val res = repository.applyPack(packId) { p, msg ->
                    _busyTask.value = BusyTask("应用语音包", msg, p)
                }
                res.onSuccess { r ->
                    AppLogger.i("Pack", "applyPack ok: ${r.packName}, replaced=${r.replacedCount}, backedUp=${r.backedUpCount}")
                    toast("已应用「${r.packName}」：替换 ${r.replacedCount} 个，新备份 ${r.backedUpCount} 个原版文件")
                    scanGameSoundDir(silent = true)
                }.onFailure { e ->
                    AppLogger.e("Pack", "applyPack failed: packId=$packId", e)
                    toast("应用失败: ${e.message}")
                }
            } finally {
                releaseExclusiveTask()
            }
        }
    }

    fun restoreOriginalVoice() {
        if (!tryAcquireExclusiveTask()) return
        viewModelScope.launch {
            try {
                _busyTask.value = BusyTask("还原原版语音", "正在恢复备份文件...", 0f)
                val res = repository.restoreOriginal { p, msg ->
                    _busyTask.value = BusyTask("还原原版语音", msg, p)
                }
                res.onSuccess { r ->
                    AppLogger.i("Pack", "restoreOriginal ok: restored=${r.restoredCount}, deletedAdded=${r.deletedAddedCount}")
                    if (HotSwapService.status.value.isRunning) {
                        HotSwapService.stopHotSwap(app)
                    }
                    toast("还原完成：恢复 ${r.restoredCount} 个原版文件，清理 ${r.deletedAddedCount} 个新增文件")
                    scanGameSoundDir(silent = true)
                }.onFailure { e ->
                    AppLogger.e("Pack", "restoreOriginal failed", e)
                    toast("还原失败: ${e.message}")
                }
            } finally {
                releaseExclusiveTask()
            }
        }
    }

    fun clearBackupVault() {
        viewModelScope.launch {
            repository.clearBackupVault().onSuccess {
                toast("已清空本地原版备份库")
                scanGameSoundDir(silent = true)
            }.onFailure { e ->
                toast("清空失败: ${e.message}")
            }
        }
    }

    fun updatePackMeta(packId: String, name: String, author: String, version: String, desc: String) {
        viewModelScope.launch {
            repository.updatePackMetadata(packId, name, author, version, desc)
                .onSuccess { toast("已保存语音包信息") }
                .onFailure { toast("保存失败: ${it.message}") }
        }
    }

    fun dismissPackReAdaptNotice(packId: String) {
        viewModelScope.launch {
            repository.dismissPackReAdaptNotice(packId, PcVoicePackAdapter.CURRENT_ADAPTER_ENGINE_VERSION)
                .onSuccess { toast("已忽略该语音包的重新适配提醒") }
                .onFailure { toast("操作失败: ${it.message}") }
        }
    }

    fun deletePack(packId: String) {
        viewModelScope.launch {
            repository.deletePack(packId)
                .onSuccess { toast("已删除语音包") }
                .onFailure { toast("删除失败: ${it.message}") }
        }
    }

    fun exportPackZip(packId: String) {
        viewModelScope.launch {
            _busyTask.value = BusyTask("导出语音包", "正在打包 ZIP...")
            val res = repository.exportPackToZip(packId)
            _busyTask.value = null
            res.onSuccess { file ->
                _shareFileEvent.tryEmit(file to "application/zip")
            }.onFailure { e ->
                toast("导出失败: ${e.message}")
            }
        }
    }

    fun boostVoicePackVolume(
        packId: String,
        preset: VolumeBoostPreset,
        overwriteExisting: Boolean,
        newPackName: String? = null,
        selectedRelativePaths: Set<String>? = null,
        suppressNoise: Boolean = true
    ) {
        if (!preset.isActive) {
            toast("请选择需要增强的音量档位")
            return
        }
        if (!tryAcquireExclusiveTask()) return
        val cancelFlag = AtomicBoolean(false)
        activeCancelFlag = cancelFlag
        activeCancellableJob = viewModelScope.launch {
            val startMs = System.currentTimeMillis()
            try {
                AppLogger.i(
                    "Boost",
                    "start: packId=$packId, preset=${preset.name}, overwrite=$overwriteExisting, " +
                        "suppressNoise=$suppressNoise, selected=${selectedRelativePaths?.size ?: -1}, native=${NativeAudioBridge.isAvailable}"
                )
                _busyTask.value = BusyTask("音量增强 (${preset.shortLabel})", "正在加载音频码本与准备解码...", 0f, cancellable = true)
                val res = withContext(Dispatchers.IO) {
                    FsbVorbisRebuilder.ensureLoaded(app)
                    repository.boostVoicePackVolume(
                        packId = packId,
                        preset = preset,
                        overwriteExisting = overwriteExisting,
                        newPackName = newPackName,
                        selectedRelativePaths = selectedRelativePaths,
                        suppressNoise = suppressNoise,
                        externalSampleDecoderFactory = { FsbVorbisBatchDecoder() },
                        isCancelled = { cancelFlag.get() },
                        onProgress = { p, msg ->
                            if (!cancelFlag.get()) {
                                _busyTask.value = BusyTask("音量增强 (${preset.shortLabel})", msg, p, cancellable = true)
                            }
                        }
                    )
                }
                if (cancelFlag.get()) return@launch
                res.onSuccess { boostedPack ->
                    val elapsedSec = (System.currentTimeMillis() - startMs) / 1000.0
                    AppLogger.i("Boost", "done: pack=${boostedPack.name}, elapsed=${"%.1f".format(elapsedSec)}s")
                    selectPackAutoSlot(boostedPack)
                    val modeTip = when {
                        overwriteExisting -> "已覆盖原语音包"
                        packs.value.none { it.id != boostedPack.id } -> "已另存为新语音包并设为当前选中"
                        else -> "已另存为新语音包"
                    }
                    toast("「${boostedPack.name}」音量增强完成（${preset.shortLabel}），$modeTip")
                }.onFailure { e ->
                    if (e !is CancellationException) {
                        AppLogger.e("Boost", "failed: packId=$packId", e)
                        toast("音量增强失败: ${e.message ?: "未知错误"}")
                    }
                }
            } finally {
                if (activeCancelFlag === cancelFlag) {
                    activeCancelFlag = null
                    activeCancellableJob = null
                    releaseExclusiveTask()
                }
            }
        }
    }

    fun exportGameFile(entry: GameFileEntry) {
        viewModelScope.launch {
            _busyTask.value = BusyTask("提取游戏音频", "正在提取 ${entry.name}...")
            val outDir = File(app.filesDir, "exports").apply { mkdirs() }
            val dest = File(outDir, entry.name)
            val res = repository.extractGameFileToLocal(entry, dest)
            _busyTask.value = null
            res.onSuccess { file ->
                _shareFileEvent.tryEmit(file to "application/octet-stream")
            }.onFailure { e ->
                toast("提取失败: ${e.message}")
            }
        }
    }

    // ==================== PC Adapter ====================

    fun inspectPcZip(uri: Uri) {
        viewModelScope.launch {
            val displayName = withContext(Dispatchers.IO) { queryDisplayName(uri).orEmpty() }
            if (displayName.isNotBlank()) {
                if (isBankOrFsbName(displayName)) {
                    toast("检测到所选为 .bank 音频文件，已自动载入 PC 适配")
                    inspectPcBankUris(listOf(uri), displayName.substringBeforeLast('.').ifBlank { "PC 适配 Bank" })
                    return@launch
                }
                if (isUnsupportedArchiveName(displayName)) {
                    toast("暂不支持直接解析 RAR/7z 压缩包，请先用解压软件解压后改用「选择文件夹」")
                    return@launch
                }
            }
            if (!tryAcquireExclusiveTask()) return@launch
            try {
                _busyTask.value = BusyTask("分析 PC 语音包", "正在解压并解析 FMOD Bank 结构...")
                pcAdapter.disposeSession(_pcSession.value)
                _pcSuggestedAuthor.value = null
                val res = pcAdapter.inspectZip(uri, LanguageTarget.AUTO_MATCH)
                res.onSuccess { session ->
                    _pcSession.value = session
                    val enabledCount = session.items.count { it.enabled }
                    AppLogger.i(
                        "PcAdapter",
                        "inspectZip ok: source=${session.sourceName}, banks=${session.items.size}, " +
                            "enabled=$enabledCount, skipped=${session.skippedFilesCount}, eventGraph=${session.eventOverrides != null}"
                    )
                    toast("已识别 ${session.items.size} 个 .bank 文件（已自动忽略 ${session.skippedFilesCount} 个端游非音频文件）")
                }.onFailure { e ->
                    AppLogger.e("PcAdapter", "inspectZip failed", e)
                    toast("解析 PC 语音包失败: ${e.message}")
                }
            } finally {
                releaseExclusiveTask()
            }
        }
    }

    fun inspectPcFolder(treeUri: Uri) {
        viewModelScope.launch {
            _busyTask.value = BusyTask("分析 PC 语音包", "正在扫描目录与解析 FMOD Bank...")
            pcAdapter.disposeSession(_pcSession.value)
            _pcSuggestedAuthor.value = null
            val res = pcAdapter.inspectFolder(treeUri, LanguageTarget.AUTO_MATCH)
            _busyTask.value = null
            res.onSuccess { session ->
                _pcSession.value = session
                toast("已识别 ${session.items.size} 个 .bank 文件")
            }.onFailure { e ->
                toast("解析文件夹失败: ${e.message}")
            }
        }
    }

    fun inspectPcBankUris(uris: List<Uri>, packName: String) {
        viewModelScope.launch {
            _busyTask.value = BusyTask("分析 PC 语音包", "正在读取音频文件并解析 FMOD Bank...")
            pcAdapter.disposeSession(_pcSession.value)
            _pcSuggestedAuthor.value = null
            val res = pcAdapter.inspectBankUris(uris, packName, LanguageTarget.AUTO_MATCH)
            _busyTask.value = null
            res.onSuccess { session ->
                _pcSession.value = session
                toast("已识别 ${session.items.size} 个 .bank 文件")
            }.onFailure { e ->
                toast("解析音频文件失败: ${e.message}")
            }
        }
    }

    fun changePcLanguageTarget(target: LanguageTarget) {
        val current = _pcSession.value ?: return
        _pcSession.value = pcAdapter.rematchSession(current, target)
    }

    fun setPcVolumeBoost(preset: VolumeBoostPreset) {
        val current = _pcSession.value ?: return
        _pcSession.value = current.copy(volumeBoost = preset)
    }

    fun togglePcMappingEnabled(itemId: String, enabled: Boolean) {
        val current = _pcSession.value ?: return
        val updatedItems = current.items.map { if (it.id == itemId) it.copy(enabled = enabled) else it }
        _pcSession.value = current.copy(
            items = updatedItems,
            pooledSfxNotice = com.wtmt.voicechanger.adapter.PcVoicePackAdapter.buildPooledSfxNotice(
                items = updatedItems,
                sfxPoolTargetPaths = current.sfxPoolTargetPaths
            )
        )
    }

    fun updatePcMappingTarget(itemId: String, newTargetRelativePath: String) {
        val current = _pcSession.value ?: return
        val cleaned = newTargetRelativePath.trim()
        if (cleaned.isEmpty() || cleaned.contains(" / ")) return
        val matchedExisting = current.detectedGameBanks.any { it.equals(cleaned, ignoreCase = true) }
        val updatedItems = current.items.map { item ->
            if (item.id == itemId) {
                if (matchedExisting) {
                    item.copy(
                        targetRelativePath = cleaned,
                        confidence = MatchConfidence.EXACT,
                        enabled = true,
                        note = "已手动映射到手游目标文件 · 将以手游原版为模板无损移植音轨"
                    )
                } else {
                    item.copy(targetRelativePath = cleaned)
                }
            } else {
                item
            }
        }
        _pcSession.value = current.copy(
            items = updatedItems,
            pooledSfxNotice = com.wtmt.voicechanger.adapter.PcVoicePackAdapter.buildPooledSfxNotice(
                items = updatedItems,
                sfxPoolTargetPaths = current.sfxPoolTargetPaths
            )
        )
    }

    fun clearPcSession() {
        pcAdapter.disposeSession(_pcSession.value)
        _pcSession.value = null
        _pcSuggestedAuthor.value = null
    }

    fun buildAdaptedMobilePack(packName: String, author: String) {
        val session = _pcSession.value ?: return
        if (!tryAcquireExclusiveTask()) return
        val cancelFlag = AtomicBoolean(false)
        activeCancelFlag = cancelFlag
        activeCancellableJob = viewModelScope.launch {
            try {
                _busyTask.value = BusyTask("生成手游语音包", "正在转换并写入语音包库...", 0f, cancellable = true)
                val res = pcAdapter.buildMobilePack(
                    session = session,
                    packName = packName,
                    author = author,
                    isCancelled = { cancelFlag.get() }
                ) { p, msg ->
                    if (!cancelFlag.get()) {
                        _busyTask.value = BusyTask("生成手游语音包", msg, p, cancellable = true)
                    }
                }
                if (cancelFlag.get()) return@launch
                res.onSuccess { pack ->
                    AppLogger.i("PcAdapter", "buildMobilePack ok: name=${pack.name}, files=${pack.files.size}, desc=${pack.description}")
                    pcAdapter.disposeSession(session)
                    _pcSession.value = null
                    _pcSuggestedAuthor.value = null
                    selectPackAutoSlot(pack)
                    _selectedTab.value = AppTab.HOME
                    val summary = pack.description.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                    toast("已生成「${pack.name}」$summary")
                }.onFailure { e ->
                    if (e !is CancellationException) {
                        AppLogger.e("PcAdapter", "buildMobilePack failed", e)
                        toast("生成失败: ${e.message}")
                    }
                }
            } finally {
                if (activeCancelFlag === cancelFlag) {
                    activeCancelFlag = null
                    activeCancellableJob = null
                    releaseExclusiveTask()
                }
            }
        }
    }

    fun importPcSessionDirectlyAsMobilePack() {
        val session = _pcSession.value ?: return
        viewModelScope.launch {
            _busyTask.value = BusyTask("直接导入手游语音包", "正在写入语音包库...", 0f)
            val res = pcAdapter.importSessionDirectlyAsMobilePack(
                session = session,
                packName = session.sourceName
            ) { p, msg ->
                _busyTask.value = BusyTask("直接导入手游语音包", msg, p)
            }
            _busyTask.value = null
            res.onSuccess { pack ->
                AppLogger.i("PcAdapter", "directImport ok: name=${pack.name}, files=${pack.files.size}")
                pcAdapter.disposeSession(session)
                _pcSession.value = null
                _pcSuggestedAuthor.value = null
                selectPackAutoSlot(pack)
                _selectedTab.value = AppTab.HOME
                val catHint = PackContentDetector.formatSummary(
                    PackContentDetector.detectFromPackFiles(pack.files)
                )
                val catSuffix = if (catHint != null) " · 包含: $catHint" else ""
                toast("已直接导入「${pack.name}」(${pack.files.size} 个文件$catSuffix)")
            }.onFailure { e ->
                AppLogger.e("PcAdapter", "directImport failed", e)
                toast("直接导入失败: ${e.message}")
            }
        }
    }

    // ==================== WT Live Sound Browser ====================

    fun acceptWtLiveDisclaimer() {
        configStore.update { it.copy(wtLiveDisclaimerAccepted = true) }
        if (!_wtLiveState.value.hasLoadedOnce && !_wtLiveState.value.isLoading) {
            refreshWtLiveFeed()
        }
    }

    fun setWtLiveSort(sort: WtLiveSort) {
        if (_wtLiveState.value.sort == sort && _wtLiveState.value.hasLoadedOnce) return
        _wtLiveState.value = _wtLiveState.value.copy(sort = sort)
        if (configStore.current.wtLiveDisclaimerAccepted) {
            refreshWtLiveFeed()
        }
    }

    fun setWtLiveQuery(query: String) {
        _wtLiveState.value = _wtLiveState.value.copy(query = query)
        if (configStore.current.wtLiveDisclaimerAccepted) {
            refreshWtLiveFeed()
        }
    }

    fun setWtLiveCategory(category: WtLiveCategory?) {
        _wtLiveState.value = _wtLiveState.value.copy(selectedCategory = category)
    }

    fun refreshWtLiveFeed() {
        wtLiveFetchJob?.cancel()
        val sort = _wtLiveState.value.sort
        val query = _wtLiveState.value.query
        _wtLiveState.value = _wtLiveState.value.copy(
            isLoading = true,
            isLoadingMore = false,
            error = null
        )
        wtLiveFetchJob = viewModelScope.launch {
            val res = WtLiveClient.fetchSoundFeed(page = 0, sort = sort, rawQuery = query)
            res.onSuccess { feedPage ->
                _wtLiveState.value = _wtLiveState.value.copy(
                    items = feedPage.items,
                    page = feedPage.page,
                    hasMore = feedPage.hasMore,
                    isLoading = false,
                    isLoadingMore = false,
                    error = null,
                    hasLoadedOnce = true
                )
            }.onFailure { e ->
                if (e is CancellationException) return@onFailure
                AppLogger.e("WtLive", "refresh failed", e)
                _wtLiveState.value = _wtLiveState.value.copy(
                    isLoading = false,
                    isLoadingMore = false,
                    error = e.message ?: "网络请求失败，请检查网络连接",
                    hasLoadedOnce = true
                )
            }
        }
    }

    fun loadMoreWtLiveFeed() {
        val cur = _wtLiveState.value
        if (cur.isLoading || cur.isLoadingMore || !cur.hasMore) return
        val nextPage = cur.page + 1
        _wtLiveState.value = cur.copy(isLoadingMore = true, error = null)
        wtLiveFetchJob = viewModelScope.launch {
            val res = WtLiveClient.fetchSoundFeed(page = nextPage, sort = cur.sort, rawQuery = cur.query)
            res.onSuccess { feedPage ->
                val existingIds = _wtLiveState.value.items.mapTo(HashSet()) { it.id }
                val merged = _wtLiveState.value.items + feedPage.items.filter { it.id !in existingIds }
                _wtLiveState.value = _wtLiveState.value.copy(
                    items = merged,
                    page = feedPage.page,
                    hasMore = feedPage.hasMore,
                    isLoadingMore = false,
                    error = null
                )
            }.onFailure { e ->
                if (e is CancellationException) return@onFailure
                AppLogger.e("WtLive", "loadMore failed: page=$nextPage", e)
                _wtLiveState.value = _wtLiveState.value.copy(isLoadingMore = false)
                toast("加载更多失败: ${e.message}")
            }
        }
    }

    fun cancelWtLiveDownload() {
        wtLiveDownloadJob?.cancel()
        wtLiveDownloadJob = null
        _wtLiveState.value = _wtLiveState.value.copy(
            downloadingItemId = null,
            downloadProgress = -1f,
            downloadStatusText = "",
            downloadSpeedBytesPerSec = 0L
        )
    }

    fun downloadAndAdaptWtLiveItem(item: WtLiveSoundItem) {
        downloadWtLiveItemInternal(item, saveOnly = false)
    }

    fun downloadWtLiveItemToDownloads(item: WtLiveSoundItem) {
        downloadWtLiveItemInternal(item, saveOnly = true)
    }

    private fun downloadWtLiveItemInternal(item: WtLiveSoundItem, saveOnly: Boolean) {
        if (_wtLiveState.value.downloadingItemId != null) {
            toast("已有下载任务正在进行，请等待完成或先取消")
            return
        }
        val lowerName = item.fileName.lowercase()
        if (!saveOnly && isUnsupportedArchiveName(lowerName)) {
            toast("该资源为 RAR/7z 格式，请点「保存到下载目录」高速下载后解压，再使用文件夹导入")
            return
        }
        val dlDir = File(app.cacheDir, "wtlive_downloads").apply { mkdirs() }
        val safeName = WtLiveClient.sanitizeFileName(item.fileName, item.id)
        val destFile = File(dlDir, "${item.id}_$safeName")

        _wtLiveState.value = _wtLiveState.value.copy(
            downloadingItemId = item.id,
            downloadProgress = if (item.fileSizeBytes > 0L) 0f else -1f,
            downloadStatusText = "正在连接 WT Live...",
            downloadSpeedBytesPerSec = 0L
        )

        wtLiveDownloadJob = viewModelScope.launch {
            var lastSpeedSampleMs = System.currentTimeMillis()
            var lastSpeedSampleBytes = 0L
            var smoothedSpeedBytesPerSec = 0L
            try {
                val dlRes = WtLiveClient.downloadArchive(
                    url = item.downloadUrl,
                    destFile = destFile,
                    expectedSize = item.fileSizeBytes
                ) { downloaded, total ->
                    val now = System.currentTimeMillis()
                    val deltaMs = now - lastSpeedSampleMs
                    if (deltaMs >= 400L) {
                        val deltaBytes = (downloaded - lastSpeedSampleBytes).coerceAtLeast(0L)
                        val instant = (deltaBytes * 1000L) / deltaMs
                        smoothedSpeedBytesPerSec = if (smoothedSpeedBytesPerSec <= 0L) {
                            instant
                        } else {
                            (smoothedSpeedBytesPerSec * 3L + instant * 7L) / 10L
                        }
                        lastSpeedSampleMs = now
                        lastSpeedSampleBytes = downloaded
                    }
                    val progress = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else -1f
                    val dlMb = String.format(java.util.Locale.US, "%.1f", downloaded / (1024f * 1024f))
                    val speedSuffix = if (smoothedSpeedBytesPerSec > 0L) {
                        " · ${formatTransferSpeed(smoothedSpeedBytesPerSec)}"
                    } else {
                        ""
                    }
                    val text = if (total > 0L) {
                        val totalMb = String.format(java.util.Locale.US, "%.1f", total / (1024f * 1024f))
                        val pct = (progress * 100f).toInt().coerceIn(0, 100)
                        "$dlMb / $totalMb MB$speedSuffix ($pct%)"
                    } else {
                        "下载中 $dlMb MB$speedSuffix"
                    }
                    _wtLiveState.value = _wtLiveState.value.copy(
                        downloadProgress = progress,
                        downloadStatusText = text,
                        downloadSpeedBytesPerSec = smoothedSpeedBytesPerSec
                    )
                }

                val downloadedFile = dlRes.getOrElse { e ->
                    if (e is CancellationException) return@launch
                    AppLogger.e("WtLive", "download failed: id=${item.id}", e)
                    toast("下载失败: ${e.message}")
                    return@launch
                }

                if (saveOnly) {
                    try {
                        _wtLiveState.value = _wtLiveState.value.copy(
                            downloadStatusText = "正在写入系统下载目录..."
                        )
                        val exportRes = com.wtmt.voicechanger.util.DownloadExportHelper.saveFileToPublicDownloads(
                            context = app,
                            sourceFile = downloadedFile,
                            displayName = safeName
                        )
                        exportRes.onSuccess { savedPath ->
                            AppLogger.i("WtLive", "save to downloads ok: id=${item.id}, path=$savedPath")
                            toast("已保存到 $savedPath")
                        }.onFailure { e ->
                            AppLogger.e("WtLive", "save to downloads failed: id=${item.id}", e)
                            toast("保存失败: ${e.message}")
                        }
                    } finally {
                        runCatching { downloadedFile.delete() }
                    }
                    return@launch
                }

                if (!tryAcquireExclusiveTask()) {
                    runCatching { downloadedFile.delete() }
                    toast("已下载完成，但当前有其他任务进行中，请稍后再试")
                    return@launch
                }
                try {
                    _busyTask.value = BusyTask("分析 WT Live 语音包", "正在解压并解析 FMOD Bank 结构...")
                    pcAdapter.disposeSession(_pcSession.value)
                    val adaptRes = pcAdapter.inspectLocalZipFile(
                        zipFile = downloadedFile,
                        displayName = item.fileName.substringBeforeLast('.').ifBlank { item.fileName },
                        target = LanguageTarget.AUTO_MATCH
                    )
                    adaptRes.onSuccess { session ->
                        _pcSession.value = session
                        _pcSuggestedAuthor.value = "${item.authorName} · WT Live"
                        _workshopSubTab.value = WorkshopSubTab.PC_ADAPTER
                        AppLogger.i(
                            "WtLive",
                            "download+adapt ok: id=${item.id}, banks=${session.items.size}, author=${item.authorName}"
                        )
                        toast("已导入 PC 适配：识别到 ${session.items.size} 个 .bank 文件")
                    }.onFailure { e ->
                        AppLogger.e("WtLive", "adapt failed: id=${item.id}", e)
                        toast("解析失败: ${e.message}")
                    }
                } finally {
                    releaseExclusiveTask()
                    runCatching { downloadedFile.delete() }
                }
            } finally {
                _wtLiveState.value = _wtLiveState.value.copy(
                    downloadingItemId = null,
                    downloadProgress = -1f,
                    downloadStatusText = "",
                    downloadSpeedBytesPerSec = 0L
                )
                wtLiveDownloadJob = null
            }
        }
    }

    private fun formatTransferSpeed(bytesPerSec: Long): String {
        return when {
            bytesPerSec >= 1024L * 1024L -> String.format(
                java.util.Locale.US,
                "%.1f MB/s",
                bytesPerSec / (1024f * 1024f)
            )
            bytesPerSec >= 1024L -> String.format(
                java.util.Locale.US,
                "%.0f KB/s",
                bytesPerSec / 1024f
            )
            else -> "$bytesPerSec B/s"
        }
    }

    // ==================== Voice Studio ====================

    fun openGameFileInStudio(entry: GameFileEntry) {
        viewModelScope.launch {
            _busyTask.value = BusyTask("加载至自制工坊", "正在从游戏目录提取 ${entry.name}...")
            val studioDir = File(app.cacheDir, "studio_workspace").apply { mkdirs() }
            val localFile = File(studioDir, entry.name)
            val res = repository.extractGameFileToLocal(entry, localFile)
            _busyTask.value = null
            res.onSuccess { file ->
                loadBankIntoStudio(file, entry.relativePath)
                _selectedTab.value = AppTab.WORKSHOP
                _workshopSubTab.value = WorkshopSubTab.STUDIO
            }.onFailure { e ->
                toast("提取失败: ${e.message}")
            }
        }
    }

    fun openPackFileInStudio(packId: String, relativePath: String) {
        val file = repository.getPackFile(packId, relativePath)
        if (!file.exists()) {
            toast("本地文件不存在")
            return
        }
        loadBankIntoStudio(file, relativePath)
        _selectedTab.value = AppTab.WORKSHOP
        _workshopSubTab.value = WorkshopSubTab.STUDIO
    }

    fun openLocalBankUriInStudio(uri: Uri) {
        viewModelScope.launch {
            val previewName = withContext(Dispatchers.IO) { queryDisplayName(uri).orEmpty() }
            if (previewName.isNotBlank() && !isBankOrFsbName(previewName)) {
                val low = previewName.lowercase()
                if (low.endsWith(".zip") || isUnsupportedArchiveName(low)) {
                    toast("自制工坊仅支持打开单个 .bank / .fsb 文件，压缩包请先解压")
                } else {
                    toast("所选文件不是 .bank / .fsb 音频容器，请重新选择")
                }
                return@launch
            }
            if (!tryAcquireExclusiveTask()) return@launch
            val copyRes = try {
                _busyTask.value = BusyTask("解析本地 Bank", "正在复制并读取 FMOD 结构...")
                withContext(Dispatchers.IO) {
                    runCatching {
                        val fileName = previewName.ifBlank { "custom.bank" }
                        val studioDir = File(app.cacheDir, "studio_workspace").apply { mkdirs() }
                        val localFile = File(studioDir, fileName)
                        val ins = app.contentResolver.openInputStream(uri) ?: error("无法读取所选文件")
                        ins.use { input ->
                            FileOutputStream(localFile).use { output ->
                                input.copyTo(output, 64 * 1024)
                            }
                        }
                        localFile to fileName
                    }
                }
            } finally {
                releaseExclusiveTask()
            }
            copyRes.onSuccess { (file, name) ->
                loadBankIntoStudio(file, name)
            }.onFailure { e ->
                toast("打开失败: ${e.message}")
            }
        }
    }

    private fun refreshStudioDraftSummary() {
        viewModelScope.launch {
            val summary = withContext(Dispatchers.IO) { studioDraftStore.loadSummary() }
            _studioState.value = _studioState.value.copy(draftSummary = summary)
        }
    }

    private fun isPreloadedBankName(targetRelPath: String, fileName: String): Boolean {
        val targetName = targetRelPath.replace('\\', '/').substringAfterLast('/').lowercase()
        val srcName = fileName.replace('\\', '/').substringAfterLast('/').lowercase()
        return targetName in PreloadedBankGuard.PRELOADED_BANK_NAMES ||
            srcName in PreloadedBankGuard.PRELOADED_BANK_NAMES
    }

    private fun loadBankIntoStudio(file: File, targetRelPath: String) {
        previewPlayer.stop()
        viewModelScope.launch {
            _busyTask.value = BusyTask("解析 FMOD Bank", "正在解析 ${file.name}...")
            val loadRes = withContext(Dispatchers.IO) {
                runCatching {
                    FsbVorbisRebuilder.ensureLoaded(app)
                    val info = FmodBankParser.parse(file).getOrThrow()
                    if (!info.isValidFmodFile || info.fsb5Blocks.isEmpty()) {
                        return@runCatching Triple(info, null as File?, null as Pair<Fsb5Mode, StudioDraftSummary?>?)
                    }
                    val preloaded = isPreloadedBankName(targetRelPath, file.name)
                    val defaultOutMode = if (preloaded) {
                        Fsb5Mode.FADPCM
                    } else if (info.primaryMode == Fsb5Mode.PCM16) {
                        Fsb5Mode.PCM16
                    } else {
                        Fsb5Mode.FADPCM
                    }
                    val draftFile = studioDraftStore.startNewDraft(
                        sourceFile = file,
                        sourceFileName = file.name,
                        targetBankRelativePath = targetRelPath,
                        selectedBlockIndex = 0,
                        outputMode = defaultOutMode,
                        volumeBoost = VolumeBoostPreset.ORIGINAL
                    )
                    val summary = studioDraftStore.loadSummary()
                    Triple(info, draftFile, defaultOutMode to summary)
                }
            }
            _busyTask.value = null
            loadRes.onSuccess { (info, draftFile, modeAndSummary) ->
                if (draftFile == null || modeAndSummary == null) {
                    toast("「${file.name}」不包含可编辑的 FSB5 音频数据（可能是纯事件路由 Bank）")
                    return@onSuccess
                }
                val (defaultOutMode, summary) = modeAndSummary
                _studioState.value = StudioState(
                    sourceFile = draftFile,
                    sourceFileName = file.name,
                    targetBankRelativePath = targetRelPath,
                    bankInfo = info,
                    selectedBlockIndex = 0,
                    replacementsByBlock = emptyMap(),
                    outputMode = defaultOutMode,
                    playingSlotIndex = null,
                    searchQuery = "",
                    draftSummary = summary
                )
            }.onFailure { e ->
                toast("解析失败: ${e.message}")
            }
        }
    }

    fun resumeStudioDraft() {
        previewPlayer.stop()
        viewModelScope.launch {
            _busyTask.value = BusyTask("恢复工坊草稿", "正在读取本地草稿与 Bank 结构...")
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val draft = studioDraftStore.loadDraft() ?: error("未找到可恢复的草稿")
                    FsbVorbisRebuilder.ensureLoaded(app)
                    val info = FmodBankParser.parse(draft.sourceFile).getOrThrow()
                    val summary = studioDraftStore.loadSummary()
                    Triple(draft, info, summary)
                }
            }
            _busyTask.value = null
            res.onSuccess { (draft, info, summary) ->
                val safeBlockIdx = draft.selectedBlockIndex.coerceIn(0, (info.fsb5Blocks.size - 1).coerceAtLeast(0))
                val preloaded = isPreloadedBankName(draft.targetBankRelativePath, draft.sourceFileName)
                val safeMode = if (preloaded) Fsb5Mode.FADPCM else draft.outputMode
                _studioState.value = StudioState(
                    sourceFile = draft.sourceFile,
                    sourceFileName = draft.sourceFileName,
                    targetBankRelativePath = draft.targetBankRelativePath,
                    bankInfo = info,
                    selectedBlockIndex = safeBlockIdx,
                    replacementsByBlock = draft.replacementsByBlock,
                    outputMode = safeMode,
                    volumeBoost = draft.volumeBoost,
                    playingSlotIndex = null,
                    searchQuery = "",
                    draftSummary = summary
                )
                toast("已恢复草稿「${draft.sourceFileName}」（共 ${draft.replacementsByBlock.values.sumOf { it.size }} 条替换记录）")
            }.onFailure { e ->
                toast("恢复草稿失败: ${e.message}")
            }
        }
    }

    fun discardStudioDraft() {
        previewPlayer.stop()
        viewModelScope.launch {
            withContext(Dispatchers.IO) { studioDraftStore.deleteDraft() }
            _studioState.value = StudioState()
            toast("已丢弃工坊草稿")
        }
    }

    fun selectStudioBlock(index: Int) {
        previewPlayer.stop()
        _studioState.value = _studioState.value.copy(
            selectedBlockIndex = index,
            playingSlotIndex = null
        )
        viewModelScope.launch(Dispatchers.IO) {
            studioDraftStore.updateMeta(selectedBlockIndex = index)
        }
    }

    fun setStudioOutputMode(mode: Fsb5Mode) {
        val curr = _studioState.value
        if (curr.isPreloadedBank && mode != Fsb5Mode.FADPCM) {
            toast("预加载 Bank 必须保持 FADPCM 格式以维持固定偏移")
            return
        }
        _studioState.value = curr.copy(outputMode = mode)
        viewModelScope.launch(Dispatchers.IO) {
            studioDraftStore.updateMeta(outputMode = mode)
        }
    }

    fun setStudioVolumeBoost(preset: VolumeBoostPreset) {
        _studioState.value = _studioState.value.copy(volumeBoost = preset)
        viewModelScope.launch(Dispatchers.IO) {
            studioDraftStore.updateMeta(volumeBoost = preset)
        }
    }

    fun setStudioSearchQuery(q: String) {
        _studioState.value = _studioState.value.copy(searchQuery = q)
    }

    fun clearStudioReplacements() {
        previewPlayer.stop()
        val curr = _studioState.value
        val blockIdx = curr.selectedBlockIndex
        val updatedByBlock = curr.replacementsByBlock - blockIdx
        _studioState.value = curr.copy(replacementsByBlock = updatedByBlock, playingSlotIndex = null)
        viewModelScope.launch {
            val summary = withContext(Dispatchers.IO) {
                studioDraftStore.clearBlockReplacements(blockIdx)
                studioDraftStore.loadSummary()
            }
            _studioState.value = _studioState.value.copy(draftSummary = summary)
        }
    }

    fun closeStudioBank() {
        previewPlayer.stop()
        val hadChanges = _studioState.value.totalReplacedAcrossBlocks > 0 || _studioState.value.volumeBoost.isActive
        _studioState.value = StudioState(draftSummary = _studioState.value.draftSummary)
        refreshStudioDraftSummary()
        if (hadChanges) {
            toast("草稿已自动保存，下次可继续编辑")
        }
    }

    fun replaceStudioSlot(slotIndex: Int, audioUri: Uri) {
        val blockIdx = _studioState.value.selectedBlockIndex
        viewModelScope.launch {
            val previewName = withContext(Dispatchers.IO) { queryDisplayName(audioUri).orEmpty() }
            if (previewName.isNotBlank()) {
                val low = previewName.lowercase()
                if (isBankOrFsbName(low) || low.endsWith(".zip") || isUnsupportedArchiveName(low)) {
                    toast("请选择 WAV / MP3 / OGG / FLAC / M4A 等常见音频文件，不支持用压缩包或 .bank 替换单条音轨")
                    return@launch
                }
            }
            if (!tryAcquireExclusiveTask()) return@launch
            val name = previewName.ifBlank { "custom_audio" }
            val saveRes = try {
                _busyTask.value = BusyTask("解码音频", "正在将自定义音频解码并保存草稿...")
                withContext(Dispatchers.IO) {
                    runCatching {
                        val audio = AudioDecoder.decodeUri(app, audioUri).getOrThrow()
                        val record = studioDraftStore.saveSlotReplacement(blockIdx, slotIndex, name, audio)
                        val summary = studioDraftStore.loadSummary()
                        record to summary
                    }
                }
            } finally {
                releaseExclusiveTask()
            }
            saveRes.onSuccess { (record, summary) ->
                val curr = _studioState.value
                val blockMap = curr.replacementsByBlock[blockIdx].orEmpty() + (slotIndex to record)
                _studioState.value = curr.copy(
                    replacementsByBlock = curr.replacementsByBlock + (blockIdx to blockMap),
                    draftSummary = summary
                )
                toast("已替换槽位 #${slotIndex + 1}（${name}，${"%.1f".format(record.durationSec)}s）")
            }.onFailure { e ->
                toast("音频解码失败: ${e.message}")
            }
        }
    }

    fun batchReplaceStudioFromFolder(treeUri: Uri) {
        val currState = _studioState.value
        val block = currState.activeBlock ?: return
        val blockIdx = currState.selectedBlockIndex
        viewModelScope.launch {
            _busyTask.value = BusyTask("批量匹配音频", "正在扫描文件夹...", 0f)
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val rootDoc = DocumentFile.fromTreeUri(app, treeUri) ?: error("无法访问文件夹")
                    val allChildren = rootDoc.listFiles()
                    if (allChildren.size > PathSafetyGuard.MAX_VISITED_ENTRIES) {
                        error("安全熔断：文件夹内项目超过 ${PathSafetyGuard.MAX_VISITED_ENTRIES} 个，疑似误选大目录")
                    }
                    val audioDocs = allChildren.filter { doc ->
                        doc.isFile &&
                            PathSafetyGuard.isStudioAudioFile(doc.name.orEmpty()) &&
                            doc.length() <= PathSafetyGuard.MAX_SINGLE_FILE_BYTES
                    }
                    if (audioDocs.isEmpty()) error("文件夹中没有找到支持的音频文件 (wav/mp3/ogg/m4a/flac)")

                    val byStem = audioDocs.associateBy {
                        it.name.orEmpty().substringBeforeLast('.').lowercase()
                    }

                    val newReplacements = currState.replacements.toMutableMap()
                    var matchedCount = 0

                    block.samples.forEachIndexed { idx, sample ->
                        val lowerName = sample.name.lowercase()
                        val idxKey3 = "%03d".format(sample.index + 1)
                        val idxKey0 = "%03d".format(sample.index)
                        val doc = byStem[lowerName]
                            ?: byStem["track_$idxKey3"]
                            ?: byStem[idxKey3]
                            ?: byStem[idxKey0]
                            ?: byStem[(sample.index + 1).toString()]
                            ?: byStem[sample.index.toString()]

                        if (doc != null) {
                            _busyTask.value = BusyTask(
                                "批量匹配音频",
                                "解码 ${doc.name} -> ${sample.name}",
                                idx.toFloat() / maxOf(1, block.samples.size)
                            )
                            val decoded = AudioDecoder.decodeUri(app, doc.uri).getOrNull()
                            if (decoded != null) {
                                val record = studioDraftStore.saveSlotReplacement(
                                    blockIndex = blockIdx,
                                    slotIndex = sample.index,
                                    sourceFileName = doc.name ?: sample.name,
                                    audio = decoded
                                )
                                newReplacements[sample.index] = record
                                matchedCount++
                            }
                        }
                    }
                    Triple(newReplacements, matchedCount, studioDraftStore.loadSummary())
                }
            }
            _busyTask.value = null
            res.onSuccess { (updatedMap, count, summary) ->
                val curr = _studioState.value
                _studioState.value = curr.copy(
                    replacementsByBlock = curr.replacementsByBlock + (blockIdx to updatedMap),
                    draftSummary = summary
                )
                toast("批量匹配完成：成功替换 $count / ${block.samples.size} 条语音槽位")
            }.onFailure { e ->
                toast("批量匹配失败: ${e.message}")
            }
        }
    }

    fun removeStudioSlotReplacement(slotIndex: Int) {
        val curr = _studioState.value
        val blockIdx = curr.selectedBlockIndex
        val updatedBlockMap = curr.replacements - slotIndex
        val updatedByBlock = if (updatedBlockMap.isEmpty()) {
            curr.replacementsByBlock - blockIdx
        } else {
            curr.replacementsByBlock + (blockIdx to updatedBlockMap)
        }
        _studioState.value = curr.copy(replacementsByBlock = updatedByBlock)
        viewModelScope.launch {
            val summary = withContext(Dispatchers.IO) {
                studioDraftStore.removeSlotReplacement(blockIdx, slotIndex)
                studioDraftStore.loadSummary()
            }
            _studioState.value = _studioState.value.copy(draftSummary = summary)
        }
    }

    fun togglePlayStudioSlot(sample: Fsb5SampleInfo) {
        val state = _studioState.value
        if (state.playingSlotIndex == sample.index) {
            previewPlayer.stop()
            _studioState.value = state.copy(playingSlotIndex = null)
            return
        }

        val replaced = state.replacements[sample.index]
        if (replaced != null) {
            _studioState.value = state.copy(playingSlotIndex = sample.index)
            runCatching {
                previewPlayer.playFile(replaced.draftWavFile) {
                    viewModelScope.launch {
                        if (_studioState.value.playingSlotIndex == sample.index) {
                            _studioState.value = _studioState.value.copy(playingSlotIndex = null)
                        }
                    }
                }
            }.onFailure { e ->
                if (_studioState.value.playingSlotIndex == sample.index) {
                    _studioState.value = _studioState.value.copy(playingSlotIndex = null)
                }
                toast("试听失败: ${e.message ?: e.javaClass.simpleName}")
            }
            return
        }

        val srcFile = state.sourceFile ?: return
        val block = state.activeBlock ?: return

        viewModelScope.launch {
            val decodeRes = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = FmodBankParser.extractSampleRawBytes(srcFile, block, sample).getOrThrow()
                    when {
                        block.mode.canDecodeToPcm -> {
                            val pcm = FsbAudioCodec.decodeToPcm16(
                                rawBytes = raw,
                                mode = block.mode,
                                channels = sample.channels,
                                numFrames = sample.numSamples.toInt()
                            ).getOrThrow()
                            DecodedAudio(pcm, sample.sampleRate, sample.channels) to null
                        }
                        block.mode.canDirectPlayRaw -> {
                            val tmp = File(app.cacheDir, "preview_${sample.index}.mp3")
                            tmp.writeBytes(raw)
                            null to tmp
                        }
                        block.mode.canRebuildToOgg -> {
                            FsbVorbisRebuilder.ensureLoaded(app)
                            val oggBytes = FsbVorbisRebuilder.rebuildOggVorbis(sample, raw).getOrThrow()
                            val nativeAudio = NativeAudioBridge.decodeOggVorbis(oggBytes)
                            if (nativeAudio != null) {
                                nativeAudio to null
                            } else {
                                AppLogger.w("Studio", "Native Vorbis decode returned null, falling back to MediaPlayer (slot #${sample.index})")
                                val tmp = File(app.cacheDir, "preview_${sample.index}.ogg")
                                tmp.writeBytes(oggBytes)
                                null to tmp
                            }
                        }
                        else -> error("原槽位为 ${block.mode.label} 编码，暂不支持直接试听；替换自定义音频后可随时试听")
                    }
                }
            }
            decodeRes.onSuccess { (audio, file) ->
                val playRes = runCatching {
                    _studioState.value = _studioState.value.copy(playingSlotIndex = sample.index)
                    if (audio != null) {
                        previewPlayer.playPcm(audio) {
                            viewModelScope.launch {
                                if (_studioState.value.playingSlotIndex == sample.index) {
                                    _studioState.value = _studioState.value.copy(playingSlotIndex = null)
                                }
                            }
                        }
                    } else if (file != null) {
                        previewPlayer.playFile(file) {
                            viewModelScope.launch {
                                if (_studioState.value.playingSlotIndex == sample.index) {
                                    _studioState.value = _studioState.value.copy(playingSlotIndex = null)
                                }
                            }
                        }
                    }
                }
                playRes.onFailure { e ->
                    if (_studioState.value.playingSlotIndex == sample.index) {
                        _studioState.value = _studioState.value.copy(playingSlotIndex = null)
                    }
                    toast("试听失败: ${e.message ?: e.javaClass.simpleName}")
                }
            }.onFailure { e ->
                toast(e.message ?: "无法试听")
            }
        }
    }

    fun exportStudioSlotWav(sample: Fsb5SampleInfo) {
        val state = _studioState.value
        val srcFile = state.sourceFile ?: return
        val block = state.activeBlock ?: return

        viewModelScope.launch {
            _busyTask.value = BusyTask("导出 WAV", "正在解码 ${sample.name}...")
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val replaced = state.replacements[sample.index]
                    val safeName = sample.name.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                    val outFile = File(File(app.filesDir, "exports"), "${safeName}.wav")
                    outFile.parentFile?.mkdirs()
                    if (replaced != null) {
                        replaced.draftWavFile.copyTo(outFile, overwrite = true)
                    } else {
                        val audio = if (block.mode.canDecodeToPcm) {
                            val raw = FmodBankParser.extractSampleRawBytes(srcFile, block, sample).getOrThrow()
                            val pcm = FsbAudioCodec.decodeToPcm16(
                                raw, block.mode, sample.channels, sample.numSamples.toInt()
                            ).getOrThrow()
                            DecodedAudio(pcm, sample.sampleRate, sample.channels)
                        } else if (block.mode.canRebuildToOgg) {
                            FsbVorbisRebuilder.ensureLoaded(app)
                            val raw = FmodBankParser.extractSampleRawBytes(srcFile, block, sample).getOrThrow()
                            val oggBytes = FsbVorbisRebuilder.rebuildOggVorbis(sample, raw).getOrThrow()
                            NativeAudioBridge.decodeOggVorbis(oggBytes) ?: run {
                                val tmpOgg = File(app.cacheDir, "export_vorbis_${System.nanoTime()}.ogg")
                                try {
                                    tmpOgg.writeBytes(oggBytes)
                                    AudioDecoder.decodeFile(tmpOgg).getOrThrow()
                                } finally {
                                    tmpOgg.delete()
                                }
                            }
                        } else {
                            error("该槽位为 ${block.mode.label} 格式，无法直接导出 WAV")
                        }
                        FsbAudioCodec.writeWavFile(audio.pcm, audio.sampleRate, audio.channels, outFile)
                    }
                    outFile
                }
            }
            _busyTask.value = null
            res.onSuccess { wavFile ->
                _shareFileEvent.tryEmit(wavFile to "audio/wav")
            }.onFailure { e ->
                toast("导出失败: ${e.message}")
            }
        }
    }

    fun repackStudioAndSaveToPacks(packName: String, targetRelPath: String) {
        val state = _studioState.value
        val srcFile = state.sourceFile ?: return
        val bankInfo = state.bankInfo ?: return
        if (state.totalReplacedAcrossBlocks == 0 && !state.volumeBoost.isActive) {
            toast("请至少替换 1 条语音或选择音量增强后再打包")
            return
        }
        if (!tryAcquireExclusiveTask()) return

        previewPlayer.stop()
        _studioState.value = state.copy(playingSlotIndex = null)

        val cancelFlag = AtomicBoolean(false)
        activeCancelFlag = cancelFlag
        val cleanTargetPreview = targetRelPath.trim().ifEmpty { state.sourceFileName.ifBlank { srcFile.name } }
        val useFixedOffset = state.isPreloadedBank || isPreloadedBankName(cleanTargetPreview, state.sourceFileName)
        val effectiveOutputMode = if (useFixedOffset) Fsb5Mode.FADPCM else state.outputMode
        val draftByBlockSnapshot = state.replacementsByBlock
            .filterValues { it.isNotEmpty() }
            .mapValues { (_, slotMap) -> slotMap.toMap() }
        val targetBlockIndices = if (state.volumeBoost.isActive) {
            bankInfo.fsb5Blocks.indices.filter { blkIdx ->
                val blk = bankInfo.fsb5Blocks[blkIdx]
                val hasEdits = !draftByBlockSnapshot[blkIdx].isNullOrEmpty()
                hasEdits || (blk.samples.isNotEmpty() && (!useFixedOffset || blk.mode == Fsb5Mode.FADPCM))
            }
        } else {
            draftByBlockSnapshot.keys.sorted()
        }
        val editedBlockCount = draftByBlockSnapshot.size
        activeCancellableJob = viewModelScope.launch {
            try {
                _busyTask.value = BusyTask("重打包 FMOD Bank", "正在准备音频编码...", 0f, cancellable = true)
                val repackRes = withContext(Dispatchers.IO) {
                    val outTmp = File(app.cacheDir, "repacked_${System.nanoTime()}.bank")
                    val needsVorbisDecoder = !useFixedOffset && targetBlockIndices.any { blkIdx ->
                        bankInfo.fsb5Blocks.getOrNull(blkIdx)?.mode == Fsb5Mode.VORBIS
                    }
                    val vorbisDecoderFactory: (() -> SampleDecoderSession)? =
                        if (needsVorbisDecoder) {
                            FsbVorbisRebuilder.ensureLoaded(app)
                            val factory: () -> SampleDecoderSession = { FsbVorbisBatchDecoder() }
                            factory
                        } else null

                    FmodBankRepacker.repackMultipleBlocks(
                        sourceBankFile = srcFile,
                        bankInfo = bankInfo,
                        targetBlockIndices = targetBlockIndices,
                        replacementLoaderByBlock = { blkIdx, slotIdx ->
                            val replacement = draftByBlockSnapshot[blkIdx]?.get(slotIdx)
                            if (replacement == null) {
                                null
                            } else {
                                val wavFile = replacement.draftWavFile
                                if (!wavFile.exists() || wavFile.length() <= 0L) {
                                    error("草稿音频文件缺失：块 #${blkIdx + 1} 槽位 #${slotIdx + 1}（${replacement.sourceFileName}）")
                                }
                                AudioDecoder.decodeFile(wavFile).getOrThrow()
                            }
                        },
                        hasReplacementsInBlock = { blkIdx -> !draftByBlockSnapshot[blkIdx].isNullOrEmpty() },
                        outputMode = effectiveOutputMode,
                        outputFile = outTmp,
                        volumeBoost = state.volumeBoost,
                        externalSampleDecoderFactory = vorbisDecoderFactory,
                        preserveFixedOffsets = useFixedOffset,
                        isCancelled = { cancelFlag.get() },
                        onProgress = { p, msg ->
                            if (!cancelFlag.get()) {
                                _busyTask.value = BusyTask("重打包 FMOD Bank", msg, p * 0.85f, cancellable = true)
                            }
                        }
                    ).also { r ->
                        if (r.isFailure) outTmp.delete()
                    }
                }

                if (cancelFlag.get()) {
                    repackRes.getOrNull()?.outputFile?.delete()
                    return@launch
                }

                repackRes.onSuccess { result ->
                    val cleanTarget = cleanTargetPreview
                    val boostNote = if (state.volumeBoost.isActive) " · 音量增强: ${state.volumeBoost.shortLabel}" else ""
                    val inPlaceNote = if (useFixedOffset) " · 原位等长替换（保持偏移不变）" else ""
                    val multiBlockNote = if (editedBlockCount > 1) "，覆盖 $editedBlockCount 个块" else ""
                    val displaySrcName = state.sourceFileName.ifBlank { srcFile.name }
                    val saveRes = repository.createPackFromStagedFiles(
                        name = packName.trim().ifEmpty { "自制_${cleanTarget.substringBeforeLast('.')}" },
                        author = "自制工坊",
                        description = "基于 $displaySrcName 制作（${result.outputMode.label}，替换 ${result.replacedCount} 条$multiBlockNote，保留 ${result.preservedCount} 条）$boostNote$inPlaceNote",
                        sourceType = PackSourceType.CUSTOM_STUDIO,
                        stagedMap = mapOf(cleanTarget to result.outputFile),
                        onProgress = { p, msg ->
                            if (!cancelFlag.get()) {
                                _busyTask.value = BusyTask("保存到语音包库", msg, 0.85f + p * 0.15f, cancellable = false)
                            }
                        }
                    )
                    result.outputFile.delete()
                    saveRes.onSuccess { pack ->
                        selectPackAutoSlot(pack)
                        refreshStudioDraftSummary()
                        _selectedTab.value = AppTab.HOME
                        val extra = if (result.silenceFallbackCount > 0) {
                            "（提示: ${result.silenceFallbackCount} 条未替换的 Vorbis 槽位已自动填充静音）"
                        } else ""
                        toast("自制包「${pack.name}」已保存（工坊草稿已保留，可随时继续修改）$extra")
                    }.onFailure { e ->
                        toast("保存失败: ${e.message}")
                    }
                }.onFailure { e ->
                    if (e !is CancellationException) {
                        toast("重打包失败: ${e.message}")
                    }
                }
            } finally {
                if (activeCancelFlag === cancelFlag) {
                    activeCancelFlag = null
                    activeCancellableJob = null
                    releaseExclusiveTask()
                }
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    override fun onCleared() {
        super.onCleared()
        previewPlayer.stop()
        pcAdapter.disposeSession(_pcSession.value)
    }
}
