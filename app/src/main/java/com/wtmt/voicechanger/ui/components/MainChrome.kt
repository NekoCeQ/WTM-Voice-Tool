package com.wtmt.voicechanger.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wtmt.voicechanger.BuildConfig
import com.wtmt.voicechanger.data.AppConfig
import com.wtmt.voicechanger.storage.ShizukuStorageProvider
import com.wtmt.voicechanger.storage.StorageOverview
import com.wtmt.voicechanger.ui.AppTab
import com.wtmt.voicechanger.ui.MainViewModel
import com.wtmt.voicechanger.ui.WorkshopSubTab
import com.wtmt.voicechanger.ui.screens.AboutSubScreen
import com.wtmt.voicechanger.ui.screens.GameFilesScreen
import com.wtmt.voicechanger.ui.screens.PacksScreen
import com.wtmt.voicechanger.ui.screens.PcAdapterScreen
import com.wtmt.voicechanger.ui.screens.SettingsScreen
import com.wtmt.voicechanger.ui.screens.VoiceStudioScreen
import com.wtmt.voicechanger.ui.screens.WtLiveScreen
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import com.wtmt.voicechanger.ui.theme.WtmTheme
import com.wtmt.voicechanger.ui.theme.resolveIsLightTheme
import com.wtmt.voicechanger.update.AppReleaseInfo
import com.wtmt.voicechanger.update.UpdateChecker
import com.wtmt.voicechanger.util.AppIntegrityReport
import com.wtmt.voicechanger.util.AppIntegrityVerifier
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import rikka.shizuku.Shizuku
import java.io.File

@Composable
internal fun SharedScrollAwayTopBar(
    selectedTab: AppTab,
    storageOverview: StorageOverview,
    onHelpClick: () -> Unit,
    onStatusClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val barTitle = when (selectedTab) {
        AppTab.HOME -> "WTMVoiceTool"
        AppTab.WORKSHOP -> "工坊"
        AppTab.FILES -> "游戏文件"
        AppTab.SETTINGS -> "设置"
    }
    val statusColor = if (storageOverview.isReady) WtmColors.SignalGreen else WtmColors.AlertCrimson
    val statusText = if (storageOverview.isReady) {
        storageOverview.selectedMode.shortLabel
    } else {
        "${storageOverview.selectedMode.shortLabel} 不可用"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimatedContent(
            targetState = barTitle,
            modifier = Modifier.weight(1f),
            transitionSpec = {
                (fadeIn(tween(200)) + slideInVertically(tween(200)) { it / 3 }) togetherWith
                    (fadeOut(tween(140)) + slideOutVertically(tween(140)) { -it / 3 })
            },
            label = "shared_top_bar_title"
        ) { title ->
            Text(
                text = title,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = WtmColors.TextPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .spotlightTarget(SpotlightTarget.TOP_HELP_BUTTON)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (WtmColors.IsLight) WtmColors.SurfaceElevated else WtmColors.SurfaceElevated.copy(alpha = 0.72f))
                    .border(0.75.dp, WtmColors.BorderGlass, CircleShape)
                    .clickable(onClick = onHelpClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.HelpOutline,
                    contentDescription = "使用指引",
                    tint = WtmColors.TextPrimary.copy(alpha = 0.85f),
                    modifier = Modifier.size(17.dp)
                )
            }

            Row(
                modifier = Modifier
                    .spotlightTarget(SpotlightTarget.TOP_PERMISSION_STATUS)
                    .height(32.dp)
                    .clip(ObsidianShapes.Pill)
                    .background(statusColor.copy(alpha = if (WtmColors.IsLight) 0.12f else 0.16f))
                    .clickable(onClick = onStatusClick)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Text(
                    text = statusText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private data class NavTabSpec(
    val tab: AppTab,
    val icon: ImageVector
)

@Composable
internal fun LiquidBottomNavigation(
    hazeState: HazeState,
    liquidEnabled: Boolean,
    floatingEnabled: Boolean,
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = remember {
        listOf(
            NavTabSpec(AppTab.HOME, Icons.Rounded.Headphones),
            NavTabSpec(AppTab.WORKSHOP, Icons.Rounded.AutoFixHigh),
            NavTabSpec(AppTab.FILES, Icons.Rounded.FolderOpen),
            NavTabSpec(AppTab.SETTINGS, Icons.Rounded.Settings)
        )
    }
    val selectedIndex = tabs.indexOfFirst { it.tab == selectedTab }.coerceAtLeast(0)

    if (floatingEnabled) {
        val floatingHazeStyle = remember(WtmColors.BgDark, WtmColors.BottomBarHazeTint) {
            HazeStyle(
                backgroundColor = WtmColors.BgDark,
                tint = HazeTint(WtmColors.BottomBarHazeTint),
                blurRadius = 16.dp,
                noiseFactor = 0f
            )
        }
        val dockBlurMod = if (liquidEnabled) {
            Modifier.hazeEffect(
                state = hazeState,
                style = floatingHazeStyle
            )
        } else {
            Modifier.background(WtmColors.SurfaceElevated.copy(alpha = 0.96f))
        }

        Box(
            modifier = modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 10.dp)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(66.dp)
                    .shadow(
                        elevation = if (WtmColors.IsLight) 10.dp else 18.dp,
                        shape = ObsidianShapes.Pill,
                        ambientColor = (if (WtmColors.IsLight) Color(0xFF3D3529) else Color(0xFF0F172A)).copy(alpha = if (WtmColors.IsLight) 0.14f else 1f),
                        spotColor = (if (WtmColors.IsLight) Color(0xFF3D3529) else Color(0xFF0F172A)).copy(alpha = if (WtmColors.IsLight) 0.18f else 1f)
                    )
                    .clip(ObsidianShapes.Pill)
                    .then(dockBlurMod)
                    .border(
                        width = 0.75.dp,
                        color = WtmColors.BorderGlass,
                        shape = ObsidianShapes.Pill
                    )
                    .padding(5.dp)
            ) {
                val tabWidth = maxWidth / tabs.size
                val indicatorIndexState = animateFloatAsState(
                    targetValue = selectedIndex.toFloat(),
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "floating_dock_indicator"
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(ObsidianShapes.Pill)
                ) {
                    // Sliding clean pill indicator clamped inside outer track
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                translationX = indicatorIndexState.value.coerceIn(0f, (tabs.size - 1).toFloat()) * size.width
                            }
                            .width(tabWidth)
                            .fillMaxHeight()
                            .clip(ObsidianShapes.Pill)
                            .background(
                                if (WtmColors.IsLight) {
                                    WtmColors.TechYellow.copy(alpha = 0.14f)
                                } else {
                                    Color.White.copy(alpha = 0.12f)
                                }
                            )
                            .border(
                                width = 0.5.dp,
                                color = WtmColors.BorderGlass,
                                shape = ObsidianShapes.Pill
                            )
                    )

                    Row(modifier = Modifier.fillMaxSize()) {
                        tabs.forEach { spec ->
                            val isSelected = spec.tab == selectedTab
                            val interaction = remember { MutableInteractionSource() }
                            val iconScaleState = animateFloatAsState(
                                targetValue = if (isSelected) 1.06f else 1.0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "dock_icon_scale"
                            )
                            val iconTint by animateColorAsState(
                                targetValue = if (isSelected) WtmColors.TechYellow else WtmColors.TextSecondary,
                                animationSpec = tween(durationMillis = 180),
                                label = "dock_icon_tint"
                            )
                            val labelColor by animateColorAsState(
                                targetValue = if (isSelected) WtmColors.TechYellow else WtmColors.TextSecondary,
                                animationSpec = tween(durationMillis = 180),
                                label = "dock_label_color"
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = null
                                    ) { onSelectTab(spec.tab) },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
                                ) {
                                    Icon(
                                        imageVector = spec.icon,
                                        contentDescription = spec.tab.label,
                                        tint = iconTint,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .graphicsLayer {
                                                val s = iconScaleState.value
                                                scaleX = s
                                                scaleY = s
                                            }
                                    )
                                    Text(
                                        text = spec.tab.label,
                                        maxLines = 1,
                                        textAlign = TextAlign.Center,
                                        style = TextStyle(
                                            fontSize = 10.5.sp,
                                            lineHeight = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = labelColor,
                                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        // Classic docked full-width bar
        val dockedHazeStyle = remember(WtmColors.BgDark, WtmColors.DockedBarHazeTint) {
            HazeStyle(
                backgroundColor = WtmColors.BgDark,
                tint = HazeTint(WtmColors.DockedBarHazeTint),
                blurRadius = 16.dp,
                noiseFactor = 0f
            )
        }
        val dockedBg = if (liquidEnabled) {
            Modifier.hazeEffect(
                state = hazeState,
                style = dockedHazeStyle
            )
        } else {
            Modifier.background(WtmColors.SurfaceDark)
        }

        Column(
            modifier = modifier
                .fillMaxWidth()
                .then(dockedBg)
                .navigationBarsPadding()
        ) {
            HorizontalDivider(thickness = 0.5.dp, color = WtmColors.BorderSubtle)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { spec ->
                    val isSelected = spec.tab == selectedTab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(ObsidianShapes.Pill)
                            .background(
                                if (isSelected) {
                                    if (WtmColors.IsLight) WtmColors.TechYellow.copy(alpha = 0.14f)
                                    else Color.White.copy(alpha = 0.12f)
                                } else {
                                    Color.Transparent
                                }
                            )
                            .then(
                                if (isSelected) {
                                    Modifier.border(0.5.dp, WtmColors.BorderSubtle, ObsidianShapes.Pill)
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { onSelectTab(spec.tab) },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
                        ) {
                            Icon(
                                imageVector = spec.icon,
                                contentDescription = spec.tab.label,
                                tint = if (isSelected) WtmColors.TechYellow else WtmColors.TextSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = spec.tab.label,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                style = TextStyle(
                                    fontSize = 11.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) WtmColors.TechYellow else WtmColors.TextSecondary,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun UpdateAvailableBottomSheet(
    release: AppReleaseInfo,
    onDismiss: () -> Unit,
    onDownloadApk: (String) -> Unit,
    onOpenReleasePage: (String) -> Unit
) {
    val downloadUrl = release.apkDownloadUrl ?: release.htmlUrl
    val sizeSuffix = if (release.apkSizeBytes > 0L) " (${formatFileSize(release.apkSizeBytes)})" else ""

    NonDraggableBottomSheetDialog(
        onDismissRequest = onDismiss,
        heightFraction = 0.78f
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SheetHeader(
                title = "发现新版本",
                subtitle = "v${BuildConfig.VERSION_NAME} -> v${release.versionName}" +
                    if (release.publishedAt.isNotBlank()) " · ${release.publishedAt}" else "",
                trailing = {
                    StatusPill(text = release.tagName, color = WtmColors.TechYellow)
                },
                onClose = onDismiss
            )

            GlassCard(
                containerColor = sheetInnerCardColor(),
                shape = ObsidianShapes.CardMedium,
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = release.releaseTitle,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WtmColors.TextPrimary
                    )
                    Text(
                        text = release.releaseNotes,
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp,
                        color = WtmColors.TextSecondary
                    )
                }
            }

            ObsidianGradientButton(
                text = if (release.apkDownloadUrl != null) "下载新版 APK$sizeSuffix" else "前往下载新版本",
                icon = Icons.Rounded.Download,
                onClick = { onDownloadApk(downloadUrl) },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onOpenReleasePage(release.htmlUrl) },
                    modifier = Modifier.weight(1f),
                    shape = ObsidianShapes.ButtonCompact
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("GitHub 发布页", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = onDismiss) {
                    Text("暂不更新", fontSize = 12.5.sp, color = WtmColors.TextSecondary)
                }
            }
        }
    }
}
