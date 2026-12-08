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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wtmt.voicechanger.storage.ShizukuStorageProvider
import com.wtmt.voicechanger.ui.AppTab
import com.wtmt.voicechanger.ui.MainViewModel
import com.wtmt.voicechanger.ui.components.BusyOverlayDialog
import com.wtmt.voicechanger.ui.screens.PacksScreen
import com.wtmt.voicechanger.ui.screens.PcAdapterScreen
import com.wtmt.voicechanger.ui.screens.SettingsAndFilesScreen
import com.wtmt.voicechanger.ui.screens.VoiceStudioScreen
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
        uri?.let { viewModel.importZipPack(it) }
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

    @OptIn(ExperimentalMaterial3Api::class)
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

                Scaffold(
                    containerColor = WtmColors.BgDark,
                    topBar = {
                        TopAppBar(
                            title = {
                                Text(
                                    text = "战雷手游语音盒 · WTM",
                                    fontWeight = FontWeight.Bold,
                                    color = WtmColors.TextPrimary
                                )
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = WtmColors.SurfaceDark
                            )
                        )
                    },
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar(containerColor = WtmColors.SurfaceDark) {
                            NavigationBarItem(
                                selected = selectedTab == AppTab.PACKS,
                                onClick = { viewModel.selectTab(AppTab.PACKS) },
                                icon = { Icon(Icons.Rounded.Headphones, contentDescription = null) },
                                label = { Text(AppTab.PACKS.label) }
                            )
                            NavigationBarItem(
                                selected = selectedTab == AppTab.PC_ADAPTER,
                                onClick = { viewModel.selectTab(AppTab.PC_ADAPTER) },
                                icon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null) },
                                label = { Text(AppTab.PC_ADAPTER.label) }
                            )
                            NavigationBarItem(
                                selected = selectedTab == AppTab.STUDIO,
                                onClick = { viewModel.selectTab(AppTab.STUDIO) },
                                icon = { Icon(Icons.Rounded.GraphicEq, contentDescription = null) },
                                label = { Text(AppTab.STUDIO.label) }
                            )
                            NavigationBarItem(
                                selected = selectedTab == AppTab.SETTINGS,
                                onClick = { viewModel.selectTab(AppTab.SETTINGS) },
                                icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                                label = { Text(AppTab.SETTINGS.label) }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
                        when (selectedTab) {
                            AppTab.PACKS -> PacksScreen(
                                config = config,
                                storageOverview = storageOverview,
                                packs = packs,
                                backupManifest = backupManifest,
                                hotSwapStatus = hotSwapStatus,
                                hasOverlayPermission = hasOverlayPermission,
                                gameFileCount = gameFiles.size,
                                onRefreshStatus = { viewModel.refreshStorageAndGameDir() },
                                onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                onRequestOverlayPermission = { openOverlayPermissionSettings() },
                                onImportZip = { importZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) },
                                onImportBanks = { importBanksLauncher.launch(arrayOf("*/*")) },
                                onImportFolder = { importFolderLauncher.launch(null) },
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

                            AppTab.PC_ADAPTER -> PcAdapterScreen(
                                session = pcSession,
                                onPickPcZip = { pcZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) },
                                onPickPcFolder = { pcFolderLauncher.launch(null) },
                                onChangeLanguageTarget = { viewModel.changePcLanguageTarget(it) },
                                onToggleEnabled = { id, en -> viewModel.togglePcMappingEnabled(id, en) },
                                onUpdateTargetPath = { id, path -> viewModel.updatePcMappingTarget(id, path) },
                                onClearSession = { viewModel.clearPcSession() },
                                onBuildPack = { name, author -> viewModel.buildAdaptedMobilePack(name, author) }
                            )

                            AppTab.STUDIO -> VoiceStudioScreen(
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

                            AppTab.SETTINGS -> SettingsAndFilesScreen(
                                config = config,
                                storageOverview = storageOverview,
                                backupManifest = backupManifest,
                                hasOverlayPermission = hasOverlayPermission,
                                gameFiles = gameFiles,
                                isScanning = isScanning,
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
                                onClearBackupVault = { viewModel.clearBackupVault() },
                                onOpenGameFileInStudio = { viewModel.openGameFileInStudio(it) },
                                onExportGameFile = { viewModel.exportGameFile(it) }
                            )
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
