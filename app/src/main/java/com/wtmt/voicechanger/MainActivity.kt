package com.wtmt.voicechanger

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wtmt.voicechanger.storage.ShizukuStorageProvider
import com.wtmt.voicechanger.storage.StorageOverview
import com.wtmt.voicechanger.ui.AppTab
import com.wtmt.voicechanger.ui.MainViewModel
import com.wtmt.voicechanger.ui.WorkshopSubTab
import com.wtmt.voicechanger.ui.components.BusyOverlayDialog
import com.wtmt.voicechanger.ui.components.ObsidianAmbientBackground
import com.wtmt.voicechanger.ui.components.ObsidianSegmentedBar
import com.wtmt.voicechanger.ui.components.PulsingStatusDot
import com.wtmt.voicechanger.ui.screens.GameFilesScreen
import com.wtmt.voicechanger.ui.screens.PacksScreen
import com.wtmt.voicechanger.ui.screens.PcAdapterScreen
import com.wtmt.voicechanger.ui.screens.SettingsScreen
import com.wtmt.voicechanger.ui.screens.VoiceStudioScreen
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import com.wtmt.voicechanger.ui.theme.WtmTheme
import rikka.shizuku.Shizuku
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private var pendingStudioSlotIndex: Int = -1
    private var hasOverlayPermission by mutableStateOf(false)

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    private val shizukuPermissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == ShizukuStorageProvider.SHIZUKU_PERMISSION_REQUEST_CODE) {
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                viewModel.refreshStorageAndGameDir()
            }
        }
    }

    private val shizukuBinderReceivedListener = Shizuku.OnBinderReceivedListener {
        viewModel.refreshStorageAndGameDir()
    }

    private val shizukuBinderDeadListener = Shizuku.OnBinderDeadListener {
        viewModel.refreshStorageAndGameDir()
    }

    // File pickers
    private val importZipLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.smartImportZip(it) }
    }

    private val importBanksLauncher = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importBankFiles(uris, "导入 Bank 语音包")
        }
    }

    private val importFolderLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { viewModel.importFolderPack(it) }
    }

    private val pcZipLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.inspectPcZip(it) }
    }

    private val pcFolderLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { viewModel.inspectPcFolder(it) }
    }

    private val studioLocalBankLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.openLocalBankUriInStudio(it) }
    }

    private val studioSlotAudioLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val slot = pendingStudioSlotIndex
        pendingStudioSlotIndex = -1
        if (uri != null && slot >= 0) {
            viewModel.replaceStudioSlot(slot, uri)
        }
    }

    private val studioBatchFolderLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { viewModel.batchReplaceStudioFromFolder(it) }
    }

    private val safTreeLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        res.data?.data?.let { treeUri ->
            viewModel.onSafTreeGranted(treeUri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
        Shizuku.addBinderReceivedListenerSticky(shizukuBinderReceivedListener)
        Shizuku.addBinderDeadListener(shizukuBinderDeadListener)
        hasOverlayPermission = Settings.canDrawOverlays(this)

        setContent {
            WtmTheme {
                val config by viewModel.config.collectAsStateWithLifecycle()
                val storageOverview by viewModel.storageOverview.collectAsStateWithLifecycle()
                val packs by viewModel.packs.collectAsStateWithLifecycle()
                val backupManifest by viewModel.backupManifest.collectAsStateWithLifecycle()
                val hotSwapStatus by viewModel.hotSwapStatus.collectAsStateWithLifecycle()
                val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
                val workshopSubTab by viewModel.workshopSubTab.collectAsStateWithLifecycle()
                val pendingSmartZip by viewModel.pendingSmartZip.collectAsStateWithLifecycle()
                val gameFiles by viewModel.gameFiles.collectAsStateWithLifecycle()
                val isScanning by viewModel.isScanningGameDir.collectAsStateWithLifecycle()
                val pcSession by viewModel.pcSession.collectAsStateWithLifecycle()
                val studioState by viewModel.studioState.collectAsStateWithLifecycle()
                val busyTask by viewModel.busyTask.collectAsStateWithLifecycle()

                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(Unit) {
                    viewModel.snackbarEvents.collect { msg ->
                        snackbarHostState.showSnackbar(msg)
                    }
                }

                LaunchedEffect(Unit) {
                    viewModel.shareFileEvent.collect { (file, mime) ->
                        shareLocalFile(file, mime)
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    ObsidianAmbientBackground()

                    Scaffold(
                        containerColor = Color.Transparent,
                        topBar = {
                            ObsidianTopBar(
                                storageOverview = storageOverview,
                                onStatusClick = { viewModel.selectTab(AppTab.SETTINGS) }
                            )
                        },
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            ObsidianBottomBar(
                                selectedTab = selectedTab,
                                onSelectTab = { viewModel.selectTab(it) }
                            )
                        }
                    ) { innerPadding ->
                        Box(modifier = Modifier.padding(innerPadding)) {
                            when (selectedTab) {
                                AppTab.HOME -> PacksScreen(
                                    config = config,
                                    storageOverview = storageOverview,
                                    packs = packs,
                                    backupManifest = backupManifest,
                                    hotSwapStatus = hotSwapStatus,
                                    hasOverlayPermission = hasOverlayPermission,
                                    pendingSmartZip = pendingSmartZip,
                                    onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                    onRequestOverlayPermission = { openOverlayPermissionSettings() },
                                    onSelectPack = { viewModel.selectVoicePack(it) },
                                    onImportZip = { importZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) },
                                    onImportBanks = { importBanksLauncher.launch(arrayOf("*/*")) },
                                    onImportFolder = { importFolderLauncher.launch(null) },
                                    onAcceptSmartZipAsPc = { viewModel.acceptSmartZipAsPcAdapter() },
                                    onAcceptSmartZipAsMobile = { viewModel.acceptSmartZipAsMobilePack() },
                                    onDismissSmartZip = { viewModel.dismissSmartZipPrompt() },
                                    onApplyPack = { viewModel.applyVoicePack(it) },
                                    onStartHotSwap = { packId, launchGame ->
                                        ensureNotificationPermission()
                                        viewModel.startSafeLaunchHotSwap(packId, launchGame)
                                    },
                                    onStopHotSwap = { viewModel.stopHotSwapSession() },
                                    onRestoreOriginal = { viewModel.restoreOriginalVoice() },
                                    onUpdatePackMeta = { id, n, a, v, d -> viewModel.updatePackMeta(id, n, a, v, d) },
                                    onDeletePack = { viewModel.deletePack(it) },
                                    onExportPack = { viewModel.exportPackZip(it) },
                                    onOpenPackFileInStudio = { id, rel -> viewModel.openPackFileInStudio(id, rel) }
                                )

                                AppTab.WORKSHOP -> Column(modifier = Modifier.fillMaxSize()) {
                                    ObsidianSegmentedBar(
                                        items = WorkshopSubTab.entries,
                                        selected = workshopSubTab,
                                        labelOf = { it.label },
                                        onSelect = { viewModel.selectWorkshopSubTab(it) },
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                    )
                                    Box(modifier = Modifier.weight(1f)) {
                                        when (workshopSubTab) {
                                            WorkshopSubTab.PC_ADAPTER -> PcAdapterScreen(
                                                session = pcSession,
                                                onPickPcZip = { pcZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) },
                                                onPickPcFolder = { pcFolderLauncher.launch(null) },
                                                onChangeLanguageTarget = { viewModel.changePcLanguageTarget(it) },
                                                onToggleEnabled = { id, en -> viewModel.togglePcMappingEnabled(id, en) },
                                                onUpdateTargetPath = { id, path -> viewModel.updatePcMappingTarget(id, path) },
                                                onClearSession = { viewModel.clearPcSession() },
                                                onBuildPack = { name, author -> viewModel.buildAdaptedMobilePack(name, author) }
                                            )

                                            WorkshopSubTab.STUDIO -> VoiceStudioScreen(
                                                studioState = studioState,
                                                gameFiles = gameFiles,
                                                onPickLocalBank = { studioLocalBankLauncher.launch(arrayOf("*/*")) },
                                                onOpenGameBank = { viewModel.openGameFileInStudio(it) },
                                                onSelectBlock = { viewModel.selectStudioBlock(it) },
                                                onSetOutputMode = { viewModel.setStudioOutputMode(it) },
                                                onSearchChange = { viewModel.setStudioSearchQuery(it) },
                                                onPlayOrStopSlot = { viewModel.togglePlayStudioSlot(it) },
                                                onReplaceSlotRequest = { slotIdx ->
                                                    pendingStudioSlotIndex = slotIdx
                                                    studioSlotAudioLauncher.launch(arrayOf("audio/*", "*/*"))
                                                },
                                                onRemoveSlotReplacement = { viewModel.removeStudioSlotReplacement(it) },
                                                onExportSlotWav = { viewModel.exportStudioSlotWav(it) },
                                                onBatchReplaceFolder = { studioBatchFolderLauncher.launch(null) },
                                                onClearReplacements = { viewModel.clearStudioReplacements() },
                                                onCloseBank = { viewModel.closeStudioBank() },
                                                onRepackAndSave = { name, target -> viewModel.repackStudioAndSaveToPacks(name, target) }
                                            )
                                        }
                                    }
                                }

                                AppTab.FILES -> GameFilesScreen(
                                    config = config,
                                    storageOverview = storageOverview,
                                    gameFiles = gameFiles,
                                    isScanning = isScanning,
                                    onRefresh = { viewModel.refreshStorageAndGameDir() },
                                    onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                    onOpenInStudio = { viewModel.openGameFileInStudio(it) },
                                    onExportFile = { viewModel.exportGameFile(it) }
                                )

                                AppTab.SETTINGS -> SettingsScreen(
                                    config = config,
                                    storageOverview = storageOverview,
                                    backupManifest = backupManifest,
                                    hasOverlayPermission = hasOverlayPermission,
                                    onRefreshAll = { viewModel.refreshStorageAndGameDir() },
                                    onSelectAccessMode = { viewModel.setPreferredAccessMode(it) },
                                    onRequestRoot = { viewModel.requestRootAccess() },
                                    onRequestShizuku = { viewModel.requestShizukuPermission() },
                                    onRequestSaf = { launchSafSoundDirPicker(config.packageName, config.soundSubPath) },
                                    onRequestOverlayPermission = { openOverlayPermissionSettings() },
                                    onToggleFloatingOverlay = { viewModel.setEnableFloatingOverlay(it) },
                                    onToggleAutoRestoreBeforeLaunch = { viewModel.setAutoRestoreBeforeLaunch(it) },
                                    onToggleAutoRestoreOnExit = { viewModel.setAutoRestoreOnGameExit(it) },
                                    onSaveGamePath = { pkg, sub, ov -> viewModel.updateGamePathConfig(pkg, sub, ov) },
                                    onResetGamePath = { viewModel.resetGamePathToDefault() },
                                    onToggleAutoBackup = { viewModel.setAutoBackup(it) },
                                    onClearBackupVault = { viewModel.clearBackupVault() }
                                )
                            }
                        }
                    }
                }

                busyTask?.let { task ->
                    BusyOverlayDialog(task = task)
                }
            }
        }
    }

    private fun launchSafSoundDirPicker(packageName: String, soundSubPath: String) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
            )
            val cleanSub = soundSubPath.trim('/')
            val docId = "primary:Android/data/$packageName/$cleanSub"
            val initialUri = Uri.parse(
                "content://com.android.externalstorage.documents/document/${Uri.encode(docId)}"
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialUri)
            }
        }
        safTreeLauncher.launch(intent)
    }

    private fun shareLocalFile(file: File, mimeType: String) {
        runCatching {
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "分享 / 保存 ${file.name}"))
        }
    }

    override fun onResume() {
        super.onResume()
        hasOverlayPermission = Settings.canDrawOverlays(this)
    }

    private fun openOverlayPermissionSettings() {
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }
    }

    private fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
        Shizuku.removeBinderReceivedListener(shizukuBinderReceivedListener)
        Shizuku.removeBinderDeadListener(shizukuBinderDeadListener)
    }
}

@Composable
private fun ObsidianTopBar(
    storageOverview: StorageOverview,
    onStatusClick: () -> Unit
) {
    val statusColor = if (storageOverview.isReady) WtmColors.SignalGreen else WtmColors.AlertCrimson
    val statusText = storageOverview.activeProviderMode?.shortLabel ?: "未授权"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "WTMVoiceTool",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
                color = WtmColors.TextPrimary
            )
            Text(
                text = "v${BuildConfig.VERSION_NAME}",
                fontSize = 11.sp,
                color = WtmColors.TextMuted
            )
        }

        Row(
            modifier = Modifier
                .clip(ObsidianShapes.Pill)
                .background(statusColor.copy(alpha = 0.13f))
                .border(0.75.dp, statusColor.copy(alpha = 0.3f), ObsidianShapes.Pill)
                .clickable(onClick = onStatusClick)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PulsingStatusDot(color = statusColor, isPulsing = storageOverview.isReady)
            Text(
                text = statusText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = statusColor
            )
        }
    }
}

private data class NavTabSpec(
    val tab: AppTab,
    val icon: ImageVector
)

@Composable
private fun ObsidianBottomBar(
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit
) {
    val tabs = remember {
        listOf(
            NavTabSpec(AppTab.HOME, Icons.Rounded.Headphones),
            NavTabSpec(AppTab.WORKSHOP, Icons.Rounded.AutoFixHigh),
            NavTabSpec(AppTab.FILES, Icons.Rounded.FolderOpen),
            NavTabSpec(AppTab.SETTINGS, Icons.Rounded.Settings)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(WtmColors.SurfaceDark.copy(alpha = 0.96f))
            .navigationBarsPadding()
    ) {
        HorizontalDivider(color = WtmColors.BorderSubtle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { spec ->
                val selected = selectedTab == spec.tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(ObsidianShapes.Pill)
                        .background(if (selected) WtmColors.SurfaceHighlight else Color.Transparent)
                        .clickable { onSelectTab(spec.tab) },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = spec.icon,
                            contentDescription = spec.tab.label,
                            tint = if (selected) WtmColors.TechYellow else WtmColors.TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = spec.tab.label,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) WtmColors.TextPrimary else WtmColors.TextSecondary
                        )
                    }
                }
            }
        }
    }
}
