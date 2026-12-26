package com.perfmon.monitor.ui.screens

import android.os.BatteryManager
import android.os.PowerManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import com.perfmon.monitor.data.CpuCoreSample
import com.perfmon.monitor.data.CpuSample
import com.perfmon.monitor.data.NetworkTransport
import com.perfmon.monitor.data.RootAccessState
import com.perfmon.monitor.data.bytesParts
import com.perfmon.monitor.data.formatAxisRate
import com.perfmon.monitor.data.formatBytes
import com.perfmon.monitor.data.formatChargeCounter
import com.perfmon.monitor.data.formatGhz
import com.perfmon.monitor.data.formatGhzCompact
import com.perfmon.monitor.data.formatLinkKbps
import com.perfmon.monitor.data.formatPercent
import com.perfmon.monitor.data.formatPlainNumber
import com.perfmon.monitor.data.formatPower
import com.perfmon.monitor.data.formatRate
import com.perfmon.monitor.data.formatTemperature
import com.perfmon.monitor.data.formatUptime
import com.perfmon.monitor.data.formatUptimeCompact
import com.perfmon.monitor.data.formatVoltage
import com.perfmon.monitor.ui.MonitorUiState
import com.perfmon.monitor.ui.batteryHealthText
import com.perfmon.monitor.ui.batteryPluggedText
import com.perfmon.monitor.ui.batteryStatusText
import com.perfmon.monitor.ui.components.AdaptiveGrid
import com.perfmon.monitor.ui.components.ChartSeries
import com.perfmon.monitor.ui.components.IconBadge
import com.perfmon.monitor.ui.components.InfoTile
import com.perfmon.monitor.ui.components.LegendItem
import com.perfmon.monitor.ui.components.LiveChart
import com.perfmon.monitor.ui.components.MetricValue
import com.perfmon.monitor.ui.components.NoticeCard
import com.perfmon.monitor.ui.components.PerfCard
import com.perfmon.monitor.ui.components.SectionTitle
import com.perfmon.monitor.ui.components.SegmentedBar
import com.perfmon.monitor.ui.components.TagPill
import com.perfmon.monitor.ui.intervalLabel
import com.perfmon.monitor.ui.theme.LocalPerfColors
import com.perfmon.monitor.ui.theme.PerfColors
import com.perfmon.monitor.ui.thermalSeverity
import com.perfmon.monitor.ui.thermalStatusText
import com.perfmon.monitor.ui.transportLabel
import com.perfmon.monitor.ui.tr
import com.perfmon.monitor.ui.uptimeText
import java.util.Locale

/* ------------------------------------------------------------------------- */
/* Shared layout helpers                                                     */
/* ------------------------------------------------------------------------- */

@Composable
private fun ResourcePage(
    wide: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scrollState = rememberScrollState()
    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1040.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = if (wide) 28.dp else 16.dp)
                .padding(top = if (wide) 16.dp else 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

@Composable
private fun HeroHeader(
    title: String,
    icon: ImageVector,
    accent: Color,
    badge: String,
    badgeTint: Color = accent,
) {
    val colors = LocalPerfColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon = icon, tint = accent, size = 37.dp, iconSize = 20.dp)
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.width(8.dp))
        TagPill(text = badge, tint = badgeTint)
    }
}

@Composable
private fun ChartLegendRow(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

private fun percentNumber(value: Float, decimals: Int = 0): String =
    formatPercent(value, decimals).removeSuffix("%")

/* ------------------------------------------------------------------------- */
/* CPU                                                                       */
/* ------------------------------------------------------------------------- */

@Composable
fun CpuScreen(
    state: MonitorUiState,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    val snapshot = state.snapshot ?: return
    val cpu = snapshot.cpu
    val colors = LocalPerfColors.current
    val accent = colors.cpu
    val globalAvailable = cpu.globalStatsAvailable
    val rootActive = state.rootStatus.state == RootAccessState.GRANTED
    val primaryUsage = if (globalAvailable) cpu.usagePercent else cpu.ownUsagePercent
    val badgeTint = if (globalAvailable) accent else colors.warning

    ResourcePage(wide = wide, modifier = modifier) {
        PerfCard(modifier = Modifier.fillMaxWidth()) {
            HeroHeader(
                title = if (globalAvailable) {
                    tr("CPU 利用率", "CPU utilization")
                } else {
                    tr("本应用 CPU 占用", "App CPU usage")
                },
                icon = Icons.Rounded.Memory,
                accent = accent,
                badge = if (globalAvailable) {
                    if (rootActive) tr("Root · 全机", "Root · system") else tr("系统统计", "System stats")
                } else {
                    tr("系统统计受限", "System restricted")
                },
                badgeTint = badgeTint,
            )
            Spacer(modifier = Modifier.height(10.dp))
            MetricValue(
                value = primaryUsage?.let { percentNumber(it, if (globalAvailable) 0 else 1) } ?: "—",
                unit = "%",
                valueSize = 46.sp,
                unitSize = 18.sp,
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = if (globalAvailable) {
                    if (cpu.frequencyAvailable) {
                        tr(
                            "${cpu.logicalCores} 个逻辑核心 · 当前平均 ${formatGhz(cpu.averageFrequencyKhz)}",
                            "${cpu.logicalCores} logical cores · avg ${formatGhz(cpu.averageFrequencyKhz)}",
                        )
                    } else {
                        tr(
                            "${cpu.logicalCores} 个逻辑核心 · 设备未公开实时频率",
                            "${cpu.logicalCores} logical cores · live frequency unavailable",
                        )
                    }
                } else {
                    tr(
                        "单核占比 · PerfMon 自身每 ${intervalLabel(state.intervalMs)} 更新",
                        "Single-core share · PerfMon itself, updated every ${intervalLabel(state.intervalMs)}",
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            ChartLegendRow {
                LegendItem(
                    color = accent,
                    label = if (globalAvailable) {
                        tr("全机 CPU 利用率", "Global CPU utilization")
                    } else {
                        tr("本应用 CPU（单核占比）", "App CPU (single-core share)")
                    },
                    value = primaryUsage?.let { formatPercent(it, if (globalAvailable) 0 else 1) } ?: "—",
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            LiveChart(
                series = listOf(
                    ChartSeries(
                        values = state.history.cpu,
                        color = accent,
                        filled = true,
                        label = if (globalAvailable) {
                            tr("CPU 利用率", "CPU utilization")
                        } else {
                            tr("本应用 CPU", "App CPU")
                        },
                    ),
                ),
                fixedMaximum = 100f,
                axisFormatter = { formatPercent(it, 0) },
                chartDescription = if (globalAvailable) {
                    tr(
                        "全机 CPU 利用率最近 60 次采样曲线，当前 ${priorityText(primaryUsage)}",
                        "Global CPU utilization over the last 60 samples, now ${priorityText(primaryUsage)}",
                    )
                } else {
                    tr(
                        "PerfMon 本应用 CPU 占用最近 60 次采样曲线，当前 ${priorityText(primaryUsage)}",
                        "PerfMon app CPU usage over the last 60 samples, now ${priorityText(primaryUsage)}",
                    )
                },
            )
            if (!globalAvailable) {
                Spacer(modifier = Modifier.height(10.dp))
                NoticeCard(
                    title = tr("为什么没有全机 CPU 利用率？", "Why is global CPU usage missing?"),
                    text = tr(
                        "Android 10 及更高版本通常不允许普通应用读取 /proc/stat。未授权 Root 时，PerfMon 用公开 API 展示本应用的 CPU 时间。在设置中启用 Root 并在系统 Root 管理器中授权后，会自动切换到全机 CPU、每核利用率、实时频率、磁盘吞吐与进程列表；无法读取时不会伪造数据。",
                        "Android 10 and later usually block ordinary apps from reading /proc/stat. Without root authorization, PerfMon shows this app's CPU time through public APIs. Once root is enabled in Settings and approved in your root manager, it switches to global CPU, per-core usage, live frequencies, disk throughput and the process list. Unavailable data is never invented.",
                    ),
                )
            }
        }

        SectionTitle(
            title = tr("处理器详情", "CPU details"),
            subtitle = tr("型号、运行时间与统计数据来源", "Model, uptime and statistical sources"),
        )
        val detailTiles = listOf(
            CpuDetailTile(
                icon = Icons.Rounded.Memory,
                label = tr("处理器", "Processor"),
                value = cpu.model,
                supporting = tr("${cpu.abi} · ${cpu.logicalCores} 核", "${cpu.abi} · ${cpu.logicalCores} cores"),
                tint = accent,
            ),
            CpuDetailTile(
                icon = Icons.Rounded.Speed,
                label = tr("实时频率", "Live frequency"),
                value = formatGhz(cpu.averageFrequencyKhz),
                supporting = cpu.maxFrequencyKhz?.let {
                    tr("最高 ${formatGhz(it)}", "Max ${formatGhz(it)}")
                } ?: tr("设备未提供频率数据", "No frequency data from device"),
                tint = colors.storage,
            ),
            CpuDetailTile(
                icon = Icons.Rounded.Timer,
                label = tr("正常运行时间", "Uptime"),
                value = uptimeText(snapshot.uptimeMs, compact = true),
                supporting = uptimeText(snapshot.uptimeMs, compact = false),
                tint = colors.device,
            ),
            CpuDetailTile(
                icon = Icons.Rounded.DataUsage,
                label = tr("本应用 CPU", "App CPU"),
                value = formatPercent(cpu.ownUsagePercent, 1),
                supporting = tr(
                    "单核占比 · Process.getElapsedCpuTime",
                    "Single-core share · Process.getElapsedCpuTime",
                ),
                tint = colors.primary,
            ),
            CpuDetailTile(
                icon = Icons.Rounded.Speed,
                label = tr("平均负载", "Load average"),
                value = cpu.loadAverage?.let { formatPlainNumber(it, 2) } ?: "—",
                supporting = if (cpu.loadAverage == null) {
                    tr("系统未公开 /proc/loadavg", "/proc/loadavg not exposed")
                } else {
                    tr("1 分钟平均 · /proc/loadavg", "1-minute average · /proc/loadavg")
                },
                tint = colors.memory,
            ),
            CpuDetailTile(
                icon = Icons.Rounded.Info,
                label = tr("统计来源", "Data source"),
                value = if (globalAvailable) tr("全机统计", "System-wide") else tr("仅本应用", "This app only"),
                supporting = if (globalAvailable) {
                    if (rootActive) tr("Root · /proc/stat", "Root · /proc/stat") else tr("/proc/stat 可读", "/proc/stat readable")
                } else {
                    tr("普通应用读取受限", "Restricted for apps")
                },
                tint = badgeTint,
            ),
        ).let { baseTiles ->
            if (cpu.maxThermalC != null) {
                baseTiles + CpuDetailTile(
                    icon = Icons.Rounded.Thermostat,
                    label = tr("最高传感器温度", "Hottest thermal zone"),
                    value = formatTemperature(cpu.maxThermalC),
                    supporting = tr(
                        "Root 读取 · ${cpu.thermalZones.size} 个热区",
                        "Read via root · ${cpu.thermalZones.size} thermal zones",
                    ),
                    tint = if (cpu.maxThermalC >= 50f) colors.warning else colors.storage,
                )
            } else {
                baseTiles
            }
        }
        AdaptiveGrid(
            items = detailTiles,
            columns = if (wide) 4 else 2,
        ) { tile ->
            InfoTile(
                icon = tile.icon,
                label = tile.label,
                value = tile.value,
                supporting = tile.supporting,
                tint = tile.tint,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
            )
        }

        if (globalAvailable || cpu.frequencyAvailable) {
            SectionTitle(
                title = tr("处理器核心", "Processor cores"),
                subtitle = if (globalAvailable) {
                    tr(
                        "每核利用率与当前频率 · 共 ${cpu.cores.size} 个核心",
                        "Per-core usage and frequency · ${cpu.cores.size} cores",
                    )
                } else {
                    tr(
                        "系统未开放每核利用率，以下为可读取的实时频率",
                        "Per-core usage is restricted; showing readable live frequencies",
                    )
                },
            )
            AdaptiveGrid(
                items = cpu.cores,
                columns = if (wide) 4 else 2,
                spacing = 10.dp,
            ) { core ->
                CoreTile(
                    core = core,
                    accent = accent,
                    showUsage = globalAvailable,
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(),
                )
            }
        }
    }
}

private fun priorityText(value: Float?): String =
    value?.let { formatPercent(it, 1) } ?: "—"

private data class CpuDetailTile(
    val icon: ImageVector,
    val label: String,
    val value: String,
    val supporting: String,
    val tint: Color,
)

@Composable
private fun CoreTile(
    core: CpuCoreSample,
    accent: Color,
    showUsage: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalPerfColors.current
    val hasUsage = showUsage && core.usagePercent != null
    val hasFrequency = core.currentFrequencyKhz != null
    val topRight = when {
        hasUsage -> formatPercent(core.usagePercent ?: 0f, 0)
        hasFrequency -> formatGhzCompact(core.currentFrequencyKhz)
        core.maxFrequencyKhz != null -> formatGhzCompact(core.maxFrequencyKhz)
        else -> "—"
    }
    val frequencyText = when {
        core.currentFrequencyKhz != null && core.maxFrequencyKhz != null ->
            "${formatGhzCompact(core.currentFrequencyKhz)} / ${formatGhzCompact(core.maxFrequencyKhz)}"
        core.currentFrequencyKhz != null -> tr(
            "当前 ${formatGhzCompact(core.currentFrequencyKhz)}",
            "Now ${formatGhzCompact(core.currentFrequencyKhz)}",
        )
        core.maxFrequencyKhz != null -> tr(
            "最高 ${formatGhzCompact(core.maxFrequencyKhz)}",
            "Max ${formatGhzCompact(core.maxFrequencyKhz)}",
        )
        else -> tr("频率未公开", "Frequency unavailable")
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = colors.tile,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 13.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = tr("核心 ${core.index}", "Core ${core.index}"),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                Text(
                    text = topRight,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    maxLines = 1,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            when {
                hasUsage -> {
                    SegmentedBar(
                        usedPercent = core.usagePercent ?: 0f,
                        usedColor = accent,
                        height = 5.dp,
                    )
                    Spacer(modifier = Modifier.height(7.dp))
                    Text(
                        text = frequencyText,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                hasFrequency -> {
                    val ratio = frequencyRatio(core)
                    SegmentedBar(
                        usedPercent = ratio,
                        usedColor = accent.copy(alpha = 0.85f),
                        height = 5.dp,
                    )
                    Spacer(modifier = Modifier.height(7.dp))
                    Text(
                        text = tr("当前频率 · 相对最高频", "Current frequency · relative to max"),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                else -> {
                    Text(
                        text = tr("核心未上线或系统未公开频率", "Core offline or frequency unavailable"),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary,
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

private fun frequencyRatio(core: CpuCoreSample): Float {
    val current = core.currentFrequencyKhz ?: return 0f
    val max = core.maxFrequencyKhz ?: return 0f
    if (max <= 0) return 0f
    return (current.toFloat() / max * 100f).coerceIn(0f, 100f)
}

/* ------------------------------------------------------------------------- */
/* Memory                                                                    */
/* ------------------------------------------------------------------------- */

@Composable
fun MemoryScreen(
    state: MonitorUiState,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    val snapshot = state.snapshot ?: return
    val memory = snapshot.memory
    val colors = LocalPerfColors.current
    val accent = colors.memory
    val rootActive = state.rootStatus.state == RootAccessState.GRANTED
    val usedParts = bytesParts(memory.usedBytes.toDouble())
    val swapValue: String
    val swapSupporting: String
    when {
        memory.swapTotalBytes == null -> {
            swapValue = "—"
            swapSupporting = tr("系统未公开 /proc/meminfo", "/proc/meminfo not exposed")
        }
        memory.swapTotalBytes == 0L -> {
            swapValue = tr("未配置", "Not configured")
            swapSupporting = tr("设备未启用交换空间", "Swap is not enabled")
        }
        else -> {
            swapValue = "${formatBytes(memory.swapUsedBytes ?: 0L)} / ${formatBytes(memory.swapTotalBytes)}"
            swapSupporting = tr("已用 / 总量", "Used / total")
        }
    }

    ResourcePage(wide = wide, modifier = modifier) {
        PerfCard(modifier = Modifier.fillMaxWidth()) {
            HeroHeader(
                title = tr("内存使用", "Memory usage"),
                icon = Icons.Rounded.DeveloperBoard,
                accent = accent,
                badge = "MemoryInfo",
            )
            Spacer(modifier = Modifier.height(10.dp))
            MetricValue(
                value = usedParts.value,
                unit = usedParts.unit,
                valueSize = 46.sp,
                unitSize = 18.sp,
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = tr(
                    "占总内存 ${formatPercent(memory.usagePercent, 0)} · 可用 ${formatBytes(memory.availableBytes)}",
                    "${formatPercent(memory.usagePercent, 0)} of total · ${formatBytes(memory.availableBytes)} available",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            ChartLegendRow {
                LegendItem(
                    color = accent,
                    label = tr("内存占用率", "Memory usage"),
                    value = formatPercent(memory.usagePercent, 0),
                )
                LegendItem(
                    color = colors.textTertiary,
                    label = tr("最近 60 次采样", "Last 60 samples"),
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            LiveChart(
                series = listOf(
                    ChartSeries(
                        values = state.history.memory,
                        color = accent,
                        filled = true,
                        label = tr("内存占用率", "Memory usage"),
                    ),
                ),
                fixedMaximum = 100f,
                axisFormatter = { formatPercent(it, 0) },
                chartDescription = tr(
                    "内存占用率最近 60 次采样曲线，当前 ${formatPercent(memory.usagePercent, 0)}",
                    "Memory usage over the last 60 samples, now ${formatPercent(memory.usagePercent, 0)}",
                ),
            )
        }

        PerfCard(modifier = Modifier.fillMaxWidth()) {
            SectionTitle(
                title = tr("内存构成", "Memory composition"),
                trailing = {
                    TagPill(text = tr("总计 ${formatBytes(memory.totalBytes)}", "Total ${formatBytes(memory.totalBytes)}"), tint = accent)
                },
            )
            Spacer(modifier = Modifier.height(13.dp))
            SegmentedBar(
                usedPercent = memory.usagePercent,
                usedColor = accent,
                height = 11.dp,
            )
            Spacer(modifier = Modifier.height(11.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                LegendItem(
                    color = accent,
                    label = tr("使用中", "In use"),
                    value = formatBytes(memory.usedBytes),
                )
                LegendItem(
                    color = colors.borderStrong,
                    label = tr("可用", "Available"),
                    value = formatBytes(memory.availableBytes),
                )
            }
            if (memory.cachedBytes != null) {
                Spacer(modifier = Modifier.height(7.dp))
                Text(
                    text = tr(
                        "缓存与缓冲属于可用内存，不重复计入“使用中”。",
                        "Cache and buffers are reclaimable and count as available memory, not as in use.",
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textTertiary,
                )
            }
        }

        SectionTitle(
            title = tr("内存详情", "Memory details"),
            subtitle = tr(
                "ActivityManager.MemoryInfo 与 /proc/meminfo",
                "ActivityManager.MemoryInfo and /proc/meminfo",
            ),
        )
        val tiles = listOf(
            MemoryTile(
                Icons.Rounded.DeveloperBoard,
                tr("总内存", "Total memory"),
                formatBytes(memory.totalBytes),
                tr("系统检测到的物理内存", "Physical memory detected by the system"),
                accent,
            ),
            MemoryTile(
                Icons.Rounded.DataUsage,
                tr("已用内存", "Used memory"),
                formatBytes(memory.usedBytes),
                tr("总内存 − 当前可用内存", "Total memory minus currently available"),
                accent,
            ),
            MemoryTile(
                Icons.Rounded.CheckCircle,
                tr("可用内存", "Available memory"),
                formatBytes(memory.availableBytes),
                tr("MemoryInfo.availMem · 系统估算", "MemoryInfo.availMem · system estimate"),
                colors.success,
            ),
            MemoryTile(
                Icons.Rounded.Cached,
                tr("缓存与缓冲", "Cache and buffers"),
                memory.cachedBytes?.let(::formatBytes) ?: "—",
                if (memory.cachedBytes != null) {
                    if (rootActive) {
                        tr("通过 Root 读取 · 可回收页缓存", "Read via root · reclaimable page cache")
                    } else {
                        tr("可回收页缓存", "Reclaimable page cache")
                    }
                } else {
                    tr("系统未公开 /proc/meminfo", "/proc/meminfo not exposed")
                },
                colors.primary,
            ),
            MemoryTile(
                Icons.Rounded.SwapVert,
                tr("交换空间", "Swap space"),
                swapValue,
                swapSupporting,
                colors.memory,
            ),
            MemoryTile(
                if (memory.lowMemory) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                tr("低内存状态", "Low-memory state"),
                if (memory.lowMemory) tr("内存偏低", "Memory low") else tr("正常", "Normal"),
                tr("系统阈值 ${formatBytes(memory.thresholdBytes)}", "System threshold ${formatBytes(memory.thresholdBytes)}"),
                if (memory.lowMemory) colors.warning else colors.success,
            ),
        )
        AdaptiveGrid(items = tiles, columns = if (wide) 4 else 2) { tile ->
            InfoTile(
                icon = tile.icon,
                label = tile.label,
                value = tile.value,
                supporting = tile.supporting,
                tint = tile.tint,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
            )
        }
        if (memory.cachedBytes == null && memory.swapTotalBytes == null) {
            NoticeCard(
                title = tr("部分内存明细不可用", "Some memory details are unavailable"),
                text = tr(
                    "未读到 /proc/meminfo，因此缓存与交换空间显示为“—”。总内存、已用内存与可用内存来自 Android 公开 API，不受影响；授予 Root 后可能读取到这些明细。",
                    "/proc/meminfo was not readable, so cache and swap show “—”. Total, used and available memory still come from public Android APIs; granting root may unlock these details.",
                ),
            )
        } else if (memory.swapTotalBytes == 0L) {
            NoticeCard(
                text = tr(
                    "此设备未启用交换空间（Swap / ZRAM 总量为 0）。",
                    "Swap space is not enabled on this device (Swap / ZRAM total is 0).",
                ),
            )
        }
        NoticeCard(
            icon = Icons.Rounded.CheckCircle,
            tint = colors.success,
            title = tr("读数说明", "About these readings"),
            text = tr(
                "“使用中”等于总内存减去系统的可用内存估算值；缓存与缓冲可被内核回收，因此包含在可用内存中。",
                "“In use” is total memory minus the system's available-memory estimate. Cache and buffers are reclaimable by the kernel and are therefore counted as available.",
            ),
        )
    }
}

private data class MemoryTile(
    val icon: ImageVector,
    val label: String,
    val value: String,
    val supporting: String,
    val tint: Color,
)

/* ------------------------------------------------------------------------- */
/* Storage                                                                   */
/* ------------------------------------------------------------------------- */

@Composable
fun StorageScreen(
    state: MonitorUiState,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    val snapshot = state.snapshot ?: return
    val storage = snapshot.storage
    val colors = LocalPerfColors.current
    val accent = colors.storage
    val rootActive = state.rootStatus.state == RootAccessState.GRANTED
    val diskIoAvailable = storage.readBytesPerSec != null || storage.writeBytesPerSec != null
    val availablePercent = if (storage.totalBytes > 0L) {
        storage.availableBytes.toDouble() / storage.totalBytes * 100.0
    } else {
        0.0
    }

    ResourcePage(wide = wide, modifier = modifier) {
        PerfCard(modifier = Modifier.fillMaxWidth()) {
            HeroHeader(
                title = tr("存储空间", "Storage usage"),
                icon = Icons.Rounded.Storage,
                accent = accent,
                badge = tr("数据分区", "Data partition"),
            )
            Spacer(modifier = Modifier.height(10.dp))
            MetricValue(
                value = percentNumber(storage.usagePercent, 0),
                unit = "%",
                valueSize = 46.sp,
                unitSize = 18.sp,
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = tr(
                    "已用 ${formatBytes(storage.usedBytes)} · 共 ${formatBytes(storage.totalBytes)}",
                    "${formatBytes(storage.usedBytes)} used · ${formatBytes(storage.totalBytes)} total",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            ChartLegendRow {
                LegendItem(
                    color = accent,
                    label = tr("已用空间比例", "Used space"),
                    value = formatPercent(storage.usagePercent, 0),
                )
                LegendItem(color = colors.textTertiary, label = tr("最近 60 次采样", "Last 60 samples"))
            }
            Spacer(modifier = Modifier.height(4.dp))
            LiveChart(
                series = listOf(
                    ChartSeries(
                        values = state.history.storage,
                        color = accent,
                        filled = true,
                        label = tr("已用空间比例", "Used space"),
                    ),
                ),
                fixedMaximum = 100f,
                axisFormatter = { formatPercent(it, 0) },
                chartDescription = tr(
                    "数据分区已用空间比例最近 60 次采样曲线，当前 ${formatPercent(storage.usagePercent, 0)}",
                    "Data partition used-space trend over the last 60 samples, now ${formatPercent(storage.usagePercent, 0)}",
                ),
            )
        }

        PerfCard(modifier = Modifier.fillMaxWidth()) {
            SectionTitle(
                title = tr("容量构成", "Capacity breakdown"),
                trailing = { TagPill(text = tr("数据分区", "Data partition"), tint = accent) },
            )
            Spacer(modifier = Modifier.height(13.dp))
            SegmentedBar(
                usedPercent = storage.usagePercent,
                usedColor = accent,
                height = 11.dp,
            )
            Spacer(modifier = Modifier.height(11.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                LegendItem(
                    color = accent,
                    label = tr("已用", "Used"),
                    value = formatBytes(storage.usedBytes),
                )
                LegendItem(
                    color = colors.borderStrong,
                    label = tr("可用", "Available"),
                    value = formatBytes(storage.availableBytes),
                )
            }
        }

        if (rootActive && diskIoAvailable) {
            val readColor = colors.primary
            val writeColor = colors.upload
            PerfCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("磁盘吞吐", "Disk throughput"),
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tr(
                                "整块物理磁盘 · Root 读取 /proc/diskstats",
                                "Whole physical disks · /proc/diskstats read via root",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textTertiary,
                        )
                    }
                    TagPill(text = "Root", tint = colors.success)
                }
                Spacer(modifier = Modifier.height(12.dp))
                ChartLegendRow {
                    LegendItem(
                        color = readColor,
                        label = tr("读取", "Read"),
                        value = formatRate((storage.readBytesPerSec ?: 0L).toDouble()),
                    )
                    LegendItem(
                        color = writeColor,
                        label = tr("写入", "Write"),
                        value = formatRate((storage.writeBytesPerSec ?: 0L).toDouble()),
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                LiveChart(
                    series = listOf(
                        ChartSeries(
                            values = state.history.diskRead,
                            color = readColor,
                            filled = true,
                            label = tr("读取", "Read"),
                        ),
                        ChartSeries(
                            values = state.history.diskWrite,
                            color = writeColor,
                            filled = false,
                            label = tr("写入", "Write"),
                        ),
                    ),
                    axisFormatter = { formatAxisRate(it) },
                    autoFloor = 64f * 1024f,
                    chartDescription = tr(
                        "Root 读取的整盘读取与写入速率最近 60 次采样曲线",
                        "Whole-disk read and write rates read via root over the last 60 samples",
                    ),
                )
            }
        }

        SectionTitle(
            title = tr("存储详情", "Storage details"),
            subtitle = tr(
                "StatFs · 应用私有目录所在的 /data 卷",
                "StatFs · /data volume containing the app's private directory",
            ),
        )
        val tiles = listOf(
            MemoryTile(
                Icons.Rounded.Storage,
                tr("总容量", "Total capacity"),
                formatBytes(storage.totalBytes),
                tr("数据分区总空间", "Total data partition space"),
                accent,
            ),
            MemoryTile(
                Icons.Rounded.DataUsage,
                tr("已用空间", "Used space"),
                formatBytes(storage.usedBytes),
                tr("总容量 − 可用空间", "Total capacity minus available"),
                accent,
            ),
            MemoryTile(
                Icons.Rounded.CheckCircle,
                tr("可用空间", "Available space"),
                formatBytes(storage.availableBytes),
                tr("普通应用可写入的剩余空间", "Free space writable by ordinary apps"),
                colors.success,
            ),
            MemoryTile(
                Icons.Rounded.PieChart,
                tr("可用比例", "Available ratio"),
                formatPercent(availablePercent.toFloat(), 1),
                tr("可用空间 ÷ 总容量", "Available space ÷ total capacity"),
                colors.primary,
            ),
        ).let { baseTiles ->
            if (diskIoAvailable) {
                baseTiles + listOf(
                    MemoryTile(
                        Icons.Rounded.ArrowDownward,
                        tr("实时读取", "Live read"),
                        formatRate((storage.readBytesPerSec ?: 0L).toDouble()),
                        tr("Root · /proc/diskstats 全盘", "Root · /proc/diskstats whole disk"),
                        colors.primary,
                    ),
                    MemoryTile(
                        Icons.Rounded.ArrowUpward,
                        tr("实时写入", "Live write"),
                        formatRate((storage.writeBytesPerSec ?: 0L).toDouble()),
                        tr("Root · /proc/diskstats 全盘", "Root · /proc/diskstats whole disk"),
                        colors.upload,
                    ),
                )
            } else {
                baseTiles
            }
        }
        AdaptiveGrid(items = tiles, columns = if (wide) 4 else 2) { tile ->
            InfoTile(
                icon = tile.icon,
                label = tile.label,
                value = tile.value,
                supporting = tile.supporting,
                tint = tile.tint,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
            )
        }
        NoticeCard(
            title = tr("关于磁盘实时读写", "About live disk I/O"),
            text = if (diskIoAvailable) {
                tr(
                    "通过 Root 读取 /proc/diskstats，对整块物理磁盘（排除分区、loop、zram 与 dm 映射）的扇区计数求差，扇区按 512 字节计。读数为系统级合计，不代表单个应用。",
                    "Read via root from /proc/diskstats by diffing sector counters of whole physical disks (excluding partitions, loop, zram and dm mappings); sectors are 512 bytes. Values are system-wide totals, not per-app usage.",
                )
            } else {
                tr(
                    "Android 10+ 没有面向普通应用的磁盘吞吐量与活动时间接口，/proc/diskstats 也通常不可读。未授权 Root 时本页只展示数据分区容量及占用率变化，不把缓存写入或内存临时文件误报为磁盘 I/O；授予 Root 后会解锁全盘读写速率与曲线。",
                    "Android 10+ has no public disk throughput or active-time API for ordinary apps, and /proc/diskstats is usually restricted. Without root, this page shows data-partition capacity and used-space trends only, never mistaking cache writes for disk I/O. Granting root unlocks whole-disk rates and graphs.",
                )
            },
        )
    }
}

/* ------------------------------------------------------------------------- */
/* Network                                                                   */
/* ------------------------------------------------------------------------- */

@Composable
fun NetworkScreen(
    state: MonitorUiState,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    val snapshot = state.snapshot ?: return
    val network = snapshot.network
    val colors = LocalPerfColors.current
    val downloadColor = colors.download
    val uploadColor = colors.upload
    val rateAvailable = network.rateAvailable
    val downloadParts = if (rateAvailable) bytesParts((network.rxBytesPerSec ?: 0L).toDouble(), forRate = true) else null
    val transportText = transportLabel(network.transport)
    val badgeText = when {
        !network.supported -> tr("系统不支持", "Unsupported")
        !network.connected -> tr("未连接", "Not connected")
        else -> transportText
    }
    val badgeTint = if (network.supported && network.connected) downloadColor else colors.warning
    val networkIcon: ImageVector = when (network.transport) {
        NetworkTransport.WIFI -> Icons.Rounded.Wifi
        NetworkTransport.CELLULAR -> Icons.Rounded.SignalCellularAlt
        else -> Icons.Rounded.SwapVert
    }
    val totalSinceBoot = (network.totalRxBytes + network.totalTxBytes).coerceAtLeast(0L)

    ResourcePage(wide = wide, modifier = modifier) {
        PerfCard(modifier = Modifier.fillMaxWidth()) {
            HeroHeader(
                title = tr("网络吞吐", "Network throughput"),
                icon = Icons.Rounded.SwapVert,
                accent = downloadColor,
                badge = badgeText,
                badgeTint = badgeTint,
            )
            Spacer(modifier = Modifier.height(10.dp))
            MetricValue(
                value = downloadParts?.value ?: "—",
                unit = downloadParts?.unit.orEmpty(),
                valueSize = 46.sp,
                unitSize = 18.sp,
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = when {
                    rateAvailable -> tr(
                        "下载 · 上传 ${formatRate((network.txBytesPerSec ?: 0L).toDouble())}",
                        "Download · upload ${formatRate((network.txBytesPerSec ?: 0L).toDouble())}",
                    )
                    !network.supported -> tr(
                        "当前设备未提供 TrafficStats 流量计数器",
                        "This device does not expose TrafficStats counters",
                    )
                    !network.connected -> tr(
                        "当前未连接网络 · 速率会在联网后自动出现",
                        "Not connected · rates will appear once online",
                    )
                    else -> tr("正在等待流量差分数据", "Waiting for traffic deltas")
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            ChartLegendRow {
                LegendItem(
                    color = downloadColor,
                    label = tr("下载", "Download"),
                    value = if (rateAvailable) formatRate((network.rxBytesPerSec ?: 0L).toDouble()) else "—",
                )
                LegendItem(
                    color = uploadColor,
                    label = tr("上传", "Upload"),
                    value = if (rateAvailable) formatRate((network.txBytesPerSec ?: 0L).toDouble()) else "—",
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            LiveChart(
                series = if (network.supported) {
                    listOf(
                        ChartSeries(
                            values = state.history.networkRx,
                            color = downloadColor,
                            filled = true,
                            label = tr("下载", "Download"),
                        ),
                        ChartSeries(
                            values = state.history.networkTx,
                            color = uploadColor,
                            filled = false,
                            label = tr("上传", "Upload"),
                        ),
                    )
                } else {
                    emptyList()
                },
                axisFormatter = { formatAxisRate(it) },
                autoFloor = 64f * 1024f,
                emptyText = if (!network.supported) {
                    tr("此设备不支持流量统计", "Traffic statistics are unsupported")
                } else {
                    tr("正在等待网络流量", "Waiting for network traffic")
                },
                chartDescription = tr(
                    "下载与上传速率最近 60 次采样双曲线图",
                    "Download and upload rates over the last 60 samples",
                ),
            )
        }

        SectionTitle(
            title = tr("网络详情", "Network details"),
            subtitle = tr(
                "TrafficStats 流量计数器与 ConnectivityManager 网络能力",
                "TrafficStats counters and ConnectivityManager capabilities",
            ),
        )
        val tiles = listOf(
            MemoryTile(
                Icons.Rounded.ArrowDownward,
                tr("下载速度", "Download speed"),
                if (rateAvailable) formatRate((network.rxBytesPerSec ?: 0L).toDouble()) else "—",
                tr("下行 · 相邻采样差值", "Downlink · delta between samples"),
                downloadColor,
            ),
            MemoryTile(
                Icons.Rounded.ArrowUpward,
                tr("上传速度", "Upload speed"),
                if (rateAvailable) formatRate((network.txBytesPerSec ?: 0L).toDouble()) else "—",
                tr("上行 · 相邻采样差值", "Uplink · delta between samples"),
                uploadColor,
            ),
            MemoryTile(
                Icons.Rounded.DataUsage,
                tr("本次会话下载", "Session download"),
                formatBytes(network.sessionRxBytes),
                tr("从本次启动 PerfMon 起累计", "Accumulated since PerfMon started"),
                downloadColor,
            ),
            MemoryTile(
                Icons.Rounded.DataUsage,
                tr("本次会话上传", "Session upload"),
                formatBytes(network.sessionTxBytes),
                tr("从本次启动 PerfMon 起累计", "Accumulated since PerfMon started"),
                uploadColor,
            ),
            MemoryTile(
                Icons.Rounded.Info,
                tr("开机以来流量", "Traffic since boot"),
                formatBytes(totalSinceBoot),
                tr(
                    "下载 ${formatBytes(network.totalRxBytes)} · 上传 ${formatBytes(network.totalTxBytes)}",
                    "Down ${formatBytes(network.totalRxBytes)} · up ${formatBytes(network.totalTxBytes)}",
                ),
                colors.primary,
            ),
            MemoryTile(
                networkIcon,
                tr("网络类型", "Network type"),
                transportText,
                if (!network.connected) {
                    tr("没有活动的默认网络", "No active default network")
                } else if (network.metered) {
                    tr("已连接 · 按流量计费", "Connected · metered")
                } else {
                    tr("已连接 · 不计费", "Connected · unmetered")
                },
                if (network.connected) downloadColor else colors.textTertiary,
            ),
            MemoryTile(
                Icons.Rounded.Speed,
                tr("系统估算链路带宽", "Estimated link bandwidth"),
                if (network.downstreamKbps != null || network.upstreamKbps != null) {
                    "↓ ${formatLinkKbps(network.downstreamKbps)}"
                } else {
                    "—"
                },
                if (network.downstreamKbps != null || network.upstreamKbps != null) {
                    tr(
                        "↑ ${formatLinkKbps(network.upstreamKbps)} · 系统估算值",
                        "↑ ${formatLinkKbps(network.upstreamKbps)} · system estimate",
                    )
                } else {
                    tr("系统未提供带宽估算", "No bandwidth estimate from the system")
                },
                colors.memory,
            ),
            MemoryTile(
                Icons.Rounded.CheckCircle,
                tr("计量方式", "Metering"),
                if (!network.connected) "—" else if (network.metered) {
                    tr("按流量计费", "Metered")
                } else {
                    tr("不限流量", "Unmetered")
                },
                tr("来自 NetworkCapabilities", "From NetworkCapabilities"),
                if (network.connected && network.metered) colors.warning else colors.success,
            ),
        )
        AdaptiveGrid(items = tiles, columns = if (wide) 4 else 2) { tile ->
            InfoTile(
                icon = tile.icon,
                label = tile.label,
                value = tile.value,
                supporting = tile.supporting,
                tint = tile.tint,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
            )
        }
        NoticeCard(
            title = tr("读数说明", "About these readings"),
            text = tr(
                "速率来自 TrafficStats 全体接口计数器的相邻采样差值；会话流量从本次启动应用起累计。系统估算的链路带宽只反映网络能力，并不等于当前实际吞吐量。",
                "Rates are deltas of TrafficStats all-interface counters between samples; session totals accumulate since this app process started. Estimated link bandwidth reflects network capability, not current throughput.",
            ),
        )
    }
}

/* ------------------------------------------------------------------------- */
/* Battery                                                                   */
/* ------------------------------------------------------------------------- */

@Composable
fun BatteryScreen(
    state: MonitorUiState,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    val snapshot = state.snapshot ?: return
    val battery = snapshot.battery
    val colors = LocalPerfColors.current
    val accent = colors.battery
    val severity = thermalSeverity(battery.thermalStatus)
    val thermalTint = when (severity) {
        0 -> colors.success
        1 -> colors.primary
        2 -> colors.storage
        else -> colors.danger
    }
    val temperatureTint = when {
        battery.temperatureC == null -> colors.textTertiary
        battery.temperatureC >= 45f -> colors.danger
        battery.temperatureC >= 40f -> colors.warning
        else -> accent
    }
    val healthTint = if (battery.health == BatteryManager.BATTERY_HEALTH_GOOD) colors.success else colors.warning
    val isCharging = battery.status == BatteryManager.BATTERY_STATUS_CHARGING ||
        battery.status == BatteryManager.BATTERY_STATUS_FULL
    val levelText = if (battery.levelPercent in 0..100) battery.levelPercent.toString() else "—"
    val supporting = buildString {
        append(batteryStatusText(battery.status))
        append(" · ")
        append(batteryPluggedText(battery.plugged))
        if (battery.powerW != null) {
            append(tr(" · 估算 ", " · est. "))
            append(formatPower(battery.powerW))
        }
    }

    ResourcePage(wide = wide, modifier = modifier) {
        PerfCard(modifier = Modifier.fillMaxWidth()) {
            HeroHeader(
                title = tr("电池电量", "Battery level"),
                icon = Icons.Rounded.BatteryChargingFull,
                accent = accent,
                badge = if (isCharging) tr("已接通电源", "Power connected") else tr("电池供电", "On battery"),
                badgeTint = accent,
            )
            Spacer(modifier = Modifier.height(10.dp))
            MetricValue(
                value = levelText,
                unit = if (levelText == "—") "" else "%",
                valueSize = 46.sp,
                unitSize = 18.sp,
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = supporting,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            ChartLegendRow {
                LegendItem(
                    color = accent,
                    label = tr("电池电量", "Battery level"),
                    value = if (levelText == "—") "—" else "$levelText%",
                )
                LegendItem(color = colors.textTertiary, label = tr("最近 60 次采样", "Last 60 samples"))
            }
            Spacer(modifier = Modifier.height(4.dp))
            LiveChart(
                series = listOf(
                    ChartSeries(
                        values = state.history.battery,
                        color = accent,
                        filled = true,
                        label = tr("电池电量", "Battery level"),
                    ),
                ),
                fixedMaximum = 100f,
                axisFormatter = { formatPercent(it, 0) },
                emptyText = tr("正在读取电池状态", "Reading battery status"),
                chartDescription = tr(
                    "电池电量百分比最近 60 次采样曲线，当前 ${if (levelText == "—") "未知" else "$levelText%"}",
                    "Battery level over the last 60 samples, now ${if (levelText == "—") "unknown" else "$levelText%"}",
                ),
            )
        }

        SectionTitle(
            title = tr("电池详情", "Battery details"),
            subtitle = tr(
                "系统电量广播、BatteryManager 与 Thermal API",
                "Battery broadcast, BatteryManager and Thermal API",
            ),
        )
        val tiles = listOf(
            BatteryTile(
                Icons.Rounded.BatteryChargingFull,
                tr("电源状态", "Power status"),
                batteryStatusText(battery.status),
                batteryPluggedText(battery.plugged),
                accent,
            ),
            BatteryTile(
                Icons.Rounded.Bolt,
                tr("估算功率", "Estimated power"),
                formatPower(battery.powerW),
                when {
                    battery.powerW == null -> tr("设备未提供可用的电流读数", "No usable current reading from the device")
                    isCharging -> tr("输入功率 · 电流 × 电压", "Input power · current × voltage")
                    else -> tr("放电功率 · 电流 × 电压", "Discharge power · current × voltage")
                },
                accent,
            ),
            BatteryTile(
                Icons.Rounded.Thermostat,
                tr("电池温度", "Battery temperature"),
                formatTemperature(battery.temperatureC),
                tr("来自系统电量广播", "From the system battery broadcast"),
                temperatureTint,
            ),
            BatteryTile(
                Icons.Rounded.BatteryChargingFull,
                tr("电池电压", "Battery voltage"),
                formatVoltage(battery.voltageMv),
                tr("BatteryManager 电压读数", "BatteryManager voltage reading"),
                colors.primary,
            ),
            BatteryTile(
                Icons.Rounded.CheckCircle,
                tr("电池健康", "Battery health"),
                batteryHealthText(battery.health),
                tr("系统电量广播", "System battery broadcast"),
                healthTint,
            ),
            BatteryTile(
                if (severity >= 2) Icons.Rounded.WarningAmber else Icons.Rounded.Thermostat,
                tr("热状态", "Thermal status"),
                thermalStatusText(battery.thermalStatus),
                tr("PowerManager 热状态 API", "PowerManager thermal status API"),
                thermalTint,
            ),
            BatteryTile(
                Icons.Rounded.Info,
                tr("电池技术", "Battery technology"),
                battery.technology ?: "—",
                tr("电芯化学类型", "Cell chemistry"),
                colors.memory,
            ),
            BatteryTile(
                Icons.Rounded.DataUsage,
                tr("剩余电荷", "Remaining charge"),
                formatChargeCounter(battery.chargeCounterUah),
                tr("电量计读数（厂商支持程度不同）", "Fuel-gauge reading (vendor support varies)"),
                colors.device,
            ),
        )
        AdaptiveGrid(items = tiles, columns = if (wide) 4 else 2) { tile ->
            InfoTile(
                icon = tile.icon,
                label = tile.label,
                value = tile.value,
                supporting = tile.supporting,
                tint = tile.tint,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
            )
        }
        NoticeCard(
            title = tr("关于电池读数", "About battery readings"),
            text = tr(
                "状态、温度、电压与健康度来自 Android 的系统电量广播；功率由 BatteryManager 的电流与电压估算。部分机型不提供电流读数或正负号定义不同，因此估算功率仅供参考，不用于充电控制。",
                "Status, temperature, voltage and health come from Android's battery broadcast; power is estimated from BatteryManager current and voltage. Some devices omit current or use different sign conventions, so estimated power is informational only and not for charge control.",
            ),
        )
    }
}

private data class BatteryTile(
    val icon: ImageVector,
    val label: String,
    val value: String,
    val supporting: String,
    val tint: Color,
)
