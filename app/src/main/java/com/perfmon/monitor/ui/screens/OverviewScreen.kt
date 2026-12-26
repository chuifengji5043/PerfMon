package com.perfmon.monitor.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.perfmon.monitor.data.formatBytes
import com.perfmon.monitor.data.formatClockTime
import com.perfmon.monitor.data.formatPercent
import com.perfmon.monitor.data.formatPower
import com.perfmon.monitor.data.formatRate
import com.perfmon.monitor.data.formatTemperatureCompact
import com.perfmon.monitor.data.RootAccessState
import com.perfmon.monitor.ui.MonitorTab
import com.perfmon.monitor.ui.MonitorUiState
import com.perfmon.monitor.ui.accent
import com.perfmon.monitor.ui.batteryBriefStatus
import com.perfmon.monitor.ui.components.AdaptiveGrid
import com.perfmon.monitor.ui.components.IconBadge
import com.perfmon.monitor.ui.components.LegendItem
import com.perfmon.monitor.ui.components.MiniSparkline
import com.perfmon.monitor.ui.components.PerfCard
import com.perfmon.monitor.ui.components.PrivacyFooter
import com.perfmon.monitor.ui.components.SegmentedBar
import com.perfmon.monitor.ui.components.TagPill
import com.perfmon.monitor.ui.intervalLabel
import com.perfmon.monitor.ui.theme.LocalPerfColors
import com.perfmon.monitor.ui.tr

private data class OverviewCardData(
    val tab: MonitorTab,
    val title: String,
    val icon: ImageVector,
    val accent: Color,
    val mainValue: String,
    val detail: String,
    val sparkValues: List<Float>,
    val fixedSparkMaximum: Float?,
    val sparkDescription: String,
)

@Composable
fun OverviewScreen(
    state: MonitorUiState,
    wide: Boolean,
    onOpenTab: (MonitorTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot = state.snapshot ?: return
    val colors = LocalPerfColors.current
    val history = state.history
    val cpu = snapshot.cpu
    val memory = snapshot.memory
    val storage = snapshot.storage
    val network = snapshot.network
    val battery = snapshot.battery
    val device = snapshot.device
    val rootActive = state.rootStatus.state == RootAccessState.GRANTED
    val scrollState = rememberScrollState()

    val cards = listOf(
        OverviewCardData(
            tab = MonitorTab.CPU,
            title = "CPU",
            icon = Icons.Rounded.Memory,
            accent = colors.cpu,
            mainValue = if (cpu.globalStatsAvailable) {
                formatPercent(cpu.usagePercent ?: 0f, 0)
            } else {
                formatPercent(cpu.ownUsagePercent, 1)
            },
            detail = if (cpu.globalStatsAvailable) {
                tr(
                    "系统利用率 · ${cpu.logicalCores} 核",
                    "System utilization · ${cpu.logicalCores} cores",
                )
            } else {
                tr("本应用 CPU · 系统统计受限", "App CPU · system stats restricted")
            },
            sparkValues = history.cpu,
            fixedSparkMaximum = 100f,
            sparkDescription = tr("CPU 利用率最近 60 次采样趋势", "CPU utilization over the last 60 samples"),
        ),
        OverviewCardData(
            tab = MonitorTab.MEMORY,
            title = tr("内存", "Memory"),
            icon = Icons.Rounded.DeveloperBoard,
            accent = colors.memory,
            mainValue = formatBytes(memory.usedBytes),
            detail = tr(
                "${formatPercent(memory.usagePercent, 0)} 已用 · 共 ${formatBytes(memory.totalBytes)}",
                "${formatPercent(memory.usagePercent, 0)} used · ${formatBytes(memory.totalBytes)} total",
            ),
            sparkValues = history.memory,
            fixedSparkMaximum = 100f,
            sparkDescription = tr("内存占用率最近 60 次采样趋势", "Memory usage over the last 60 samples"),
        ),
        OverviewCardData(
            tab = MonitorTab.STORAGE,
            title = tr("存储", "Storage"),
            icon = Icons.Rounded.Storage,
            accent = colors.storage,
            mainValue = formatPercent(storage.usagePercent, 0),
            detail = tr(
                "已用 ${formatBytes(storage.usedBytes)} · 共 ${formatBytes(storage.totalBytes)}",
                "${formatBytes(storage.usedBytes)} used · ${formatBytes(storage.totalBytes)} total",
            ),
            sparkValues = history.storage,
            fixedSparkMaximum = 100f,
            sparkDescription = tr("存储占用率最近 60 次采样趋势", "Storage usage over the last 60 samples"),
        ),
        OverviewCardData(
            tab = MonitorTab.NETWORK,
            title = tr("网络", "Network"),
            icon = Icons.Rounded.SwapVert,
            accent = colors.download,
            mainValue = if (network.rateAvailable) {
                formatRate((network.rxBytesPerSec ?: 0L).toDouble())
            } else {
                "—"
            },
            detail = when {
                !network.supported -> tr("系统未提供流量计数器", "Traffic counters unavailable")
                !network.connected -> tr("当前未连接网络", "Not connected")
                else -> tr(
                    "上传 ${formatRate((network.txBytesPerSec ?: 0L).toDouble())}",
                    "Upload ${formatRate((network.txBytesPerSec ?: 0L).toDouble())}",
                )
            },
            sparkValues = if (network.supported) history.networkRx else emptyList(),
            fixedSparkMaximum = null,
            sparkDescription = tr("下载速率最近 60 次采样趋势", "Download rate over the last 60 samples"),
        ),
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1120.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = if (wide) 28.dp else 16.dp)
                .padding(top = if (wide) 16.dp else 8.dp, bottom = 26.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("性能概览", "Performance overview"),
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = tr(
                            "每 ${intervalLabel(state.intervalMs)} 更新 · ${formatClockTime(snapshot.capturedAtMs)}",
                            "Updates every ${intervalLabel(state.intervalMs)} · ${formatClockTime(snapshot.capturedAtMs)}",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary,
                    )
                }
                if (rootActive) {
                    TagPill(text = tr("Root 增强", "Root enhanced"), tint = colors.success)
                } else {
                    TagPill(text = tr("最近 60 次采样", "Last 60 samples"), tint = colors.primary)
                }
            }

            AdaptiveGrid(
                items = cards,
                columns = if (wide) 4 else 2,
                spacing = 12.dp,
            ) { card ->
                OverviewCard(
                    card = card,
                    onClick = { onOpenTab(card.tab) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(),
                )
            }

            PerfCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onOpenTab(MonitorTab.BATTERY) },
                contentPadding = PaddingValues(horizontal = 15.dp, vertical = 13.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(
                        icon = Icons.Rounded.BatteryChargingFull,
                        tint = colors.battery,
                        size = 38.dp,
                        iconSize = 20.dp,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = tr("电池", "Battery"),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                            TagPill(
                                text = batteryBriefStatus(battery.status),
                                tint = colors.battery,
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        SegmentedBar(
                            usedPercent = battery.levelPercent.coerceAtLeast(0).toFloat(),
                            usedColor = colors.battery,
                            height = 7.dp,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = tr(
                                "${formatTemperatureCompact(battery.temperatureC)} · 估算功率 ${formatPower(battery.powerW)}",
                                "${formatTemperatureCompact(battery.temperatureC)} · est. ${formatPower(battery.powerW)}",
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (battery.levelPercent in 0..100) "${battery.levelPercent}%" else "—",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = colors.textTertiary,
                    )
                }
            }

            PerfCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onOpenTab(MonitorTab.DEVICE) },
                contentPadding = PaddingValues(horizontal = 15.dp, vertical = 13.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(
                        icon = Icons.Rounded.Smartphone,
                        tint = colors.device,
                        size = 38.dp,
                        iconSize = 20.dp,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${device.manufacturer} ${device.model}",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tr(
                                "Android ${device.androidRelease} · ${cpu.logicalCores} 核 · ${formatBytes(memory.totalBytes)} 内存",
                                "Android ${device.androidRelease} · ${cpu.logicalCores} cores · ${formatBytes(memory.totalBytes)} RAM",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = tr("查看设备与采样能力", "View device and sampling capabilities"),
                        modifier = Modifier.size(19.dp),
                        tint = colors.textTertiary,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendItem(color = colors.cpu, label = "CPU")
                LegendItem(color = colors.memory, label = tr("内存", "Memory"))
                LegendItem(color = colors.storage, label = tr("存储", "Storage"))
                LegendItem(color = colors.download, label = tr("网络", "Network"))
            }

            PrivacyFooter()
        }
    }
}

@Composable
private fun OverviewCard(
    card: OverviewCardData,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalPerfColors.current
    PerfCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(
                icon = card.icon,
                tint = card.accent,
                size = 33.dp,
                iconSize = 17.dp,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = card.title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textSecondary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = colors.textTertiary,
            )
        }
        Spacer(modifier = Modifier.height(11.dp))
        Text(
            text = card.mainValue,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 22.sp,
                lineHeight = 27.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = card.detail,
            style = MaterialTheme.typography.labelSmall.copy(lineHeight = 15.sp),
            color = colors.textTertiary,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.height(8.dp))
        MiniSparkline(
            values = card.sparkValues,
            color = card.accent,
            fixedMaximum = card.fixedSparkMaximum,
            modifier = Modifier
                .fillMaxWidth()
                .height(31.dp),
            chartDescription = card.sparkDescription,
        )
    }
}
