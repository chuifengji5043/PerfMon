package com.perfmon.monitor.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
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
import com.perfmon.monitor.BuildConfig
import com.perfmon.monitor.data.DeviceFacts
import com.perfmon.monitor.data.RootAccessState
import com.perfmon.monitor.data.formatBytes
import com.perfmon.monitor.data.formatPercent
import com.perfmon.monitor.ui.MonitorUiState
import com.perfmon.monitor.ui.PerfMonActions
import com.perfmon.monitor.ui.RootStatusSummary
import com.perfmon.monitor.ui.components.AdaptiveGrid
import com.perfmon.monitor.ui.components.BrandMark
import com.perfmon.monitor.ui.components.IconBadge
import com.perfmon.monitor.ui.components.InfoTile
import com.perfmon.monitor.ui.components.NoticeCard
import com.perfmon.monitor.ui.components.PerfCard
import com.perfmon.monitor.ui.components.SectionTitle
import com.perfmon.monitor.ui.components.TagPill
import com.perfmon.monitor.ui.theme.LocalPerfColors
import com.perfmon.monitor.ui.tr
import kotlin.math.max
import kotlin.math.min

private enum class CapabilityState {
    AVAILABLE,
    RESTRICTED,
    UNAVAILABLE,
}

private data class CapabilityItem(
    val title: String,
    val detail: String,
    val state: CapabilityState,
)

private data class DeviceTile(
    val icon: ImageVector,
    val label: String,
    val value: String,
    val supporting: String,
    val tint: Color,
)

@Composable
fun DeviceScreen(
    state: MonitorUiState,
    wide: Boolean,
    actions: PerfMonActions,
    modifier: Modifier = Modifier,
) {
    val snapshot = state.snapshot ?: return
    val device = snapshot.device
    val memory = snapshot.memory
    val storage = snapshot.storage
    val cpu = snapshot.cpu
    val network = snapshot.network
    val colors = LocalPerfColors.current
    val scrollState = rememberScrollState()
    val displayWidth = min(device.displayWidthPx, device.displayHeightPx)
    val displayHeight = max(device.displayWidthPx, device.displayHeightPx)
    val rootActive = state.rootStatus.state == RootAccessState.GRANTED
    val rootDetailReadable = rootActive && (memory.cachedBytes != null || memory.swapTotalBytes != null)
    val diskIoAvailable = storage.readBytesPerSec != null || storage.writeBytesPerSec != null
    val thermalZonesAvailable = cpu.thermalZones.isNotEmpty()
    val frequenciesAvailable = cpu.frequencyAvailable || cpu.maxFrequencyKhz != null

    val capabilities = listOf(
        CapabilityItem(
            title = tr("全局 CPU 利用率", "Global CPU utilization"),
            detail = when {
                rootActive && cpu.globalStatsAvailable ->
                    tr("通过 Root 读取 /proc/stat 与每核数据", "/proc/stat and per-core data read via root")
                cpu.globalStatsAvailable ->
                    tr("/proc/stat 可读，显示全机统计", "/proc/stat readable; showing system-wide stats")
                else ->
                    tr("/proc/stat 受限，改用本应用 CPU 占用", "/proc/stat restricted; using app CPU usage instead")
            },
            state = if (cpu.globalStatsAvailable) CapabilityState.AVAILABLE else CapabilityState.RESTRICTED,
        ),
        CapabilityItem(
            title = tr("CPU 核心频率", "CPU core frequencies"),
            detail = when {
                rootActive && frequenciesAvailable ->
                    tr("通过 Root 读取 sysfs 实时频率", "Live sysfs frequencies read via root")
                frequenciesAvailable ->
                    tr("通过 sysfs cpufreq 读取实时频率", "Live frequencies from sysfs cpufreq")
                else ->
                    tr("此设备未公开频率节点", "Frequency nodes are not exposed on this device")
            },
            state = if (frequenciesAvailable) CapabilityState.AVAILABLE else CapabilityState.RESTRICTED,
        ),
        CapabilityItem(
            title = tr("内存总量与可用量", "Total and available memory"),
            detail = tr("ActivityManager.MemoryInfo 公开 API", "ActivityManager.MemoryInfo public API"),
            state = CapabilityState.AVAILABLE,
        ),
        CapabilityItem(
            title = tr("缓存与交换空间", "Cache and swap space"),
            detail = when {
                rootDetailReadable ->
                    tr("通过 Root 读取 /proc/meminfo", "/proc/meminfo read via root")
                device.memoryDetailReadable ->
                    tr("/proc/meminfo 可读", "/proc/meminfo readable")
                else ->
                    tr("/proc/meminfo 被系统限制", "/proc/meminfo restricted by the system")
            },
            state = if (device.memoryDetailReadable || rootDetailReadable) {
                CapabilityState.AVAILABLE
            } else {
                CapabilityState.RESTRICTED
            },
        ),
        CapabilityItem(
            title = tr("存储容量", "Storage capacity"),
            detail = tr("StatFs（数据分区）", "StatFs (data partition)"),
            state = CapabilityState.AVAILABLE,
        ),
        CapabilityItem(
            title = tr("磁盘实时读写", "Live disk read/write"),
            detail = when {
                rootActive && diskIoAvailable ->
                    tr("通过 Root 读取 /proc/diskstats 全盘吞吐", "Whole-disk throughput via root /proc/diskstats")
                rootActive ->
                    tr("Root 已启用，但未读到物理磁盘计数器", "Root active, but no physical disk counters were found")
                else ->
                    tr("需要 Root；无特权模式不提供磁盘吞吐", "Requires root; disk throughput is unavailable without it")
            },
            state = when {
                diskIoAvailable -> CapabilityState.AVAILABLE
                rootActive -> CapabilityState.UNAVAILABLE
                else -> CapabilityState.RESTRICTED
            },
        ),
        CapabilityItem(
            title = tr("网络吞吐", "Network throughput"),
            detail = if (network.supported) {
                tr("TrafficStats 全体接口流量计数器", "TrafficStats all-interface traffic counters")
            } else {
                tr("当前系统不提供 TrafficStats", "TrafficStats is unavailable on this system")
            },
            state = if (network.supported) CapabilityState.AVAILABLE else CapabilityState.UNAVAILABLE,
        ),
        CapabilityItem(
            title = tr("电池、温度与热状态", "Battery, temperature and thermal state"),
            detail = tr(
                "系统电量广播、BatteryManager 与热状态 API",
                "Battery broadcast, BatteryManager and thermal status API",
            ),
            state = CapabilityState.AVAILABLE,
        ),
        CapabilityItem(
            title = tr("热传感器温度", "Thermal sensor temperatures"),
            detail = when {
                thermalZonesAvailable ->
                    tr("通过 Root 读取 sysfs 热区", "sysfs thermal zones read via root")
                rootActive ->
                    tr("Root 已启用，但未发现可读热区", "Root active, but no readable thermal zones were found")
                else ->
                    tr("授予 Root 后可读取芯片与机身热区", "Grant root to read chip and device thermal zones")
            },
            state = when {
                thermalZonesAvailable -> CapabilityState.AVAILABLE
                rootActive -> CapabilityState.UNAVAILABLE
                else -> CapabilityState.RESTRICTED
            },
        ),
        CapabilityItem(
            title = tr("其他应用进程与资源", "Other app processes and resources"),
            detail = if (rootActive) {
                tr(
                    "通过 Root 枚举 /proc 进程与 CPU 时间",
                    "/proc processes and CPU time enumerated via root",
                )
            } else {
                tr(
                    "受 Android 沙箱保护；授予 Root 后可查看",
                    "Protected by the Android sandbox; grant root to view",
                )
            },
            state = if (rootActive) CapabilityState.AVAILABLE else CapabilityState.RESTRICTED,
        ),
    )
    val capabilityCount = capabilities.count { it.state == CapabilityState.AVAILABLE }

    val tiles = listOf(
        DeviceTile(
            Icons.Rounded.Smartphone,
            tr("设备型号", "Device model"),
            "${device.manufacturer} ${device.model}",
            tr("制造商与型号", "Manufacturer and model"),
            colors.device,
        ),
        DeviceTile(
            Icons.Rounded.Info,
            tr("系统版本", "OS version"),
            "Android ${device.androidRelease}",
            "API ${device.sdkInt}",
            colors.primary,
        ),
        DeviceTile(
            Icons.Rounded.Shield,
            tr("安全更新", "Security update"),
            device.securityPatch,
            tr("系统安全补丁级别", "System security patch level"),
            colors.success,
        ),
        DeviceTile(
            Icons.Rounded.Memory,
            tr("处理器", "Processor"),
            device.soc,
            tr("SoC / 处理器型号", "SoC / processor model"),
            colors.cpu,
        ),
        DeviceTile(
            Icons.Rounded.DeveloperBoard,
            tr("指令集架构", "Instruction set"),
            device.abis,
            tr("支持的原生 ABI", "Supported native ABIs"),
            colors.memory,
        ),
        DeviceTile(
            Icons.Rounded.Smartphone,
            tr("屏幕", "Display"),
            "$displayWidth × $displayHeight",
            tr("${device.densityDpi} dpi · 当前显示配置", "${device.densityDpi} dpi · current display"),
            colors.storage,
        ),
        DeviceTile(
            Icons.Rounded.DeveloperBoard,
            tr("内存容量", "Memory capacity"),
            formatBytes(memory.totalBytes),
            "MemoryInfo.totalMem",
            colors.memory,
        ),
        DeviceTile(
            Icons.Rounded.Storage,
            tr("存储容量", "Storage capacity"),
            formatBytes(storage.totalBytes),
            tr("数据分区总容量", "Total data partition capacity"),
            colors.storage,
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
                .widthIn(max = 1040.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = if (wide) 28.dp else 16.dp)
                .padding(top = if (wide) 16.dp else 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column {
                Text(
                    text = tr("设备与能力", "Device & capabilities"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = tr(
                        "本机信息与 PerfMon 可以读取的数据源",
                        "This device and the data sources PerfMon can read",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary,
                )
            }

            DeviceHero(device = device, state = state, wide = wide)

            SectionTitle(
                title = tr("Root 增强", "Root enhancements"),
                subtitle = tr(
                    "授权后读取全机 CPU、磁盘吞吐、热传感器与进程列表",
                    "Unlocks global CPU, disk throughput, thermal sensors and the process list after authorization",
                ),
            )
            RootStatusSummary(state = state, actions = actions)

            SectionTitle(
                title = tr("设备信息", "Device information"),
                subtitle = tr(
                    "来自 Android Build、资源与公开系统 API",
                    "From Android Build, resources and public system APIs",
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

            SectionTitle(
                title = tr("采样能力", "Sampling capabilities"),
                subtitle = tr(
                    "不同厂商 ROM 与 Root 状态会影响可读取的数据源",
                    "ROM restrictions and root state determine which data sources are available",
                ),
                trailing = {
                    TagPill(
                        text = tr(
                            "$capabilityCount / ${capabilities.size} 项开放",
                            "$capabilityCount / ${capabilities.size} available",
                        ),
                        tint = colors.primary,
                    )
                },
            )
            PerfCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 15.dp, vertical = 5.dp),
            ) {
                capabilities.forEachIndexed { index, item ->
                    CapabilityRow(item = item)
                    if (index != capabilities.lastIndex) {
                        HorizontalDivider(
                            color = colors.border.copy(alpha = 0.55f),
                            thickness = 1.dp,
                        )
                    }
                }
            }

            SectionTitle(
                title = tr("数据与隐私", "Data & privacy"),
                subtitle = tr(
                    "权限克制、读数透明、无需联网",
                    "Minimal permissions, transparent readings, no internet access",
                ),
            )
            NoticeCard(
                icon = Icons.Rounded.Shield,
                tint = colors.success,
                title = tr("只读、本地、不申请危险权限", "Read-only, local, no dangerous permissions"),
                text = tr(
                    "PerfMon 不联网，不申请存储、位置、电话或使用情况访问权限，也没有 INTERNET 权限。采样值只保存在本次运行的内存中，退出应用即清除。Root 增强是可选项：只有你在系统 Root 管理器中授权后，应用才会读取全机 CPU、磁盘吞吐、热传感器与进程列表；未授权时继续使用无特权数据，不伪造读数。",
                    "PerfMon has no internet access and does not request storage, location, phone or usage-access permissions. Samples live only in memory and disappear when the process exits. Root enhancements are optional: after you authorize su, the app reads global CPU, disk throughput, thermal sensors and the process list; otherwise it keeps using unprivileged data without inventing readings.",
                ),
            )
            PerfCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BrandMark(modifier = Modifier.size(38.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PerfMon ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tr(
                                "适配 Android 10 及以上 · 原生 Kotlin + Jetpack Compose",
                                "Android 10+ · Native Kotlin + Jetpack Compose",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textTertiary,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = colors.success,
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceHero(
    device: DeviceFacts,
    state: MonitorUiState,
    wide: Boolean,
) {
    val colors = LocalPerfColors.current
    val snapshot = state.snapshot ?: return
    PerfCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(17.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(
                icon = Icons.Rounded.Smartphone,
                tint = colors.device,
                size = 54.dp,
                iconSize = 28.dp,
            )
            Spacer(modifier = Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${device.manufacturer} ${device.model}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${device.soc} · Android ${device.androidRelease}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = colors.border.copy(alpha = 0.65f))
        Spacer(modifier = Modifier.height(13.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            DeviceHeroStat(
                label = tr("系统", "OS"),
                value = "Android ${device.androidRelease}",
                modifier = Modifier.weight(1f),
            )
            DeviceHeroStat(
                label = tr("逻辑核心", "Logical cores"),
                value = tr("${snapshot.cpu.logicalCores} 核", "${snapshot.cpu.logicalCores} cores"),
                modifier = Modifier.weight(1f),
            )
            DeviceHeroStat(
                label = tr("内存", "Memory"),
                value = formatBytes(snapshot.memory.totalBytes),
                modifier = Modifier.weight(1f),
            )
            if (wide) {
                DeviceHeroStat(
                    label = tr("内存占用", "Memory used"),
                    value = formatPercent(snapshot.memory.usagePercent, 0),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun DeviceHeroStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalPerfColors.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textTertiary,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CapabilityRow(item: CapabilityItem) {
    val colors = LocalPerfColors.current
    val (label, tint, icon) = when (item.state) {
        CapabilityState.AVAILABLE -> Triple(tr("可读取", "Readable"), colors.success, Icons.Rounded.CheckCircle)
        CapabilityState.RESTRICTED -> Triple(tr("受限", "Restricted"), colors.warning, Icons.Rounded.WarningAmber)
        CapabilityState.UNAVAILABLE -> Triple(tr("未开放", "Unavailable"), colors.textTertiary, Icons.Rounded.Info)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(
            icon = icon,
            tint = tint,
            size = 31.dp,
            iconSize = 16.dp,
            backgroundAlpha = 0.11f,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = item.detail,
                style = MaterialTheme.typography.labelSmall.copy(lineHeight = 15.sp),
                color = colors.textTertiary,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        TagPill(text = label, tint = tint)
    }
}
