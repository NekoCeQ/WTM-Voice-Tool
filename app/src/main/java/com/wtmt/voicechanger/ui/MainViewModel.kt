package com.wtmt.voicechanger.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wtmt.voicechanger.BuildConfig
import com.wtmt.voicechanger.WtmVoiceApp
import com.wtmt.voicechanger.adb.AdbErrorCategory
import com.wtmt.voicechanger.adb.AdbErrorMapper
import com.wtmt.voicechanger.adb.AdbMappedError
import com.wtmt.voicechanger.adb.AdbNetworkGuard
import com.wtmt.voicechanger.adb.AdbPairingService
import com.wtmt.voicechanger.adb.AdbPairingUiState
import com.wtmt.voicechanger.adb.AdbRecoveryAction
import com.wtmt.voicechanger.adapter.LanguageTarget
import com.wtmt.voicechanger.adapter.MatchConfidence
import com.wtmt.voicechanger.adapter.PcAdaptSession
import com.wtmt.voicechanger.adapter.PcVoicePackAdapter
import com.wtmt.voicechanger.data.AppConfig
import com.wtmt.voicechanger.data.ArchiveFormat
import com.wtmt.voicechanger.data.ArchiveFormatDetector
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
import com.wtmt.voicechanger.network.WtLiveFeedDiskCache
import com.wtmt.voicechanger.network.WtLiveFeedPage
import com.wtmt.voicechanger.network.WtLiveImageLoader
import com.wtmt.voicechanger.network.WtLiveSoundItem
import com.wtmt.voicechanger.network.WtLiveSort
import com.wtmt.voicechanger.fmod.SampleDecoderSession
import com.wtmt.voicechanger.fmod.VolumeBoostPreset
import com.wtmt.voicechanger.service.HotSwapService
import com.wtmt.voicechanger.service.HotSwapStatus
import com.wtmt.voicechanger.storage.AccessMode
import com.wtmt.voicechanger.storage.GameFileEntry
import com.wtmt.voicechanger.storage.PathSafetyGuard
import com.wtmt.voicechanger.storage.ShizukuSnapshot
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
import com.wtmt.voicechanger.util.ExternalImportHelper
import com.wtmt.voicechanger.util.OemPermissionGuide
import com.wtmt.voicechanger.util.PendingExternalImportStore
import com.wtmt.voicechanger.util.PermissionDiagnosticsFormatter
import com.wtmt.voicechanger.util.PermissionDiagnosticsSnapshot
import com.wtmt.voicechanger.util.PersistedExternalImport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.channels.BufferOverflow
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

data class ManualAdbSheetUiState(
    val visible: Boolean = false,
    val modeIndex: Int = 0, // 0 = 手动配对, 1 = 指定端口激活
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val errorCategory: AdbErrorCategory? = null,
    val primaryAction: AdbRecoveryAction? = null,
    val secondaryAction: AdbRecoveryAction? = null
)

data class PermissionFailureTrackerState(
    val consecutiveFailures: Int = 0,
    val lastFailedStep: String = "",
    val lastRawException: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as WtmVoiceApp
    private val configStore = app.configStore
    private val storageManager = app.storageManager
    private val repository = app.voicePackRepository
    private val pcAdapter = app.pcVoicePackAdapter
    private val previewPlayer = AudioPreviewPlayer()
    private val studioDraftStore = StudioDraftStore(app)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val draftWriteDispatcher = Dispatchers.IO.limitedParallelism(1)

    val config: StateFlow<AppConfig> = configStore.config
    val storageOverview: StateFlow<StorageOverview> = storageManager.overview
    val shizukuSnapshot: StateFlow<ShizukuSnapshot> = storageManager.shizukuSnapshot
    val packs: StateFlow<List<VoicePack>> = repository.packs
    val backupManifest: StateFlow<BackupManifest> = repository.backupManifest
    val hotSwapStatus: StateFlow<HotSwapStatus> = HotSwapService.status
    val adbPairingState: StateFlow<AdbPairingUiState> = AdbPairingService.state

    private val _shizukuPermissionDenied = MutableStateFlow(false)
    val shizukuPermissionDenied: StateFlow<Boolean> = _shizukuPermissionDenied.asStateFlow()

    private val _adbLastError = MutableStateFlow<AdbMappedError?>(null)
    val adbLastError: StateFlow<AdbMappedError?> = _adbLastError.asStateFlow()

    private val _manualAdbSheetState = MutableStateFlow(ManualAdbSheetUiState())
    val manualAdbSheetState: StateFlow<ManualAdbSheetUiState> = _manualAdbSheetState.asStateFlow()

    private val _permissionFailureState = MutableStateFlow(PermissionFailureTrackerState())
    val permissionFailureState: StateFlow<PermissionFailureTrackerState> = _permissionFailureState.asStateFlow()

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
    private val wtLiveDownloadGeneration = AtomicLong(0L)
    private val wtLiveMemoryCache = object : LinkedHashMap<Pair<WtLiveSort, String>, WtLiveFeedPage>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<WtLiveSort, String>, WtLiveFeedPage>?): Boolean {
            return size > 12
        }
    }

    private val scanGameDirLock = Any()
    private var scanGameDirJob: Job? = null
    private var scanGameDirGeneration = 0L

    private val refreshStorageLock = Any()
    private var refreshStorageJob: Job? = null
    private var refreshStorageGeneration = 0L

    private var previewDecodeJob: Job? = null
    private val previewGeneration = AtomicLong(0L)

    private val _studioState = MutableStateFlow(StudioState())
    val studioState: StateFlow<StudioState> = _studioState.asStateFlow()

    private val _busyTask = MutableStateFlow<BusyTask?>(null)
    val busyTask: StateFlow<BusyTask?> = _busyTask.asStateFlow()

    private val exclusiveTaskRunner = ExclusiveTaskRunner(
        scope = viewModelScope,
        busyTask = _busyTask,
        onRejected = { toast("已有任务正在进行，请等待完成或先取消") },
        onCancelStarted = { toast("正在终止当前任务") }
    )

    private fun tryAcquireExclusiveTask(notifyOnReject: Boolean = true): ExclusiveTaskToken? =
        exclusiveTaskRunner.tryAcquire(notifyOnReject)

    private fun releaseExclusiveTask(token: ExclusiveTaskToken) = exclusiveTaskRunner.release(token)

    private fun setBusyTask(token: ExclusiveTaskToken, task: BusyTask) = exclusiveTaskRunner.setBusy(token, task)

    private fun clearBusyTask(token: ExclusiveTaskToken) = exclusiveTaskRunner.clearBusy(token)

    private fun runExclusiveTask(
        cancellable: Boolean = false,
        block: suspend (ExclusiveTaskToken) -> Unit
    ): Boolean = exclusiveTaskRunner.run(cancellable, block)

    fun cancelCurrentTask() = exclusiveTaskRunner.cancelCurrent()

    private val _updateState = MutableStateFlow(UpdateUiState())
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    private val _logStats = MutableStateFlow(DiagnosticLogStats())
    val logStats: StateFlow<DiagnosticLogStats> = _logStats.asStateFlow()

    private val _logPreviewText = MutableStateFlow<String?>(null)
    val logPreviewText: StateFlow<String?> = _logPreviewText.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<UiToastEvent>(
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val snackbarEvents: SharedFlow<UiToastEvent> = _snackbarEvents.asSharedFlow()

    private val _shareFileEvent = MutableSharedFlow<Pair<File, String>>(extraBufferCapacity = 4)
    val shareFileEvent: SharedFlow<Pair<File, String>> = _shareFileEvent.asSharedFlow()

    data class ExternalImportPrompt(
        val uri: Uri,
        val displayName: String,
        val fileSizeBytes: Long? = null,
        val stagedFile: File? = null
    )

    private data class PendingExternalImport(
        val originalUri: Uri,
        val stagedFile: File? = null,
        val displayName: String? = null,
        val fileSizeBytes: Long? = null
    )

    private val _pendingExternalImportPrompt = MutableStateFlow<ExternalImportPrompt?>(null)
    val pendingExternalImportPrompt: StateFlow<ExternalImportPrompt?> = _pendingExternalImportPrompt.asStateFlow()

    private val externalImportGeneration = AtomicLong(0L)

    @Volatile
    private var pendingExternalImport: PendingExternalImport? = null
    private var pendingExternalStageJob: Job? = null

    init {
        WtLiveImageLoader.initDiskCache(app.cacheDir)
        restoreAndCleanupPendingExternalImports()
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
        viewModelScope.launch {
            var lastTimedOut = false
            var lastStartError: String? = null
            adbPairingState.collect { st ->
                if (st.isTimedOut && !lastTimedOut) {
                    recordPermissionFailure("mDNS 配对端口发现超时", st.lastRawException ?: st.statusMessage)
                }
                if (!st.startError.isNullOrBlank() && st.startError != lastStartError) {
                    recordPermissionFailure("mDNS 配对端口发现启动失败", st.lastRawException ?: st.startError)
                }
                lastTimedOut = st.isTimedOut
                lastStartError = st.startError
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
        return low.endsWith(".7z")
    }

    private suspend fun inspectUriFileHeader(uri: Uri): Pair<ArchiveFormat, Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                    val (buf, n) = ArchiveFormatDetector.readHeader(stream, 12)
                    ArchiveFormatDetector.detect(buf, n) to ArchiveFormatDetector.isFmodAudioHeader(buf, n)
                }
            }.getOrNull() ?: (ArchiveFormat.UNKNOWN to false)
        }

    private fun restoreAndCleanupPendingExternalImports() {
        viewModelScope.launch(Dispatchers.IO) {
            // Clean up legacy cacheDir pending_external_import directory
            runCatching {
                val legacyDir = File(app.cacheDir, PendingExternalImportStore.DIR_NAME)
                if (legacyDir.exists()) {
                    legacyDir.listFiles()?.forEach { file ->
                        if (file.isFile) runCatching { file.delete() }
                    }
                    runCatching { legacyDir.delete() }
                }
            }
            if (externalImportGeneration.get() != 0L) return@launch
            val restored = PendingExternalImportStore.loadValid(app.filesDir) ?: return@launch
            if (externalImportGeneration.get() != 0L) return@launch
            val (entry, stagedFile) = restored
            val resolvedName = entry.displayName?.takeIf { it.isNotBlank() } ?: stagedFile.name
            val resolvedSize = entry.fileSizeBytes.takeIf { it > 0L } ?: stagedFile.length().takeIf { it > 0L }
            val stagedUri = Uri.fromFile(stagedFile)
            if (!configStore.current.disclaimerAccepted) {
                if (pendingExternalImport == null) {
                    pendingExternalImport = PendingExternalImport(
                        originalUri = stagedUri,
                        stagedFile = stagedFile,
                        displayName = resolvedName,
                        fileSizeBytes = resolvedSize
                    )
                }
            } else {
                if (_pendingExternalImportPrompt.value == null) {
                    _pendingExternalImportPrompt.value = ExternalImportPrompt(
                        uri = stagedUri,
                        displayName = resolvedName,
                        fileSizeBytes = resolvedSize,
                        stagedFile = stagedFile
                    )
                }
            }
        }
    }

    fun hasPendingExternalImport(): Boolean = pendingExternalImport != null

    fun handleExternalImportUri(uri: Uri) {
        if (!ExternalImportHelper.validateExternalImportUri(app, uri)) {
            toast("已拒绝不安全的外部文件来源")
            return
        }
        externalImportGeneration.incrementAndGet()
        if (config.value.disclaimerAccepted) {
            viewModelScope.launch {
                val (displayName, fileSizeBytes) = withContext(Dispatchers.IO) {
                    val name = queryDisplayName(uri)?.takeIf { it.isNotBlank() }
                        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                        ?: "未命名压缩包"
                    name to queryFileSize(uri)
                }
                _pendingExternalImportPrompt.value = ExternalImportPrompt(
                    uri = uri,
                    displayName = displayName,
                    fileSizeBytes = fileSizeBytes,
                    stagedFile = null
                )
            }
            return
        }
        pendingExternalStageJob?.cancel()
        val previousStagedFile = pendingExternalImport?.stagedFile
        val tokenItem = PendingExternalImport(originalUri = uri)
        pendingExternalImport = tokenItem
        pendingExternalStageJob = viewModelScope.launch(Dispatchers.IO) {
            previousStagedFile?.let { runCatching { it.delete() } }
            PendingExternalImportStore.clear(app.filesDir)
            val displayName = queryDisplayName(uri)
            val knownSize = queryFileSize(uri)
            if (knownSize != null && knownSize > PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES) {
                if (pendingExternalImport === tokenItem) {
                    pendingExternalImport = null
                }
                toast("文件体积超过安全上限")
                return@launch
            }
            val stageDir = PendingExternalImportStore.getDir(app.filesDir).apply { mkdirs() }
            val stagedFileName = "ext_${System.nanoTime()}.bin"
            val stagedFile = File(stageDir, stagedFileName)
            var copiedBytes = 0L
            var sizeExceeded = false
            val copySuccess = try {
                val stream = app.contentResolver.openInputStream(uri)
                if (stream == null) {
                    false
                } else {
                    stream.use { input ->
                        FileOutputStream(stagedFile).use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                copiedBytes += read
                                if (copiedBytes > PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES) {
                                    sizeExceeded = true
                                    error("文件体积超过安全上限")
                                }
                                output.write(buffer, 0, read)
                            }
                        }
                    }
                    true
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                runCatching { stagedFile.delete() }
                throw e
            } catch (e: Throwable) {
                if (e.message?.contains("安全上限") == true) {
                    sizeExceeded = true
                }
                false
            }
            if (copySuccess && stagedFile.exists() && stagedFile.length() > 0L) {
                val finalSize = copiedBytes.takeIf { it > 0L } ?: stagedFile.length()
                val persisted = PersistedExternalImport(
                    stagedFileName = stagedFileName,
                    displayName = displayName,
                    fileSizeBytes = finalSize,
                    createdAtMs = System.currentTimeMillis()
                )
                if (pendingExternalImport === tokenItem) {
                    PendingExternalImportStore.saveManifest(app.filesDir, persisted)
                    pendingExternalImport = tokenItem.copy(
                        stagedFile = stagedFile,
                        displayName = displayName,
                        fileSizeBytes = finalSize
                    )
                } else {
                    runCatching { stagedFile.delete() }
                }
            } else {
                runCatching { stagedFile.delete() }
                if (pendingExternalImport === tokenItem) {
                    pendingExternalImport = null
                    toast(if (sizeExceeded) "文件体积超过安全上限" else "读取外部文件失败")
                }
            }
        }
    }

    fun consumePendingExternalImportIfReady() {
        if (!config.value.disclaimerAccepted) return
        viewModelScope.launch {
            if (pendingExternalStageJob?.isActive == true) {
                runCatching { pendingExternalStageJob?.join() }
            }
            val pending = pendingExternalImport ?: run {
                val restored = withContext(Dispatchers.IO) {
                    PendingExternalImportStore.loadValid(app.filesDir)
                } ?: return@launch
                val (entry, stagedFile) = restored
                PendingExternalImport(
                    originalUri = Uri.fromFile(stagedFile),
                    stagedFile = stagedFile,
                    displayName = entry.displayName,
                    fileSizeBytes = entry.fileSizeBytes.takeIf { it > 0L } ?: stagedFile.length().takeIf { it > 0L }
                )
            }
            pendingExternalImport = null
            val staged = pending.stagedFile
            val targetUri = if (staged != null && staged.exists() && staged.length() > 0L) {
                Uri.fromFile(staged)
            } else {
                pending.originalUri
            }
            val resolvedName = pending.displayName?.takeIf { it.isNotBlank() }
                ?: staged?.name
                ?: targetUri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                ?: "未命名压缩包"
            val resolvedSize = pending.fileSizeBytes?.takeIf { it > 0L }
                ?: staged?.length()?.takeIf { it > 0L }
            _pendingExternalImportPrompt.value = ExternalImportPrompt(
                uri = targetUri,
                displayName = resolvedName,
                fileSizeBytes = resolvedSize,
                stagedFile = staged
            )
        }
    }

    fun confirmPendingExternalImport() {
        val prompt = _pendingExternalImportPrompt.value ?: return
        _pendingExternalImportPrompt.value = null
        viewModelScope.launch(Dispatchers.IO) {
            PendingExternalImportStore.clearManifestOnly(app.filesDir)
        }
        _selectedTab.value = AppTab.HOME
        smartImportZip(prompt.uri, overrideDisplayName = prompt.displayName)
    }

    fun dismissPendingExternalImport() {
        val prompt = _pendingExternalImportPrompt.value ?: return
        _pendingExternalImportPrompt.value = null
        viewModelScope.launch(Dispatchers.IO) {
            prompt.stagedFile?.let { runCatching { it.delete() } }
            PendingExternalImportStore.clear(app.filesDir)
        }
    }

    fun smartImportZip(uri: Uri, overrideDisplayName: String? = null) {
        viewModelScope.launch {
            val (displayName, headerResult) = withContext(Dispatchers.IO) {
                val resolvedName = overrideDisplayName?.takeIf { it.isNotBlank() }
                    ?: queryDisplayName(uri).orEmpty()
                resolvedName to inspectUriFileHeader(uri)
            }
            val (format, isFmodAudio) = headerResult
            if (format == ArchiveFormat.UNKNOWN) {
                if (isFmodAudio && isBankOrFsbName(displayName)) {
                    toast("检测到所选为 .bank/.fsb 音频文件，已自动转入「导入 .bank 文件」流程")
                    importBankFiles(listOf(uri), displayName.substringBeforeLast('.').ifBlank { "导入 Bank 语音包" })
                } else {
                    toast(ArchiveFormatDetector.NOT_ARCHIVE_ERROR_MESSAGE)
                }
                return@launch
            }
            runExclusiveTask { token ->
                setBusyTask(token, BusyTask("检测压缩包结构", "正在识别语音包格式..."))
                val hint = repository.detectPcPackSignature(uri, currentPreloadedReferenceSizes())
                if (hint.isLikelyPcPack) {
                    _pendingSmartZip.value = SmartZipPrompt(
                        uri = uri,
                        overrideDisplayName = overrideDisplayName ?: displayName.takeIf { it.isNotBlank() },
                        hint = hint
                    )
                } else {
                    // Detection and import share the same exclusive token to avoid re-entering the lock.
                    performImportZipPack(uri, token, overrideDisplayName = overrideDisplayName)
                }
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
        val folderUri = prompt.folderUri
        val bankUris = prompt.bankUris
        when {
            prompt.uri != null -> importZipPack(prompt.uri, overrideDisplayName = prompt.overrideDisplayName)
            folderUri != null -> runExclusiveTask { token ->
                performImportFolderPack(folderUri, token)
            }
            bankUris.isNotEmpty() -> runExclusiveTask { token ->
                performImportBankFiles(bankUris, prompt.packName, token)
            }
        }
    }

    fun notifyToast(msg: String) {
        toast(msg)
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

    private fun recordPermissionFailure(step: String, rawException: String?) {
        _permissionFailureState.update {
            it.copy(
                consecutiveFailures = it.consecutiveFailures + 1,
                lastFailedStep = step,
                lastRawException = rawException ?: it.lastRawException
            )
        }
    }

    private fun resetPermissionFailures() {
        _permissionFailureState.value = PermissionFailureTrackerState()
    }

    fun buildPermissionDiagnosticsText(): String {
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED &&
                NotificationManagerCompat.from(app).areNotificationsEnabled()
        } else {
            NotificationManagerCompat.from(app).areNotificationsEnabled()
        }
        val shizuku = storageManager.refreshShizukuSnapshot()
        val pairing = adbPairingState.value
        val failure = permissionFailureState.value
        val rawException = failure.lastRawException
            ?: _adbLastError.value?.rawDetail
            ?: pairing.lastRawException
        val snapshot = PermissionDiagnosticsSnapshot(
            deviceModel = Build.MODEL.orEmpty(),
            manufacturer = Build.MANUFACTURER.orEmpty(),
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            sdkInt = Build.VERSION.SDK_INT,
            currentEngine = storageOverview.value.selectedMode.shortLabel,
            failedStep = failure.lastFailedStep,
            notificationPermissionGranted = notifGranted,
            wifiConnected = AdbNetworkGuard.isWifiConnected(app),
            mdnsPortDiscovered = pairing.hasDiscoveredPortEver || pairing.discoveredPort > 0,
            shizukuInstalled = shizuku.isInstalled,
            shizukuRunning = shizuku.isBinderAlive,
            shizukuAuthorized = shizuku.isPermissionGranted,
            shizukuBinderAlive = shizuku.isBinderAlive,
            lastRawException = rawException
        )
        val secrets = listOfNotNull(configStore.current.adbDaemonToken.takeIf { it.isNotBlank() })
        return PermissionDiagnosticsFormatter.format(snapshot, sensitiveValues = secrets)
    }

    fun verifyStorageOnResume() {
        val generation = synchronized(refreshStorageLock) {
            refreshStorageGeneration += 1
            refreshStorageJob?.cancel()
            refreshStorageGeneration
        }
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                val overview = storageManager.verifySelectedProviderOnResume()
                val isLatest = synchronized(refreshStorageLock) { refreshStorageGeneration == generation }
                if (!isLatest) return@launch
                if (shizukuSnapshot.value.isPermissionGranted) {
                    _shizukuPermissionDenied.value = false
                }
                if (overview.statuses[AccessMode.WIRELESS_ADB]?.isReady == true) {
                    _adbLastError.value = null
                }
                if (overview.isReady) {
                    resetPermissionFailures()
                    if (_gameFiles.value.isEmpty()) {
                        scanGameSoundDir(silent = true)
                    }
                } else {
                    _gameFiles.value = emptyList()
                    AppLogger.w(
                        "Storage",
                        "selected provider unavailable on resume: mode=${overview.selectedMode}, state=${overview.selectedStatus?.state}"
                    )
                }
            } finally {
                synchronized(refreshStorageLock) {
                    if (refreshStorageGeneration == generation) {
                        refreshStorageJob = null
                    }
                }
            }
        }
        val shouldStart = synchronized(refreshStorageLock) {
            if (refreshStorageGeneration == generation) {
                refreshStorageJob = job
                true
            } else {
                false
            }
        }
        if (shouldStart) job.start() else job.cancel()
    }

    fun refreshStorageAndGameDir() {
        val generation = synchronized(refreshStorageLock) {
            refreshStorageGeneration += 1
            refreshStorageJob?.cancel()
            refreshStorageGeneration
        }
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                val overview = storageManager.refreshStatuses()
                val isLatest = synchronized(refreshStorageLock) { refreshStorageGeneration == generation }
                if (!isLatest) return@launch
                val selectedStatus = overview.statuses[overview.selectedMode]
                AppLogger.i(
                    "Storage",
                    "refreshStatuses: selected=${overview.selectedMode.name}, ready=${overview.isReady}, " +
                        "state=${selectedStatus?.state}, msg=${selectedStatus?.message}"
                )
                if (shizukuSnapshot.value.isPermissionGranted) {
                    _shizukuPermissionDenied.value = false
                }
                if (overview.statuses[AccessMode.WIRELESS_ADB]?.isReady == true) {
                    _adbLastError.value = null
                }
                if (overview.isReady) {
                    resetPermissionFailures()
                    scanGameSoundDir(silent = true)
                } else {
                    _gameFiles.value = emptyList()
                }
            } finally {
                synchronized(refreshStorageLock) {
                    if (refreshStorageGeneration == generation) {
                        refreshStorageJob = null
                    }
                }
            }
        }
        val shouldStart = synchronized(refreshStorageLock) {
            if (refreshStorageGeneration == generation) {
                refreshStorageJob = job
                true
            } else {
                false
            }
        }
        if (shouldStart) job.start() else job.cancel()
    }

    fun requestRootAccess() {
        runExclusiveTask { token ->
            setBusyTask(token, BusyTask("检测 Root 权限", "正在请求 su 授权，请在弹窗中允许..."))
            val overview = storageManager.requestRootAndRefresh()
            clearBusyTask(token)
            if (overview.statuses[AccessMode.ROOT]?.isReady == true) {
                resetPermissionFailures()
                toast("Root 权限已获取")
                scanGameSoundDir(silent = true)
            } else {
                val msg = overview.statuses[AccessMode.ROOT]?.message ?: "Root 授权失败"
                recordPermissionFailure("Root 授权", msg)
                toast(msg)
            }
        }
    }

    fun requestShizukuPermission() {
        val launched = storageManager.requestShizukuPermission()
        if (!launched) {
            recordPermissionFailure("Shizuku 申请授权（服务未启动）", "Shizuku binder unavailable")
            refreshStorageAndGameDir()
            toast("Shizuku 服务尚未启动，请先打开 Shizuku 启动服务")
        }
    }

    fun onShizukuPermissionGranted() {
        _shizukuPermissionDenied.value = false
        resetPermissionFailures()
        storageManager.refreshShizukuSnapshot()
        refreshStorageAndGameDir()
        toast("Shizuku 授权成功")
    }

    fun onShizukuPermissionDenied() {
        _shizukuPermissionDenied.value = true
        recordPermissionFailure("Shizuku 授权被拒", "PERMISSION_DENIED")
        storageManager.refreshShizukuSnapshot()
        refreshStorageAndGameDir()
        toast("已拒绝 Shizuku 授权，可点击「授权」重新申请")
    }

    fun onShizukuBinderDead() {
        storageManager.onShizukuBinderDead()
        refreshStorageAndGameDir()
    }

    fun startWirelessAdbNotificationPairing(): Boolean {
        if (!AdbNetworkGuard.isWifiConnected(app)) {
            val mapped = AdbErrorMapper.map(IllegalStateException("请先连接 Wi-Fi"), isPairingStage = true)
            _adbLastError.value = mapped
            recordPermissionFailure("无线 ADB 通知栏配对", "Wi-Fi not connected")
            toast("请先连接 Wi-Fi")
            return false
        }
        AdbPairingService.startPairingSearch(app)
        toast("已开启通知栏配对监听，请在系统「无线调试」中点「使用配对码配对设备」")
        return true
    }

    fun onNotificationPermissionDeniedForPairing() {
        recordPermissionFailure("通知权限被拒导致配对中止", "POST_NOTIFICATIONS denied")
        toast("未授予通知权限，无法在通知栏输入配对码，已为你打开手动配对")
        openManualAdbSheet(
            modeIndex = 0,
            hintMessage = "未授予通知权限，请直接在此填写系统无线调试的配对端口与 6 位配对码"
        )
    }

    fun openManualAdbSheet(modeIndex: Int? = null, hintMessage: String? = null) {
        val targetMode = modeIndex ?: if (config.value.adbPairedOnce) 1 else 0
        _manualAdbSheetState.value = ManualAdbSheetUiState(
            visible = true,
            modeIndex = targetMode.coerceIn(0, 1),
            isSubmitting = false,
            errorMessage = hintMessage,
            errorCategory = null,
            primaryAction = null,
            secondaryAction = null
        )
    }

    fun setManualAdbSheetMode(modeIndex: Int) {
        _manualAdbSheetState.update {
            it.copy(
                modeIndex = modeIndex.coerceIn(0, 1),
                errorMessage = null,
                errorCategory = null,
                primaryAction = null,
                secondaryAction = null
            )
        }
    }

    fun dismissManualAdbSheet() {
        _manualAdbSheetState.value = ManualAdbSheetUiState()
    }

    fun stopWirelessAdbNotificationPairing() {
        AdbPairingService.stopPairingSearch(app)
        toast("已停止配对监听")
    }

    fun pairAndActivateWirelessAdbManual(host: String, pairingPort: Int, pairingCode: String) {
        runExclusiveTask { token ->
            try {
                _manualAdbSheetState.update {
                    it.copy(
                        isSubmitting = true,
                        errorMessage = null,
                        errorCategory = null,
                        primaryAction = null,
                        secondaryAction = null
                    )
                }
                setBusyTask(token, BusyTask("无线调试配对", "正在与本机 adbd 建立 TLS 配对..."))
                val pairRes = storageManager.pairWirelessAdb(host, pairingPort, pairingCode)
                if (pairRes.isFailure) {
                    clearBusyTask(token)
                    val mapped = pairRes.exceptionOrNull()?.let {
                        AdbErrorMapper.map(it, isPairingStage = true)
                    } ?: AdbMappedError(
                        category = AdbErrorCategory.PAIRING_CODE_INVALID,
                        userMessage = "配对失败：配对码可能输入有误，或配对端口已过期，请重新打开系统配对弹窗后填写新端口",
                        primaryAction = AdbRecoveryAction.ENTER_PORT,
                        secondaryAction = AdbRecoveryAction.OPEN_WIRELESS_DEBUG,
                        rawDetail = "unknown pair failure"
                    )
                    _adbLastError.value = mapped
                    recordPermissionFailure("无线 ADB 手动配对", mapped.rawDetail)
                    _manualAdbSheetState.update {
                        it.copy(
                            visible = true,
                            isSubmitting = false,
                            errorMessage = mapped.userMessage,
                            errorCategory = mapped.category,
                            primaryAction = mapped.primaryAction,
                            secondaryAction = mapped.secondaryAction
                        )
                    }
                    toast(mapped.userMessage)
                    return@runExclusiveTask
                }
                setBusyTask(token, BusyTask("激活离线保活", "配对成功，正在启动独立离线守护进程..."))
                val actRes = storageManager.activateWirelessAdbDaemon()
                clearBusyTask(token)
                actRes.onSuccess { msg ->
                    _adbLastError.value = null
                    resetPermissionFailures()
                    dismissManualAdbSheet()
                    if (adbPairingState.value.isSearching || adbPairingState.value.startError != null) {
                        AdbPairingService.stopPairingSearch(app)
                    }
                    toast(msg)
                    scanGameSoundDir(silent = true)
                }.onFailure { e ->
                    val mapped = withOemActivationTip(AdbErrorMapper.map(e, isPairingStage = false))
                    _adbLastError.value = mapped
                    recordPermissionFailure("无线 ADB 配对后自动激活", mapped.rawDetail)
                    _manualAdbSheetState.update {
                        it.copy(
                            visible = true,
                            modeIndex = 1,
                            isSubmitting = false,
                            errorMessage = "配对已成功，但自动激活未完成：${mapped.userMessage}",
                            errorCategory = mapped.category,
                            primaryAction = mapped.primaryAction,
                            secondaryAction = mapped.secondaryAction
                        )
                    }
                    toast("配对成功，但自动激活未完成：${mapped.userMessage}")
                }
            } finally {
                _manualAdbSheetState.update { if (it.isSubmitting) it.copy(isSubmitting = false) else it }
            }
        }
    }

    private fun withOemActivationTip(mapped: AdbMappedError): AdbMappedError {
        return if (mapped.category != AdbErrorCategory.NETWORK_ISSUE &&
            mapped.category != AdbErrorCategory.SECURITY_BLOCKED
        ) {
            mapped.copy(userMessage = OemPermissionGuide.appendActivationTip(mapped.userMessage))
        } else {
            mapped
        }
    }

    fun activateWirelessAdbDaemon(manualHost: String? = null, manualPort: Int? = null) {
        val fromSheet = _manualAdbSheetState.value.visible
        runExclusiveTask { token ->
            try {
                if (fromSheet) {
                    _manualAdbSheetState.update {
                        it.copy(
                            isSubmitting = true,
                            errorMessage = null,
                            errorCategory = null,
                            primaryAction = null,
                            secondaryAction = null
                        )
                    }
                }
                setBusyTask(token, BusyTask("激活无线 ADB 保活", "正在连接本机无线调试并启动独立守护进程..."))
                val res = storageManager.activateWirelessAdbDaemon(manualHost, manualPort)
                clearBusyTask(token)
                res.onSuccess { msg ->
                    _adbLastError.value = null
                    resetPermissionFailures()
                    if (fromSheet) dismissManualAdbSheet()
                    if (adbPairingState.value.isSearching || adbPairingState.value.startError != null) {
                        AdbPairingService.stopPairingSearch(app)
                    }
                    toast(msg)
                    scanGameSoundDir(silent = true)
                }.onFailure { e ->
                    val mapped = withOemActivationTip(AdbErrorMapper.map(e, isPairingStage = false))
                    _adbLastError.value = mapped
                    recordPermissionFailure(
                        if (fromSheet || manualPort != null) "无线 ADB 手动端口激活" else "无线 ADB 一键激活",
                        mapped.rawDetail
                    )
                    if (fromSheet) {
                        _manualAdbSheetState.update {
                            it.copy(
                                visible = true,
                                isSubmitting = false,
                                errorMessage = mapped.userMessage,
                                errorCategory = mapped.category,
                                primaryAction = mapped.primaryAction,
                                secondaryAction = mapped.secondaryAction
                            )
                        }
                    } else if (manualPort == null &&
                        mapped.category != AdbErrorCategory.PAIRING_REQUIRED &&
                        mapped.category != AdbErrorCategory.NETWORK_ISSUE
                    ) {
                        _manualAdbSheetState.value = ManualAdbSheetUiState(
                            visible = true,
                            modeIndex = 1,
                            isSubmitting = false,
                            errorMessage = mapped.userMessage,
                            errorCategory = mapped.category,
                            primaryAction = mapped.primaryAction,
                            secondaryAction = mapped.secondaryAction
                        )
                    }
                    toast(mapped.userMessage)
                }
            } finally {
                _manualAdbSheetState.update { if (it.isSubmitting) it.copy(isSubmitting = false) else it }
            }
        }
    }

    fun stopWirelessAdbDaemon() {
        runExclusiveTask { token ->
            setBusyTask(token, BusyTask("停止保活守护进程", "正在优雅关闭本机 ADB 守护进程..."))
            storageManager.stopWirelessAdbDaemon()
            clearBusyTask(token)
            toast("已停止离线保活守护进程")
        }
    }

    fun setPreferredAccessMode(mode: AccessMode) {
        storageManager.selectExplicitMode(mode)
        refreshStorageAndGameDir()
        toast("已切换为「${mode.shortLabel}」权限引擎")
    }

    fun updateGamePathConfig(packageName: String, soundSubPath: String, customOverride: String): Boolean {
        val newPackageName = packageName.trim().ifEmpty { AppConfig.DEFAULT_PACKAGE_NAME }
        if (!PathSafetyGuard.isValidAndroidPackageName(newPackageName)) {
            toast("游戏包名格式无效，请检查（例如 com.gaijingames.wtm）")
            return false
        }
        val newSoundSubPath = soundSubPath.trim().trim('/')
        val newCustomOverride = customOverride.trim().ifEmpty { null }
        val candidate = configStore.current.copy(
            packageName = newPackageName,
            soundSubPath = newSoundSubPath,
            customSoundRootOverride = newCustomOverride
        )
        val validation = PathSafetyGuard.validateGameSoundPath(
            candidate.resolvedSoundDir,
            expectedPackageName = newPackageName
        )
        if (validation.isFailure) {
            toast(validation.exceptionOrNull()?.message ?: "目标游戏路径未通过安全校验")
            return false
        }
        configStore.update {
            it.copy(
                packageName = newPackageName,
                soundSubPath = newSoundSubPath,
                customSoundRootOverride = newCustomOverride
            )
        }
        refreshStorageAndGameDir()
        toast("目标路径已通过校验并更新")
        return true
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
        consumePendingExternalImportIfReady()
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
        if (markDisclaimerAccepted) {
            consumePendingExternalImportIfReady()
        }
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
        val generation = synchronized(scanGameDirLock) {
            scanGameDirGeneration += 1
            scanGameDirJob?.cancel()
            scanGameDirGeneration
        }
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                _isScanningGameDir.value = true
                val res = repository.scanGameSoundDir()
                val isLatest = synchronized(scanGameDirLock) { scanGameDirGeneration == generation }
                if (!isLatest) return@launch
                res.onSuccess { items ->
                    _gameFiles.value = items
                    AppLogger.i("Storage", "scanGameSoundDir ok: ${items.size} files in ${configStore.current.resolvedSoundDir}")
                    if (!silent) toast("扫描完成：共 ${items.size} 个文件")
                }.onFailure { err ->
                    AppLogger.e("Storage", "scanGameSoundDir failed", err)
                    if (!silent) toast("扫描目录失败: ${err.message}")
                }
            } finally {
                synchronized(scanGameDirLock) {
                    if (scanGameDirGeneration == generation) {
                        scanGameDirJob = null
                        _isScanningGameDir.value = false
                    }
                }
            }
        }
        val shouldStart = synchronized(scanGameDirLock) {
            if (scanGameDirGeneration == generation) {
                scanGameDirJob = job
                true
            } else {
                false
            }
        }
        if (shouldStart) job.start() else job.cancel()
    }

    // ==================== Voice Packs ====================

    fun importZipPack(uri: Uri, overrideDisplayName: String? = null) {
        runExclusiveTask { token ->
            performImportZipPack(uri, token, overrideDisplayName = overrideDisplayName)
        }
    }

    private suspend fun performImportZipPack(
        uri: Uri,
        token: ExclusiveTaskToken,
        overrideDisplayName: String? = null
    ) {
        setBusyTask(token, BusyTask("导入语音包", "正在解析压缩包...", 0f))
        val customName = overrideDisplayName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
        val res = repository.importFromZipUri(uri, customName = customName) { p, msg ->
            setBusyTask(token, BusyTask("导入语音包", msg, p))
        }
        res.onSuccess { pack ->
            handleImportedPackSuccess(pack)
        }.onFailure { e ->
            toast("导入失败: ${e.message}")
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
            if (namedUris.size == 1) {
                val singleUri = namedUris.first().first
                val (format, _) = inspectUriFileHeader(singleUri)
                if (format == ArchiveFormat.ZIP || format == ArchiveFormat.RAR4 || format == ArchiveFormat.RAR5) {
                    toast("检测到所选为压缩包，已自动转入「导入压缩包」流程")
                    smartImportZip(singleUri)
                    return@launch
                }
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
            runExclusiveTask { token ->
                setBusyTask(token, BusyTask("检测音频文件", "正在识别语音包格式..."))
                val hint = repository.detectPcPackSignatureFromUris(validUris, packName, currentPreloadedReferenceSizes())
                if (hint.isLikelyPcPack) {
                    _pendingSmartZip.value = SmartZipPrompt(bankUris = validUris, packName = packName, hint = hint)
                } else {
                    performImportBankFiles(validUris, packName, token)
                }
            }
        }
    }

    private suspend fun performImportBankFiles(uris: List<Uri>, packName: String, token: ExclusiveTaskToken) {
        if (uris.isEmpty()) return
        setBusyTask(token, BusyTask("导入 Bank 文件", "正在复制并校验...", 0f))
        val res = repository.importFromBankUris(uris, packName) { p, msg ->
            setBusyTask(token, BusyTask("导入 Bank 文件", msg, p))
        }
        clearBusyTask(token)
        res.onSuccess(::handleImportedPackSuccess).onFailure { e ->
            toast("导入失败: ${e.message}")
        }
    }

    fun importFolderPack(treeUri: Uri) {
        runExclusiveTask { token ->
            setBusyTask(token, BusyTask("检测文件夹结构", "正在识别语音包格式..."))
            val hint = repository.detectPcPackSignatureFromFolder(treeUri, currentPreloadedReferenceSizes())
            if (hint.isLikelyPcPack) {
                _pendingSmartZip.value = SmartZipPrompt(folderUri = treeUri, hint = hint)
            } else {
                performImportFolderPack(treeUri, token)
            }
        }
    }

    private suspend fun performImportFolderPack(treeUri: Uri, token: ExclusiveTaskToken) {
        setBusyTask(token, BusyTask("导入文件夹语音包", "正在扫描文件夹...", 0f))
        val res = repository.importFromFolderUri(treeUri) { p, msg ->
            setBusyTask(token, BusyTask("导入文件夹语音包", msg, p))
        }
        clearBusyTask(token)
        res.onSuccess(::handleImportedPackSuccess).onFailure { e ->
            toast("导入失败: ${e.message}")
        }
    }

    fun applyVoicePack(packId: String) {
        runExclusiveTask { token ->
            setBusyTask(token, BusyTask("应用语音包", "正在准备文件...", 0f))
            val res = repository.applyPack(packId) { p, msg ->
                setBusyTask(token, BusyTask("应用语音包", msg, p))
            }
            res.onSuccess { r ->
                AppLogger.i("Pack", "applyPack ok: ${r.packName}, replaced=${r.replacedCount}, backedUp=${r.backedUpCount}")
                toast("已应用「${r.packName}」：替换 ${r.replacedCount} 个，新备份 ${r.backedUpCount} 个原版文件")
                clearBusyTask(token)
                scanGameSoundDir(silent = true)
            }.onFailure { e ->
                AppLogger.e("Pack", "applyPack failed: packId=$packId", e)
                toast("应用失败: ${e.message}")
            }
        }
    }

    fun restoreOriginalVoice() {
        runExclusiveTask { token ->
            setBusyTask(token, BusyTask("还原原版语音", "正在恢复备份文件...", 0f))
            val res = repository.restoreOriginal { p, msg ->
                setBusyTask(token, BusyTask("还原原版语音", msg, p))
            }
            res.onSuccess { r ->
                AppLogger.i("Pack", "restoreOriginal ok: restored=${r.restoredCount}, deletedAdded=${r.deletedAddedCount}")
                if (HotSwapService.status.value.isRunning) {
                    HotSwapService.stopHotSwap(app)
                }
                toast("还原完成：恢复 ${r.restoredCount} 个原版文件，清理 ${r.deletedAddedCount} 个新增文件")
                clearBusyTask(token)
                scanGameSoundDir(silent = true)
            }.onFailure { e ->
                AppLogger.e("Pack", "restoreOriginal failed", e)
                toast("还原失败: ${e.message}")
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
        runExclusiveTask { token ->
            setBusyTask(token, BusyTask("导出语音包", "正在打包 ZIP..."))
            val res = repository.exportPackToZip(packId)
            clearBusyTask(token)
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
    ): Boolean {
        if (!preset.isActive) {
            toast("请选择需要增强的音量档位")
            return false
        }
        return runExclusiveTask(cancellable = true) { token ->
            val cancelFlag = token.cancelFlag
            val startMs = System.currentTimeMillis()
            AppLogger.i(
                "Boost",
                "start: packId=$packId, preset=${preset.name}, overwrite=$overwriteExisting, " +
                    "suppressNoise=$suppressNoise, selected=${selectedRelativePaths?.size ?: -1}, native=${NativeAudioBridge.isAvailable}"
            )
            setBusyTask(token, BusyTask("音量增强 (${preset.shortLabel})", "正在加载音频码本与准备解码...", 0f, cancellable = true))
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
                            setBusyTask(token, BusyTask("音量增强 (${preset.shortLabel})", msg, p, cancellable = true))
                        }
                    }
                )
            }
            if (cancelFlag.get()) return@runExclusiveTask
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
        }
    }

    fun exportGameFile(entry: GameFileEntry) {
        runExclusiveTask { token ->
            setBusyTask(token, BusyTask("提取游戏音频", "正在提取 ${entry.name}..."))
            val outDir = File(app.filesDir, "exports").apply { mkdirs() }
            val dest = File(outDir, entry.name)
            val res = repository.extractGameFileToLocal(entry, dest)
            clearBusyTask(token)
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
            val (displayName, headerResult) = withContext(Dispatchers.IO) {
                queryDisplayName(uri).orEmpty() to inspectUriFileHeader(uri)
            }
            val (format, isFmodAudio) = headerResult
            if (format == ArchiveFormat.UNKNOWN) {
                if (isFmodAudio && isBankOrFsbName(displayName)) {
                    toast("检测到所选为 .bank 音频文件，已自动载入 PC 适配")
                    inspectPcBankUris(listOf(uri), displayName.substringBeforeLast('.').ifBlank { "PC 适配 Bank" })
                } else {
                    toast(ArchiveFormatDetector.NOT_ARCHIVE_ERROR_MESSAGE)
                }
                return@launch
            }
            runExclusiveTask { token ->
                setBusyTask(token, BusyTask("分析 PC 语音包", "正在解压并解析 FMOD Bank 结构..."))
                val res = pcAdapter.inspectZip(uri, LanguageTarget.AUTO_MATCH)
                res.onSuccess { session ->
                    replacePcSession(session, suggestedAuthor = null)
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
            }
        }
    }

    private fun replacePcSession(session: PcAdaptSession, suggestedAuthor: String?) {
        val oldSession = _pcSession.value
        _pcSession.value = session
        _pcSuggestedAuthor.value = suggestedAuthor
        if (oldSession != null && oldSession !== session) {
            pcAdapter.disposeSession(oldSession)
        }
    }

    fun inspectPcFolder(treeUri: Uri) {
        runExclusiveTask { token ->
            setBusyTask(token, BusyTask("分析 PC 语音包", "正在扫描目录与解析 FMOD Bank..."))
            val res = pcAdapter.inspectFolder(treeUri, LanguageTarget.AUTO_MATCH)
            res.onSuccess { session ->
                replacePcSession(session, suggestedAuthor = null)
                toast("已识别 ${session.items.size} 个 .bank 文件")
            }.onFailure { e ->
                toast("解析文件夹失败: ${e.message}")
            }
        }
    }

    fun inspectPcBankUris(uris: List<Uri>, packName: String) {
        runExclusiveTask { token ->
            setBusyTask(token, BusyTask("分析 PC 语音包", "正在读取音频文件并解析 FMOD Bank..."))
            val res = pcAdapter.inspectBankUris(uris, packName, LanguageTarget.AUTO_MATCH)
            res.onSuccess { session ->
                replacePcSession(session, suggestedAuthor = null)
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

    fun updatePcMappingTarget(itemId: String, newTargetRelativePath: String): Boolean {
        val current = _pcSession.value ?: return false
        if (current.items.none { it.id == itemId }) return false
        val cleaned = newTargetRelativePath.trim()
        if (cleaned.isEmpty() || cleaned.contains(" / ")) {
            toast("目标路径无效，请输入位于 files/sound/ 下的相对路径")
            return false
        }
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
        return true
    }

    fun clearPcSession() {
        pcAdapter.disposeSession(_pcSession.value)
        _pcSession.value = null
        _pcSuggestedAuthor.value = null
    }

    fun buildAdaptedMobilePack(packName: String, author: String) {
        val session = _pcSession.value ?: return
        runExclusiveTask(cancellable = true) { token ->
            val cancelFlag = token.cancelFlag
            setBusyTask(token, BusyTask("生成手游语音包", "正在转换并写入语音包库...", 0f, cancellable = true))
            val res = pcAdapter.buildMobilePack(
                session = session,
                packName = packName,
                author = author,
                isCancelled = { cancelFlag.get() }
            ) { p, msg ->
                if (!cancelFlag.get()) {
                    setBusyTask(token, BusyTask("生成手游语音包", msg, p, cancellable = true))
                }
            }
            if (cancelFlag.get()) return@runExclusiveTask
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
        }
    }

    fun importPcSessionDirectlyAsMobilePack() {
        val session = _pcSession.value ?: return
        runExclusiveTask { token ->
            setBusyTask(token, BusyTask("直接导入手游语音包", "正在写入语音包库...", 0f))
            val res = pcAdapter.importSessionDirectlyAsMobilePack(
                session = session,
                packName = session.sourceName
            ) { p, msg ->
                setBusyTask(token, BusyTask("直接导入手游语音包", msg, p))
            }
            clearBusyTask(token)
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
        _wtLiveState.update { it.copy(sort = sort) }
        if (configStore.current.wtLiveDisclaimerAccepted) {
            refreshWtLiveFeed()
        }
    }

    fun setWtLiveQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            configStore.update { cfg ->
                val updated = buildList {
                    add(trimmed)
                    cfg.wtLiveSearchHistory.forEach { old ->
                        if (!old.equals(trimmed, ignoreCase = true) && size < 6) {
                            add(old)
                        }
                    }
                }
                cfg.copy(wtLiveSearchHistory = updated)
            }
        }
        _wtLiveState.update { it.copy(query = query) }
        if (configStore.current.wtLiveDisclaimerAccepted) {
            refreshWtLiveFeed()
        }
    }

    fun removeWtLiveSearchHistory(term: String) {
        configStore.update { cfg ->
            cfg.copy(wtLiveSearchHistory = cfg.wtLiveSearchHistory.filterNot { it == term })
        }
    }

    fun clearWtLiveSearchHistory() {
        configStore.update { cfg ->
            cfg.copy(wtLiveSearchHistory = emptyList())
        }
    }

    fun setWtLiveAlsoSaveToDownloads(enabled: Boolean) {
        configStore.update { cfg ->
            cfg.copy(wtLiveAlsoSaveToDownloads = enabled)
        }
    }

    fun setWtLiveNoImageMode(enabled: Boolean) {
        configStore.update { cfg ->
            cfg.copy(wtLiveNoImageMode = enabled)
        }
        toast(if (enabled) "已开启无图模式，列表跳过封面加载" else "已关闭无图模式")
    }

    fun setWtLiveCategory(category: WtLiveCategory?) {
        _wtLiveState.update { it.copy(selectedCategory = category) }
    }

    fun refreshWtLiveFeed() {
        wtLiveFetchJob?.cancel()
        val sort = _wtLiveState.value.sort
        val query = _wtLiveState.value.query
        val cacheKey = sort to query.trim().lowercase()
        val cachedMemory = synchronized(wtLiveMemoryCache) { wtLiveMemoryCache[cacheKey] }
        val isInitialEmptyDefault = _wtLiveState.value.items.isEmpty() && query.isBlank()
        if (cachedMemory != null) {
            _wtLiveState.update {
                it.copy(
                    items = cachedMemory.items,
                    page = cachedMemory.page,
                    hasMore = cachedMemory.hasMore,
                    isLoading = true,
                    isLoadingMore = false,
                    isShowingCachedData = true,
                    error = null,
                    hasLoadedOnce = true
                )
            }
        } else {
            _wtLiveState.update {
                it.copy(
                    isLoading = true,
                    isLoadingMore = false,
                    isShowingCachedData = false,
                    error = null
                )
            }
        }
        wtLiveFetchJob = viewModelScope.launch {
            if (cachedMemory == null && isInitialEmptyDefault) {
                val diskCached = withContext(Dispatchers.IO) {
                    WtLiveFeedDiskCache.readCachedFeed(getApplication<Application>().cacheDir, sort)
                }
                if (diskCached != null && diskCached.items.isNotEmpty()) {
                    synchronized(wtLiveMemoryCache) { wtLiveMemoryCache[cacheKey] = diskCached }
                    _wtLiveState.update {
                        if (it.items.isEmpty() && it.isLoading) {
                            it.copy(
                                items = diskCached.items,
                                page = diskCached.page,
                                hasMore = diskCached.hasMore,
                                isShowingCachedData = true,
                                hasLoadedOnce = true
                            )
                        } else {
                            it
                        }
                    }
                }
            }
            val cacheDir = getApplication<Application>().cacheDir
            val res = WtLiveClient.fetchSoundFeed(
                page = 0,
                sort = sort,
                rawQuery = query,
                onRawJson = { rawJson ->
                    if (query.isBlank()) {
                        WtLiveFeedDiskCache.writeCachedFeed(cacheDir, sort, rawJson)
                    }
                }
            )
            res.onSuccess { feedPage ->
                synchronized(wtLiveMemoryCache) { wtLiveMemoryCache[cacheKey] = feedPage }
                _wtLiveState.update {
                    it.copy(
                        items = feedPage.items,
                        page = feedPage.page,
                        hasMore = feedPage.hasMore,
                        isLoading = false,
                        isLoadingMore = false,
                        isShowingCachedData = false,
                        error = null,
                        hasLoadedOnce = true
                    )
                }
            }.onFailure { e ->
                if (e is CancellationException) return@onFailure
                AppLogger.e("WtLive", "refresh failed", e)
                _wtLiveState.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        error = e.message ?: "网络请求失败，请检查网络连接",
                        hasLoadedOnce = true
                    )
                }
            }
        }
    }

    fun loadMoreWtLiveFeed() {
        val cur = _wtLiveState.value
        if (cur.isLoading || cur.isLoadingMore || !cur.hasMore) return
        val nextPage = cur.page + 1
        _wtLiveState.update { it.copy(isLoadingMore = true, error = null) }
        wtLiveFetchJob = viewModelScope.launch {
            val res = WtLiveClient.fetchSoundFeed(page = nextPage, sort = cur.sort, rawQuery = cur.query)
            res.onSuccess { feedPage ->
                _wtLiveState.update { state ->
                    val existingIds = state.items.mapTo(HashSet()) { it.id }
                    val merged = state.items + feedPage.items.filter { it.id !in existingIds }
                    state.copy(
                        items = merged,
                        page = feedPage.page,
                        hasMore = feedPage.hasMore,
                        isLoadingMore = false,
                        error = null
                    )
                }
            }.onFailure { e ->
                if (e is CancellationException) return@onFailure
                AppLogger.e("WtLive", "loadMore failed: page=$nextPage", e)
                _wtLiveState.update { it.copy(isLoadingMore = false) }
                toast("加载更多失败: ${e.message}")
            }
        }
    }

    fun cancelWtLiveDownload() {
        wtLiveDownloadGeneration.incrementAndGet()
        val job = wtLiveDownloadJob
        wtLiveDownloadJob = null
        job?.cancel()
        _wtLiveState.update { state ->
            state.copy(
                downloadingItemId = null,
                downloadProgress = -1f,
                downloadStatusText = "",
                downloadSpeedBytesPerSec = 0L
            )
        }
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
            toast("该资源为 7z 格式，请点「保存到下载目录」高速下载后解压，再使用文件夹导入")
            return
        }
        val dlDir = File(app.cacheDir, "wtlive_downloads").apply { mkdirs() }
        val safeName = WtLiveClient.sanitizeFileName(item.fileName, item.id)
        val destFile = File(dlDir, "${item.id}_$safeName")

        val generation = wtLiveDownloadGeneration.incrementAndGet()
        _wtLiveState.update { state ->
            state.copy(
                downloadingItemId = item.id,
                downloadProgress = if (item.fileSizeBytes > 0L) 0f else -1f,
                downloadStatusText = "正在连接 WT Live...",
                downloadSpeedBytesPerSec = 0L
            )
        }

        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val selfJob = coroutineContext[Job]
            var lastSpeedSampleMs = System.currentTimeMillis()
            var lastSpeedSampleBytes = 0L
            var smoothedSpeedBytesPerSec = 0L
            try {
                val dlRes = WtLiveClient.downloadArchive(
                    url = item.downloadUrl,
                    destFile = destFile,
                    expectedSize = item.fileSizeBytes
                ) { downloaded, total ->
                    if (wtLiveDownloadGeneration.get() == generation) {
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
                        _wtLiveState.update { state ->
                            if (state.downloadingItemId == item.id) {
                                state.copy(
                                    downloadProgress = progress,
                                    downloadStatusText = text,
                                    downloadSpeedBytesPerSec = smoothedSpeedBytesPerSec
                                )
                            } else {
                                state
                            }
                        }
                    }
                }

                val downloadedFile = dlRes.getOrElse { e ->
                    if (e is CancellationException || wtLiveDownloadGeneration.get() != generation) return@launch
                    AppLogger.e("WtLive", "download failed: id=${item.id}", e)
                    toast("下载失败: ${e.message}")
                    return@launch
                }

                if (saveOnly) {
                    try {
                        if (wtLiveDownloadGeneration.get() == generation) {
                            _wtLiveState.update { state ->
                                if (state.downloadingItemId == item.id) {
                                    state.copy(downloadStatusText = "正在写入系统下载目录...")
                                } else {
                                    state
                                }
                            }
                        }
                        val exportRes = com.wtmt.voicechanger.util.DownloadExportHelper.saveFileToPublicDownloads(
                            context = app,
                            sourceFile = downloadedFile,
                            displayName = safeName
                        )
                        exportRes.onSuccess { savedPath ->
                            if (wtLiveDownloadGeneration.get() == generation) {
                                AppLogger.i("WtLive", "save to downloads ok: id=${item.id}, path=$savedPath")
                                toast("已保存到 $savedPath")
                            }
                        }.onFailure { e ->
                            if (wtLiveDownloadGeneration.get() == generation) {
                                AppLogger.e("WtLive", "save to downloads failed: id=${item.id}", e)
                                toast("保存失败: ${e.message}")
                            }
                        }
                    } finally {
                        runCatching { downloadedFile.delete() }
                    }
                    return@launch
                }

                var alsoSavedToDownloads = false
                if (!saveOnly && configStore.current.wtLiveAlsoSaveToDownloads && lowerName.endsWith(".zip")) {
                    val exportRes = com.wtmt.voicechanger.util.DownloadExportHelper.saveFileToPublicDownloads(
                        context = app,
                        sourceFile = downloadedFile,
                        displayName = safeName
                    )
                    exportRes.onSuccess { savedPath ->
                        alsoSavedToDownloads = true
                        AppLogger.i("WtLive", "auto-save to downloads ok: id=${item.id}, path=$savedPath")
                    }.onFailure { e ->
                        AppLogger.w("WtLive", "auto-save to downloads failed (non-blocking): id=${item.id}, err=${e.message}")
                    }
                }

                val token = tryAcquireExclusiveTask(notifyOnReject = false)
                if (token == null) {
                    runCatching { downloadedFile.delete() }
                    toast("已下载完成，但当前有其他任务进行中，请稍后再试")
                    return@launch
                }
                try {
                    setBusyTask(token, BusyTask("分析 WT Live 语音包", "正在解压并解析 FMOD Bank 结构..."))
                    // Two-phase swap: parse the new package first, keep the old session on failure.
                    val adaptRes = pcAdapter.inspectLocalZipFile(
                        zipFile = downloadedFile,
                        displayName = item.fileName.substringBeforeLast('.').ifBlank { item.fileName },
                        target = LanguageTarget.AUTO_MATCH
                    )
                    adaptRes.onSuccess { session ->
                        if (wtLiveDownloadGeneration.get() == generation) {
                            replacePcSession(session, suggestedAuthor = "${item.authorName} · WT Live")
                            _workshopSubTab.value = WorkshopSubTab.PC_ADAPTER
                            AppLogger.i(
                                "WtLive",
                                "download+adapt ok: id=${item.id}, banks=${session.items.size}, author=${item.authorName}"
                            )
                            val savedSuffix = if (alsoSavedToDownloads) "，并已保存到下载目录" else ""
                            toast("已导入 PC 适配：识别到 ${session.items.size} 个 .bank 文件$savedSuffix")
                        } else {
                            pcAdapter.disposeSession(session)
                        }
                    }.onFailure { e ->
                        if (e !is CancellationException) {
                            AppLogger.e("WtLive", "adapt failed: id=${item.id}", e)
                            toast("解析失败: ${e.message}")
                        }
                    }
                } finally {
                    releaseExclusiveTask(token)
                    runCatching { downloadedFile.delete() }
                }
            } finally {
                if (wtLiveDownloadGeneration.get() == generation) {
                    _wtLiveState.update { state ->
                        if (state.downloadingItemId == item.id) {
                            state.copy(
                                downloadingItemId = null,
                                downloadProgress = -1f,
                                downloadStatusText = "",
                                downloadSpeedBytesPerSec = 0L
                            )
                        } else {
                            state
                        }
                    }
                    if (wtLiveDownloadJob === selfJob) {
                        wtLiveDownloadJob = null
                    }
                }
            }
        }
        wtLiveDownloadJob = job
        job.start()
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
        runExclusiveTask { token ->
            stopStudioPreview()
            setBusyTask(token, BusyTask("加载至自制工坊", "正在从游戏目录提取 ${entry.name}..."))
            val studioDir = File(app.cacheDir, "studio_workspace").apply { mkdirs() }
            val localFile = File(studioDir, entry.name)
            val res = repository.extractGameFileToLocal(entry, localFile)
            res.onSuccess { file ->
                loadBankIntoStudio(file, entry.relativePath, token)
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
        runExclusiveTask { token ->
            stopStudioPreview()
            loadBankIntoStudio(file, relativePath, token)
            _selectedTab.value = AppTab.WORKSHOP
            _workshopSubTab.value = WorkshopSubTab.STUDIO
        }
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
            runExclusiveTask { token ->
                stopStudioPreview()
                setBusyTask(token, BusyTask("解析本地 Bank", "正在复制并读取 FMOD 结构..."))
                val copyRes = withContext(Dispatchers.IO) {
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
                copyRes.onSuccess { (file, name) ->
                    loadBankIntoStudio(file, name, token)
                }.onFailure { e ->
                    toast("打开失败: ${e.message}")
                }
            }
        }
    }

    private fun beginStudioPreviewRequest(): Long {
        val gen = previewGeneration.incrementAndGet()
        previewDecodeJob?.cancel()
        previewDecodeJob = null
        previewPlayer.stop()
        return gen
    }

    private fun stopStudioPreview() {
        beginStudioPreviewRequest()
        _studioState.value = _studioState.value.copy(
            playingSlotIndex = null,
            decodingSlotIndex = null
        )
    }

    private fun clearPlayingSlotIfCurrent(generation: Long, slotIndex: Int) {
        if (previewGeneration.get() != generation) return
        val cur = _studioState.value
        if (cur.playingSlotIndex == slotIndex) {
            _studioState.value = cur.copy(
                playingSlotIndex = null,
                decodingSlotIndex = null
            )
        }
    }

    private fun refreshStudioDraftSummary() {
        viewModelScope.launch {
            val summary = withContext(draftWriteDispatcher) { studioDraftStore.loadSummary() }
            _studioState.value = _studioState.value.copy(draftSummary = summary)
        }
    }

    private fun isPreloadedBankName(targetRelPath: String, fileName: String): Boolean {
        val targetName = targetRelPath.replace('\\', '/').substringAfterLast('/').lowercase()
        val srcName = fileName.replace('\\', '/').substringAfterLast('/').lowercase()
        return targetName in PreloadedBankGuard.PRELOADED_BANK_NAMES ||
            srcName in PreloadedBankGuard.PRELOADED_BANK_NAMES
    }

    private suspend fun loadBankIntoStudio(file: File, targetRelPath: String, token: ExclusiveTaskToken) {
        setBusyTask(token, BusyTask("解析 FMOD Bank", "正在解析 ${file.name}..."))
        val loadRes = withContext(draftWriteDispatcher) {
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
                decodingSlotIndex = null,
                searchQuery = "",
                draftSummary = summary
            )
        }.onFailure { e ->
            if (e !is CancellationException) {
                toast("解析失败: ${e.message}")
            }
        }
    }

    fun resumeStudioDraft() {
        stopStudioPreview()
        runExclusiveTask { token ->
            setBusyTask(token, BusyTask("恢复工坊草稿", "正在读取本地草稿与 Bank 结构..."))
            val res = withContext(draftWriteDispatcher) {
                runCatching {
                    val draft = studioDraftStore.loadDraft() ?: error("未找到可恢复的草稿")
                    FsbVorbisRebuilder.ensureLoaded(app)
                    val info = FmodBankParser.parse(draft.sourceFile).getOrThrow()
                    val summary = studioDraftStore.loadSummary()
                    Triple(draft, info, summary)
                }
            }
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
                    decodingSlotIndex = null,
                    searchQuery = "",
                    draftSummary = summary
                )
                toast("已恢复草稿「${draft.sourceFileName}」（共 ${draft.replacementsByBlock.values.sumOf { it.size }} 条替换记录）")
            }.onFailure { e ->
                if (e !is CancellationException) {
                    toast("恢复草稿失败: ${e.message}")
                }
            }
        }
    }

    fun discardStudioDraft() {
        stopStudioPreview()
        viewModelScope.launch {
            withContext(draftWriteDispatcher) { studioDraftStore.deleteDraft() }
            _studioState.value = StudioState()
            toast("已丢弃工坊草稿")
        }
    }

    fun selectStudioBlock(index: Int) {
        beginStudioPreviewRequest()
        _studioState.value = _studioState.value.copy(
            selectedBlockIndex = index,
            playingSlotIndex = null,
            decodingSlotIndex = null
        )
        viewModelScope.launch {
            withContext(draftWriteDispatcher) {
                studioDraftStore.updateMeta(selectedBlockIndex = index)
            }
        }
    }

    fun setStudioOutputMode(mode: Fsb5Mode) {
        val curr = _studioState.value
        if (curr.isPreloadedBank && mode != Fsb5Mode.FADPCM) {
            toast("预加载 Bank 必须保持 FADPCM 格式以维持固定偏移")
            return
        }
        _studioState.value = curr.copy(outputMode = mode)
        viewModelScope.launch {
            withContext(draftWriteDispatcher) {
                studioDraftStore.updateMeta(outputMode = mode)
            }
        }
    }

    fun setStudioVolumeBoost(preset: VolumeBoostPreset) {
        _studioState.value = _studioState.value.copy(volumeBoost = preset)
        viewModelScope.launch {
            withContext(draftWriteDispatcher) {
                studioDraftStore.updateMeta(volumeBoost = preset)
            }
        }
    }

    fun setStudioSearchQuery(q: String) {
        _studioState.value = _studioState.value.copy(searchQuery = q)
    }

    fun clearStudioReplacements() {
        beginStudioPreviewRequest()
        val curr = _studioState.value
        val blockIdx = curr.selectedBlockIndex
        val updatedByBlock = curr.replacementsByBlock - blockIdx
        _studioState.value = curr.copy(
            replacementsByBlock = updatedByBlock,
            playingSlotIndex = null,
            decodingSlotIndex = null
        )
        viewModelScope.launch {
            val summary = withContext(draftWriteDispatcher) {
                studioDraftStore.clearBlockReplacements(blockIdx)
                studioDraftStore.loadSummary()
            }
            _studioState.value = _studioState.value.copy(draftSummary = summary)
        }
    }

    fun closeStudioBank() {
        stopStudioPreview()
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
            runExclusiveTask { token ->
                stopStudioPreview()
                val name = previewName.ifBlank { "custom_audio" }
                setBusyTask(token, BusyTask("解码音频", "正在将自定义音频解码并保存草稿..."))
                val saveRes = withContext(draftWriteDispatcher) {
                    runCatching {
                        val audio = AudioDecoder.decodeUri(app, audioUri).getOrThrow()
                        val record = studioDraftStore.saveSlotReplacement(blockIdx, slotIndex, name, audio)
                        val summary = studioDraftStore.loadSummary()
                        record to summary
                    }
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
                    if (e !is CancellationException) {
                        toast("音频解码失败: ${e.message}")
                    }
                }
            }
        }
    }

    fun batchReplaceStudioFromFolder(treeUri: Uri) {
        val currState = _studioState.value
        val block = currState.activeBlock ?: return
        val blockIdx = currState.selectedBlockIndex
        runExclusiveTask { token ->
            stopStudioPreview()
            setBusyTask(token, BusyTask("批量匹配音频", "正在扫描文件夹...", 0f))
            val res = withContext(draftWriteDispatcher) {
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
                            setBusyTask(
                                token,
                                BusyTask(
                                    "批量匹配音频",
                                    "解码 ${doc.name} -> ${sample.name}",
                                    idx.toFloat() / maxOf(1, block.samples.size)
                                )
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
            res.onSuccess { (updatedMap, count, summary) ->
                val curr = _studioState.value
                _studioState.value = curr.copy(
                    replacementsByBlock = curr.replacementsByBlock + (blockIdx to updatedMap),
                    draftSummary = summary
                )
                toast("批量匹配完成：成功替换 $count / ${block.samples.size} 条语音槽位")
            }.onFailure { e ->
                if (e !is CancellationException) {
                    toast("批量匹配失败: ${e.message}")
                }
            }
        }
    }

    fun removeStudioSlotReplacement(slotIndex: Int) {
        stopStudioPreview()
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
            val summary = withContext(draftWriteDispatcher) {
                studioDraftStore.removeSlotReplacement(blockIdx, slotIndex)
                studioDraftStore.loadSummary()
            }
            _studioState.value = _studioState.value.copy(draftSummary = summary)
        }
    }

    fun togglePlayStudioSlot(sample: Fsb5SampleInfo) {
        val state = _studioState.value
        if (state.playingSlotIndex == sample.index || state.decodingSlotIndex == sample.index) {
            stopStudioPreview()
            return
        }

        val replaced = state.replacements[sample.index]
        if (replaced != null) {
            val gen = beginStudioPreviewRequest()
            _studioState.value = _studioState.value.copy(
                playingSlotIndex = sample.index,
                decodingSlotIndex = null
            )
            runCatching {
                previewPlayer.playFile(replaced.draftWavFile) {
                    viewModelScope.launch { clearPlayingSlotIfCurrent(gen, sample.index) }
                }
            }.onFailure { e ->
                if (previewGeneration.get() == gen) {
                    if (_studioState.value.playingSlotIndex == sample.index) {
                        _studioState.value = _studioState.value.copy(
                            playingSlotIndex = null,
                            decodingSlotIndex = null
                        )
                    }
                    toast("试听失败: ${e.message ?: e.javaClass.simpleName}")
                }
            }
            return
        }

        val srcFile = state.sourceFile ?: return
        val block = state.activeBlock ?: return

        val gen = beginStudioPreviewRequest()
        // Visual feedback while decoding: the UI shows "decoding" until playback really starts.
        _studioState.value = _studioState.value.copy(
            decodingSlotIndex = sample.index,
            playingSlotIndex = null
        )
        val decodeJob = viewModelScope.launch {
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
            if (previewGeneration.get() != gen) {
                decodeRes.getOrNull()?.second?.let { file -> runCatching { file.delete() } }
                return@launch
            }
            decodeRes.onSuccess { (audio, file) ->
                val playRes = runCatching {
                    _studioState.value = _studioState.value.copy(
                        playingSlotIndex = sample.index,
                        decodingSlotIndex = null
                    )
                    if (audio != null) {
                        previewPlayer.playPcm(audio) {
                            viewModelScope.launch { clearPlayingSlotIfCurrent(gen, sample.index) }
                        }
                    } else if (file != null) {
                        previewPlayer.playFile(file) {
                            viewModelScope.launch { clearPlayingSlotIfCurrent(gen, sample.index) }
                        }
                    }
                }
                playRes.onFailure { e ->
                    if (previewGeneration.get() == gen) {
                        if (_studioState.value.playingSlotIndex == sample.index) {
                            _studioState.value = _studioState.value.copy(
                                playingSlotIndex = null,
                                decodingSlotIndex = null
                            )
                        }
                        toast("试听失败: ${e.message ?: e.javaClass.simpleName}")
                    }
                }
            }.onFailure { e ->
                if (previewGeneration.get() != gen) return@onFailure
                if (e is CancellationException) return@onFailure
                if (_studioState.value.playingSlotIndex == sample.index ||
                    _studioState.value.decodingSlotIndex == sample.index
                ) {
                    _studioState.value = _studioState.value.copy(
                        playingSlotIndex = null,
                        decodingSlotIndex = null
                    )
                }
                toast(e.message ?: "无法试听")
            }
        }
        previewDecodeJob = decodeJob
    }

    fun exportStudioSlotWav(sample: Fsb5SampleInfo) {
        val state = _studioState.value
        val srcFile = state.sourceFile ?: return
        val block = state.activeBlock ?: return

        runExclusiveTask { token ->
            setBusyTask(token, BusyTask("导出 WAV", "正在解码 ${sample.name}..."))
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
            clearBusyTask(token)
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
        runExclusiveTask(cancellable = true) { token ->
            val cancelFlag = token.cancelFlag
            stopStudioPreview()
            _studioState.value = _studioState.value.copy(
                playingSlotIndex = null,
                decodingSlotIndex = null
            )
            setBusyTask(token, BusyTask("重打包 FMOD Bank", "正在准备音频编码...", 0f, cancellable = true))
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
                                setBusyTask(token, BusyTask("重打包 FMOD Bank", msg, p * 0.85f, cancellable = true))
                            }
                        }
                    ).also { r ->
                        if (r.isFailure) outTmp.delete()
                    }
                }

            if (cancelFlag.get()) {
                repackRes.getOrNull()?.outputFile?.delete()
                return@runExclusiveTask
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
                                setBusyTask(token, BusyTask("保存到语音包库", msg, 0.85f + p * 0.15f, cancellable = false))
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
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    private fun queryFileSize(uri: Uri): Long? {
        return runCatching {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getLong(0).takeIf { it > 0L } else null
            }
        }.getOrNull()
    }

    override fun onCleared() {
        super.onCleared()
        previewGeneration.incrementAndGet()
        previewDecodeJob?.cancel()
        previewDecodeJob = null
        previewPlayer.stop()
        pcAdapter.disposeSession(_pcSession.value)
    }
}
