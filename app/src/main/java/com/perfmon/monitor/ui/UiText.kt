package com.perfmon.monitor.ui

import android.os.BatteryManager
import android.os.PowerManager
import androidx.compose.runtime.Composable
import com.perfmon.monitor.data.NetworkTransport
import com.perfmon.monitor.data.RootAccessState
import com.perfmon.monitor.data.RootStatus
import com.perfmon.monitor.data.formatUptime
import com.perfmon.monitor.data.formatUptimeCompact

@Composable
fun intervalLabel(intervalMs: Long): String {
    val value = if (intervalMs % 1000L == 0L) {
        (intervalMs / 1000L).toString()
    } else {
        (intervalMs / 1000.0).toString()
    }
    return tr("$value 秒", "$value s")
}

@Composable
fun uptimeText(milliseconds: Long, compact: Boolean = false): String {
    val english = isEnglishContent()
    return if (compact) {
        formatUptimeCompact(milliseconds, english)
    } else {
        formatUptime(milliseconds, english)
    }
}

@Composable
fun transportLabel(transport: NetworkTransport): String = when (transport) {
    NetworkTransport.WIFI -> "Wi-Fi"
    NetworkTransport.CELLULAR -> tr("移动网络", "Mobile data")
    NetworkTransport.ETHERNET -> tr("以太网", "Ethernet")
    NetworkTransport.VPN -> "VPN"
    NetworkTransport.OTHER -> tr("其他网络", "Other network")
    NetworkTransport.NONE -> tr("未连接", "Not connected")
}

@Composable
fun batteryPluggedText(plugged: Int): String = when (plugged) {
    BatteryManager.BATTERY_PLUGGED_AC -> tr("交流电源", "AC power")
    BatteryManager.BATTERY_PLUGGED_USB -> tr("USB 电源", "USB power")
    BatteryManager.BATTERY_PLUGGED_WIRELESS -> tr("无线充电", "Wireless charging")
    // BatteryManager.BATTERY_PLUGGED_DOCK was added in API 33; the value is
    // stable, and writing the literal keeps the API 29 bytecode free of that
    // newer field reference.
    8 -> tr("底座电源", "Dock power")
    else -> tr("电池供电", "On battery")
}

@Composable
fun batteryStatusText(status: Int): String = when (status) {
    BatteryManager.BATTERY_STATUS_CHARGING -> tr("正在充电", "Charging")
    BatteryManager.BATTERY_STATUS_DISCHARGING -> tr("正在放电", "Discharging")
    BatteryManager.BATTERY_STATUS_FULL -> tr("已充满", "Full")
    BatteryManager.BATTERY_STATUS_NOT_CHARGING -> tr("未充电", "Not charging")
    else -> tr("状态未知", "Status unknown")
}

@Composable
fun batteryBriefStatus(status: Int): String = when (status) {
    BatteryManager.BATTERY_STATUS_CHARGING -> tr("充电中", "Charging")
    BatteryManager.BATTERY_STATUS_DISCHARGING -> tr("放电中", "Discharging")
    BatteryManager.BATTERY_STATUS_FULL -> tr("已充满", "Full")
    BatteryManager.BATTERY_STATUS_NOT_CHARGING -> tr("未充电", "Not charging")
    else -> tr("状态未知", "Unknown")
}

@Composable
fun batteryHealthText(health: Int): String = when (health) {
    BatteryManager.BATTERY_HEALTH_GOOD -> tr("良好", "Good")
    BatteryManager.BATTERY_HEALTH_OVERHEAT -> tr("过热", "Overheating")
    BatteryManager.BATTERY_HEALTH_DEAD -> tr("已损坏", "Dead")
    BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> tr("电压过高", "Over voltage")
    BatteryManager.BATTERY_HEALTH_COLD -> tr("温度过低", "Too cold")
    BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> tr("未知故障", "Unspecified failure")
    else -> tr("未知", "Unknown")
}

@Composable
fun thermalStatusText(status: Int): String = when (status) {
    PowerManager.THERMAL_STATUS_NONE -> tr("正常", "Normal")
    PowerManager.THERMAL_STATUS_LIGHT -> tr("轻微", "Light")
    PowerManager.THERMAL_STATUS_MODERATE -> tr("中等", "Moderate")
    PowerManager.THERMAL_STATUS_SEVERE -> tr("偏高", "Severe")
    PowerManager.THERMAL_STATUS_CRITICAL -> tr("严重", "Critical")
    PowerManager.THERMAL_STATUS_EMERGENCY -> tr("紧急", "Emergency")
    PowerManager.THERMAL_STATUS_SHUTDOWN -> tr("停机", "Shutdown")
    else -> tr("未知", "Unknown")
}

fun thermalSeverity(status: Int): Int = when (status) {
    PowerManager.THERMAL_STATUS_NONE -> 0
    PowerManager.THERMAL_STATUS_LIGHT -> 1
    PowerManager.THERMAL_STATUS_MODERATE -> 2
    PowerManager.THERMAL_STATUS_SEVERE -> 3
    PowerManager.THERMAL_STATUS_CRITICAL -> 4
    PowerManager.THERMAL_STATUS_EMERGENCY, PowerManager.THERMAL_STATUS_SHUTDOWN -> 5
    else -> 0
}

@Composable
fun rootStatusTitle(status: RootStatus): String {
    if (status.state == RootAccessState.DENIED && status.detail == "session_lost") {
        return tr("Root 会话已中断", "Root session ended")
    }
    return when (status.state) {
        RootAccessState.UNKNOWN -> tr("Root 尚未检测", "Root not checked yet")
        RootAccessState.CHECKING -> tr("等待 Root 授权", "Waiting for root grant")
        RootAccessState.GRANTED -> tr("Root 已启用", "Root active")
        RootAccessState.DENIED -> tr("Root 未授权", "Root not granted")
        RootAccessState.NOT_ROOT -> tr("未检测到 su", "No su binary found")
        RootAccessState.DISABLED -> tr("Root 增强已关闭", "Root enhancements off")
    }
}

@Composable
fun rootStatusDescription(status: RootStatus): String {
    if (status.state == RootAccessState.DENIED && status.detail == "session_lost") {
        return tr(
            "Root 会话已中断，已回退到普通采样；点击重新申请可恢复 Root 增强",
            "The root session ended and sampling fell back to normal. Request root again to restore enhancements.",
        )
    }
    return when (status.state) {
        RootAccessState.UNKNOWN -> tr("准备检查设备的 Root 能力", "Preparing to check root access")
        RootAccessState.CHECKING -> tr(
            "请在设备的 Root 管理器中允许 PerfMon；普通采样仍在继续",
            "Allow PerfMon in your root manager. Regular sampling continues.",
        )
        RootAccessState.GRANTED -> tr(
            "全机 CPU、磁盘吞吐、频率、热传感器与进程列表均已解锁",
            "Global CPU, disk throughput, frequencies, thermal sensors and the process list are unlocked",
        )
        RootAccessState.DENIED -> tr(
            "Root 授权被拒绝或超时；可重新申请",
            "Root was denied or timed out; you can request it again",
        )
        RootAccessState.NOT_ROOT -> tr(
            "未找到 su，应用继续以无特权模式运行",
            "No su binary found. PerfMon stays in unprivileged mode.",
        )
        RootAccessState.DISABLED -> tr(
            "可在设置中重新开启 Root 增强",
            "Turn root enhancements back on in Settings",
        )
    }
}
