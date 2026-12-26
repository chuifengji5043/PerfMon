package com.perfmon.monitor.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.perfmon.monitor.BuildConfig
import com.perfmon.monitor.data.AppLanguage
import com.perfmon.monitor.data.RootAccessState
import com.perfmon.monitor.data.RootMode
import com.perfmon.monitor.data.SettingsStore
import com.perfmon.monitor.data.ThemeMode
import com.perfmon.monitor.ui.components.ActionChip
import com.perfmon.monitor.ui.components.BrandMark
import com.perfmon.monitor.ui.components.IconBadge
import com.perfmon.monitor.ui.components.LivePill
import com.perfmon.monitor.ui.components.RoundIconButton
import com.perfmon.monitor.ui.screens.BatteryScreen
import com.perfmon.monitor.ui.screens.CpuScreen
import com.perfmon.monitor.ui.screens.DeviceScreen
import com.perfmon.monitor.ui.screens.MemoryScreen
import com.perfmon.monitor.ui.screens.NetworkScreen
import com.perfmon.monitor.ui.screens.OverviewScreen
import com.perfmon.monitor.ui.screens.ProcessScreen
import com.perfmon.monitor.ui.screens.StorageScreen
import com.perfmon.monitor.ui.theme.LocalPerfColors
import com.perfmon.monitor.ui.theme.PerfMonTheme
import kotlin.math.roundToInt

/** Callbacks passed from the stateful app host to the stateless UI shell. */
data class PerfMonActions(
    val onTogglePause: () -> Unit = {},
    val onSelectInterval: (Long) -> Unit = {},
    val onSelectTheme: (ThemeMode) -> Unit = {},
    val onSelectLanguage: (AppLanguage) -> Unit = {},
    val onSelectRootMode: (RootMode) -> Unit = {},
    val onRequestRoot: () -> Unit = {},
    val onRetrySampling: () -> Unit = {},
)

@Composable
fun PerfMonApp(viewModel: PerfMonViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actions = remember(viewModel) {
        PerfMonActions(
            onTogglePause = viewModel::togglePause,
            onSelectInterval = viewModel::setInterval,
            onSelectTheme = viewModel::setThemeMode,
            onSelectLanguage = viewModel::setLanguage,
            onSelectRootMode = viewModel::setRootMode,
            onRequestRoot = viewModel::requestRootAccess,
            onRetrySampling = viewModel::retrySampling,
        )
    }
    PerfMonTheme(themeMode = state.themeMode) {
        PerfMonContent(state = state, actions = actions)
    }
}

/**
 * Stateless app shell shared by the production app and deterministic Compose
 * render tests. The theme wrapper is applied by [PerfMonApp] (or a test host);
 * the language provider lives here so switching languages recomposes instantly.
 */
@Composable
fun PerfMonContent(
    state: MonitorUiState,
    actions: PerfMonActions = PerfMonActions(),
    modifier: Modifier = Modifier,
) {
    val contentLanguage = resolveContentLanguage(state.language)
    CompositionLocalProvider(LocalContentLanguage provides contentLanguage) {
        var selectedTabName by rememberSaveable { mutableStateOf(MonitorTab.OVERVIEW.name) }
        var aboutOpen by rememberSaveable { mutableStateOf(false) }
        val rootGranted = state.rootStatus.state == RootAccessState.GRANTED
        val requestedTab = MonitorTab.entries.firstOrNull { it.name == selectedTabName }
            ?: MonitorTab.OVERVIEW
        val selectedTab = if (requestedTab == MonitorTab.PROCESS && !rootGranted) {
            MonitorTab.OVERVIEW
        } else {
            requestedTab
        }
        LaunchedEffect(selectedTab) {
            if (selectedTabName != selectedTab.name) selectedTabName = selectedTab.name
        }
        val tabs = remember(rootGranted) { visibleTabs(rootGranted) }
        val colors = LocalPerfColors.current

        Box(
            modifier = modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(colors.backgroundTop, colors.backgroundBottom),
                    ),
                ),
        ) {
            BackgroundGlow(modifier = Modifier.matchParentSize())

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                val useSideRail = maxWidth >= 800.dp && maxHeight >= 520.dp
                val horizontalPadding = if (useSideRail) 24.dp else 16.dp
                Column(modifier = Modifier.fillMaxSize()) {
                    PerfTopBar(
                        state = state,
                        actions = actions,
                        horizontalPadding = horizontalPadding,
                        onOpenAbout = { aboutOpen = true },
                    )
                    if (useSideRail) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        ) {
                            SideNavigation(
                                tabs = tabs,
                                selectedTab = selectedTab,
                                onSelect = { selectedTabName = it.name },
                            )
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(colors.border.copy(alpha = 0.45f)),
                            )
                            ContentHost(
                                selectedTab = selectedTab,
                                state = state,
                                actions = actions,
                                wide = true,
                                onOpenTab = { selectedTabName = it.name },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                        }
                    } else {
                        CompactNavigation(
                            tabs = tabs,
                            selectedTab = selectedTab,
                            onSelect = { selectedTabName = it.name },
                        )
                        ContentHost(
                            selectedTab = selectedTab,
                            state = state,
                            actions = actions,
                            wide = false,
                            onOpenTab = { selectedTabName = it.name },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        )
                    }
                }
            }

            if (aboutOpen) {
                AboutDialog(onDismiss = { aboutOpen = false })
            }
        }
    }
}

@Composable
private fun BackgroundGlow(modifier: Modifier = Modifier) {
    val colors = LocalPerfColors.current
    Canvas(modifier = modifier) {
        val primaryAlpha = if (colors.isDark) 0.42f else 0.5f
        val secondaryAlpha = if (colors.isDark) 0.33f else 0.38f
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    colors.glowPrimary.copy(alpha = primaryAlpha),
                    colors.glowPrimary.copy(alpha = 0f),
                ),
                center = Offset(size.width * 0.92f, size.height * 0.02f),
                radius = size.width * 0.9f,
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    colors.glowSecondary.copy(alpha = secondaryAlpha),
                    colors.glowSecondary.copy(alpha = 0f),
                ),
                center = Offset(size.width * 0.02f, size.height * 0.72f),
                radius = size.width * 0.85f,
            ),
        )
    }
}

@Composable
private fun PerfTopBar(
    state: MonitorUiState,
    actions: PerfMonActions,
    horizontalPadding: Dp,
    onOpenAbout: () -> Unit,
) {
    val colors = LocalPerfColors.current
    var settingsOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BrandMark(modifier = Modifier.size(38.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "PerfMon",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    lineHeight = 22.sp,
                    letterSpacing = (-0.2).sp,
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = tr("性能监视器", "Performance monitor"),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    letterSpacing = 0.5.sp,
                ),
                color = colors.textTertiary,
                maxLines = 1,
            )
        }
        LivePill(sampling = state.sampling, paused = state.userPaused)
        Spacer(modifier = Modifier.width(6.dp))
        RoundIconButton(
            icon = if (state.userPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
            contentDescription = if (state.userPaused) {
                tr("继续采样", "Resume sampling")
            } else {
                tr("暂停采样", "Pause sampling")
            },
            onClick = actions.onTogglePause,
            modifier = Modifier.testTag("pause_button"),
            tint = if (state.userPaused) colors.primary else colors.textSecondary,
        )
        Spacer(modifier = Modifier.width(6.dp))
        RoundIconButton(
            icon = Icons.Rounded.Tune,
            contentDescription = tr("打开设置", "Open settings"),
            onClick = { settingsOpen = true },
            modifier = Modifier.testTag("settings_button"),
        )
        if (settingsOpen) {
            SettingsDialog(
                state = state,
                actions = actions,
                onDismiss = { settingsOpen = false },
                onOpenAbout = {
                    settingsOpen = false
                    onOpenAbout()
                },
            )
        }
    }
}

@Composable
private fun SettingsDialog(
    state: MonitorUiState,
    actions: PerfMonActions,
    onDismiss: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val colors = LocalPerfColors.current
    val rootStatus = state.rootStatus
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceElevated,
        shape = RoundedCornerShape(28.dp),
        icon = {
            IconBadge(
                icon = Icons.Rounded.Tune,
                tint = colors.primary,
                size = 44.dp,
                iconSize = 22.dp,
            )
        },
        title = {
            Text(
                text = tr("设置", "Settings"),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                SettingsSectionLabel(tr("采样间隔", "Sample interval"))
                listOf(500L, 1_000L, 2_000L).forEach { option ->
                    SettingsChoice(
                        label = tr("${intervalLabel(option)} / 次", "Every ${intervalLabel(option)}"),
                        selected = state.intervalMs == option,
                        onClick = { actions.onSelectInterval(option) },
                        modifier = Modifier.testTag("interval_$option"),
                    )
                }

                SettingsDivider()
                SettingsSectionLabel(tr("外观", "Appearance"))
                listOf(
                    ThemeMode.SYSTEM to tr("跟随系统", "System default"),
                    ThemeMode.LIGHT to tr("浅色", "Light"),
                    ThemeMode.DARK to tr("深色", "Dark"),
                ).forEach { (mode, label) ->
                    SettingsChoice(
                        label = label,
                        selected = state.themeMode == mode,
                        onClick = { actions.onSelectTheme(mode) },
                        modifier = Modifier.testTag("theme_${mode.name}"),
                    )
                }

                SettingsDivider()
                SettingsSectionLabel(tr("语言", "Language"))
                listOf(
                    AppLanguage.SYSTEM to tr("跟随系统", "System default"),
                    AppLanguage.CHINESE to "简体中文",
                    AppLanguage.ENGLISH to "English",
                ).forEach { (language, label) ->
                    SettingsChoice(
                        label = label,
                        selected = state.language == language,
                        onClick = { actions.onSelectLanguage(language) },
                        modifier = Modifier.testTag("language_${language.name}"),
                    )
                }

                SettingsDivider()
                SettingsSectionLabel(tr("Root 增强", "Root enhancements"))
                SettingsChoice(
                    label = tr(
                        "自动（检测到 su 时请求授权）",
                        "Automatic (request when su exists)",
                    ),
                    selected = state.rootMode == RootMode.AUTOMATIC,
                    onClick = { actions.onSelectRootMode(RootMode.AUTOMATIC) },
                    modifier = Modifier.testTag("root_AUTOMATIC"),
                )
                SettingsChoice(
                    label = tr("关闭（仅无特权信息）", "Off (unprivileged data only)"),
                    selected = state.rootMode == RootMode.DISABLED,
                    onClick = { actions.onSelectRootMode(RootMode.DISABLED) },
                    modifier = Modifier.testTag("root_DISABLED"),
                )
                RootStatusSummary(
                    state = state,
                    actions = actions,
                    showAction = true,
                )

                SettingsDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_about")
                        .clickable(onClick = onOpenAbout)
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = colors.textSecondary,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = tr("关于 PerfMon", "About PerfMon"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = colors.textTertiary,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("settings_done"),
            ) {
                Text(
                    text = tr("完成", "Done"),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                )
            }
        },
    )
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
        style = MaterialTheme.typography.labelMedium,
        color = LocalPerfColors.current.textTertiary,
    )
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 6.dp),
        color = LocalPerfColors.current.border.copy(alpha = 0.6f),
    )
}

@Composable
private fun SettingsChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalPerfColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = colors.primary,
                unselectedColor = colors.textTertiary,
            ),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
        )
    }
}

/**
 * Compact root summary shared by the settings dialog and device page.
 * Shows the actual permission state and only offers actions that make sense.
 */
@Composable
fun RootStatusSummary(
    state: MonitorUiState,
    actions: PerfMonActions,
    modifier: Modifier = Modifier,
    showAction: Boolean = true,
) {
    val colors = LocalPerfColors.current
    val status = state.rootStatus
    val tint = when (status.state) {
        RootAccessState.GRANTED -> colors.success
        RootAccessState.CHECKING -> colors.primary
        RootAccessState.DENIED -> colors.warning
        else -> colors.textTertiary
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = colors.tile,
        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.72f)),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(
                    icon = Icons.Rounded.Build,
                    tint = tint,
                    size = 30.dp,
                    iconSize = 16.dp,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = rootStatusTitle(status),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = rootStatusDescription(status),
                        style = MaterialTheme.typography.labelSmall.copy(lineHeight = 15.sp),
                        color = colors.textTertiary,
                    )
                }
                if (status.state == RootAccessState.CHECKING) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = colors.primary,
                        strokeWidth = 2.dp,
                    )
                }
            }
            if (showAction) {
                val actionLabel: String? = when {
                    status.state == RootAccessState.GRANTED -> tr("关闭 Root 增强", "Turn root off")
                    status.state == RootAccessState.CHECKING -> null
                    status.state == RootAccessState.NOT_ROOT -> null
                    status.state == RootAccessState.UNKNOWN -> tr("立即申请 Root 权限", "Request root now")
                    status.state == RootAccessState.DISABLED -> tr("启用 Root 增强", "Enable root enhancements")
                    else -> tr("重新申请 Root 权限", "Request root again")
                }
                if (actionLabel != null) {
                    Spacer(modifier = Modifier.height(9.dp))
                    ActionChip(
                        text = actionLabel,
                        icon = Icons.Rounded.Build,
                        onClick = {
                            if (status.state == RootAccessState.GRANTED) {
                                actions.onSelectRootMode(RootMode.DISABLED)
                            } else {
                                actions.onRequestRoot()
                            }
                        },
                        modifier = Modifier.testTag("root_action"),
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactNavigation(
    tabs: List<MonitorTab>,
    selectedTab: MonitorTab,
    onSelect: (MonitorTab) -> Unit,
) {
    val colors = LocalPerfColors.current
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    var viewportWidthPx by remember { mutableIntStateOf(0) }
    val tabBounds = remember { mutableStateMapOf<MonitorTab, ClosedFloatingPointRange<Float>>() }

    // Keep the active category visible when it was chosen from an overview
    // card (for example the battery strip) and lives beyond the screen edge.
    LaunchedEffect(selectedTab, viewportWidthPx, scrollState.maxValue) {
        if (viewportWidthPx <= 0 || scrollState.maxValue <= 0) return@LaunchedEffect
        val bounds = tabBounds[selectedTab] ?: return@LaunchedEffect
        val margin = with(density) { 12.dp.toPx() }
        val viewStart = scrollState.value.toFloat()
        val viewEnd = viewStart + viewportWidthPx
        val target = when {
            bounds.start < viewStart + margin -> bounds.start - margin
            bounds.endInclusive > viewEnd - margin -> bounds.endInclusive - viewportWidthPx + margin
            else -> return@LaunchedEffect
        }.roundToInt().coerceIn(0, scrollState.maxValue)
        if (target != scrollState.value) scrollState.animateScrollTo(target)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { viewportWidthPx = it.width }
            .horizontalScroll(scrollState)
            .padding(horizontal = 16.dp)
            .padding(top = 1.dp, bottom = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { tab ->
            val isSelected = tab == selectedTab
            val accent = tab.accent()
            Surface(
                onClick = { onSelect(tab) },
                modifier = Modifier
                    .height(44.dp)
                    .testTag("tab_${tab.name}")
                    .onGloballyPositioned { coordinates ->
                        val bounds = coordinates.boundsInParent()
                        tabBounds[tab] = bounds.left..bounds.right
                    }
                    .semantics {
                        role = Role.Tab
                        selected = isSelected
                    },
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) {
                    accent.copy(alpha = if (colors.isDark) 0.16f else 0.11f)
                } else {
                    colors.surface.copy(alpha = if (colors.isDark) 0.55f else 0.72f)
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isSelected) accent.copy(alpha = 0.34f) else colors.border.copy(alpha = 0.55f),
                ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                        tint = if (isSelected) accent else colors.textTertiary,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = tab.navLabel(),
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                        color = if (isSelected) colors.textPrimary else colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SideNavigation(
    tabs: List<MonitorTab>,
    selectedTab: MonitorTab,
    onSelect: (MonitorTab) -> Unit,
) {
    val colors = LocalPerfColors.current
    Column(
        modifier = Modifier
            .width(108.dp)
            .fillMaxHeight()
            .padding(horizontal = 9.dp)
            .padding(top = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        tabs.forEach { tab ->
            val isSelected = tab == selectedTab
            val accent = tab.accent()
            Surface(
                onClick = { onSelect(tab) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("tab_${tab.name}")
                    .semantics {
                        role = Role.Tab
                        selected = isSelected
                    },
                shape = RoundedCornerShape(16.dp),
                color = if (isSelected) {
                    accent.copy(alpha = if (colors.isDark) 0.14f else 0.10f)
                } else {
                    Color.Transparent
                },
                border = if (isSelected) {
                    BorderStroke(1.dp, accent.copy(alpha = 0.27f))
                } else {
                    null
                },
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp),
                        tint = if (isSelected) accent else colors.textTertiary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = tab.navLabel(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (isSelected) colors.textPrimary else colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 1.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .background(colors.success, CircleShape),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = tr("只读本机", "On-device"),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = colors.textTertiary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ContentHost(
    selectedTab: MonitorTab,
    state: MonitorUiState,
    actions: PerfMonActions,
    wide: Boolean,
    onOpenTab: (MonitorTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.snapshot == null) {
        LoadingOrErrorState(
            errorMessage = state.errorMessage,
            onRetry = actions.onRetrySampling,
            modifier = modifier,
        )
        return
    }
    val saveableStateHolder = rememberSaveableStateHolder()
    Crossfade(
        targetState = selectedTab,
        modifier = modifier,
        animationSpec = tween(durationMillis = 170),
        label = "performanceTab",
    ) { tab ->
        saveableStateHolder.SaveableStateProvider(tab.name) {
            key(tab) {
                when (tab) {
                    MonitorTab.OVERVIEW -> OverviewScreen(
                        state = state,
                        wide = wide,
                        onOpenTab = onOpenTab,
                        modifier = Modifier.fillMaxSize(),
                    )
                    MonitorTab.CPU -> CpuScreen(state = state, wide = wide, modifier = Modifier.fillMaxSize())
                    MonitorTab.MEMORY -> MemoryScreen(state = state, wide = wide, modifier = Modifier.fillMaxSize())
                    MonitorTab.STORAGE -> StorageScreen(state = state, wide = wide, modifier = Modifier.fillMaxSize())
                    MonitorTab.NETWORK -> NetworkScreen(state = state, wide = wide, modifier = Modifier.fillMaxSize())
                    MonitorTab.BATTERY -> BatteryScreen(state = state, wide = wide, modifier = Modifier.fillMaxSize())
                    MonitorTab.PROCESS -> ProcessScreen(state = state, modifier = Modifier.fillMaxSize())
                    MonitorTab.DEVICE -> DeviceScreen(
                        state = state,
                        wide = wide,
                        actions = actions,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun LoadingOrErrorState(
    errorMessage: String?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalPerfColors.current
    Box(
        modifier = modifier.padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BrandMark(modifier = Modifier.size(64.dp))
            Spacer(modifier = Modifier.height(20.dp))
            if (errorMessage == null) {
                CircularProgressIndicator(
                    modifier = Modifier.size(26.dp),
                    color = colors.primary,
                    strokeWidth = 2.5.dp,
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = tr("正在读取设备状态…", "Reading device status…"),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = tr("CPU · 内存 · 存储 · 网络 · 电池", "CPU · Memory · Storage · Network · Battery"),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textTertiary,
                    textAlign = TextAlign.Center,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    modifier = Modifier.size(30.dp),
                    tint = colors.warning,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = tr("暂时无法读取设备状态", "Unable to read device status"),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = errorMessage.ifBlank {
                        tr("采样时发生未知错误", "Unknown sampling error")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(14.dp))
                ActionChip(text = tr("重试", "Retry"), onClick = onRetry)
            }
        }
    }
}

@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
    val colors = LocalPerfColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceElevated,
        shape = RoundedCornerShape(28.dp),
        icon = { BrandMark(modifier = Modifier.size(46.dp)) },
        title = {
            Text(
                text = tr("PerfMon 性能监视器", "PerfMon Performance Monitor"),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = tr(
                        "版本 ${BuildConfig.VERSION_NAME} · 适配 Android 10 及以上",
                        "Version ${BuildConfig.VERSION_NAME} · Android 10 and later",
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primary,
                )
                Text(
                    text = tr(
                        "把任务管理器式的性能视图带到手机：实时曲线、处理器核心、内存构成、数据分区、网络吞吐与电池热状态。支持跟随系统、深色与浅色外观，以及 0.5 / 1 / 2 秒采样。",
                        "Task Manager-style performance views for your phone: live graphs, CPU cores, memory composition, storage, network throughput and battery thermal status. Supports system, dark and light themes plus 0.5 / 1 / 2 s sampling.",
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                    color = colors.textSecondary,
                )
                Text(
                    text = tr(
                        "PerfMon 只读取 Android 公开 API 与系统允许访问的文件，不联网、不索要危险权限、不保存历史。可选 Root 增强仅在手动授权后启用，用于读取全机 CPU、磁盘吞吐、热传感器与进程列表；未授权时继续使用无特权数据，不伪造读数。",
                        "PerfMon reads only public Android APIs and files the system allows, with no internet access, dangerous permissions or stored history. Optional root enhancements run only after you grant su access, unlocking global CPU, disk throughput, thermal sensors and the process list; otherwise it keeps using unprivileged data without inventing readings.",
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                    color = colors.textSecondary,
                )
                Text(
                    text = tr(
                        "界面支持简体中文与 English，可在设置中随时切换。",
                        "The interface supports English and Simplified Chinese, switchable anytime in Settings.",
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                    color = colors.textSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = tr("知道了", "Got it"),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                )
            }
        },
    )
}
