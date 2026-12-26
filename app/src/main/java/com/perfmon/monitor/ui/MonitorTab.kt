package com.perfmon.monitor.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.perfmon.monitor.ui.theme.LocalPerfColors

enum class MonitorTab(val icon: ImageVector) {
    OVERVIEW(Icons.Rounded.SpaceDashboard),
    CPU(Icons.Rounded.Memory),
    MEMORY(Icons.Rounded.DeveloperBoard),
    STORAGE(Icons.Rounded.Storage),
    NETWORK(Icons.Rounded.SwapVert),
    BATTERY(Icons.Rounded.BatteryChargingFull),
    PROCESS(Icons.AutoMirrored.Rounded.List),
    DEVICE(Icons.Rounded.Smartphone),
}

/** Tabs available in the current root state; PROCESS only exists with root. */
fun visibleTabs(rootGranted: Boolean): List<MonitorTab> =
    if (rootGranted) MonitorTab.entries else MonitorTab.entries.filter { it != MonitorTab.PROCESS }

@Composable
fun MonitorTab.title(): String = when (this) {
    MonitorTab.OVERVIEW -> tr("性能概览", "Performance overview")
    MonitorTab.CPU -> tr("CPU 详情", "CPU details")
    MonitorTab.MEMORY -> tr("内存详情", "Memory details")
    MonitorTab.STORAGE -> tr("存储详情", "Storage details")
    MonitorTab.NETWORK -> tr("网络详情", "Network details")
    MonitorTab.BATTERY -> tr("电池详情", "Battery details")
    MonitorTab.PROCESS -> tr("进程", "Processes")
    MonitorTab.DEVICE -> tr("设备与能力", "Device & capabilities")
}

@Composable
fun MonitorTab.navLabel(): String = when (this) {
    MonitorTab.OVERVIEW -> tr("概览", "Overview")
    MonitorTab.CPU -> "CPU"
    MonitorTab.MEMORY -> tr("内存", "Memory")
    MonitorTab.STORAGE -> tr("存储", "Storage")
    MonitorTab.NETWORK -> tr("网络", "Network")
    MonitorTab.BATTERY -> tr("电池", "Battery")
    MonitorTab.PROCESS -> tr("进程", "Processes")
    MonitorTab.DEVICE -> tr("设备", "Device")
}

@Composable
fun MonitorTab.accent(): Color = when (this) {
    MonitorTab.OVERVIEW -> LocalPerfColors.current.primary
    MonitorTab.CPU -> LocalPerfColors.current.cpu
    MonitorTab.MEMORY -> LocalPerfColors.current.memory
    MonitorTab.STORAGE -> LocalPerfColors.current.storage
    MonitorTab.NETWORK -> LocalPerfColors.current.download
    MonitorTab.BATTERY -> LocalPerfColors.current.battery
    MonitorTab.PROCESS -> LocalPerfColors.current.device
    MonitorTab.DEVICE -> LocalPerfColors.current.device
}
