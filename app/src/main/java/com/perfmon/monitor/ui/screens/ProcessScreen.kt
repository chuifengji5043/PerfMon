package com.perfmon.monitor.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.perfmon.monitor.data.ProcessSample
import com.perfmon.monitor.data.formatBytes
import com.perfmon.monitor.data.formatClockTime
import com.perfmon.monitor.data.formatPercent
import com.perfmon.monitor.ui.MonitorUiState
import com.perfmon.monitor.ui.components.IconBadge
import com.perfmon.monitor.ui.components.PerfCard
import com.perfmon.monitor.ui.components.SectionTitle
import com.perfmon.monitor.ui.components.TagPill
import com.perfmon.monitor.ui.isEnglishContent
import com.perfmon.monitor.ui.theme.LocalPerfColors
import com.perfmon.monitor.ui.tr

private const val MAX_VISIBLE_PROCESSES = 60

/**
 * Root-only process list. It only becomes reachable when su access is granted;
 * CPU percentages are deltas of /proc/<pid>/stat counters.
 */
@Composable
fun ProcessScreen(
    state: MonitorUiState,
    modifier: Modifier = Modifier,
) {
    val colors = LocalPerfColors.current
    val snapshot = state.rootProcesses
    var sortByCpu by rememberSaveable { mutableStateOf(true) }
    val sorted = snapshot?.let { list ->
        if (sortByCpu) {
            list.processes.sortedWith(
                compareByDescending<ProcessSample> { it.cpuPercent ?: -1f }
                    .thenByDescending { it.rssBytes },
            )
        } else {
            list.processes.sortedByDescending { it.rssBytes }
        }
    }.orEmpty()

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
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column {
                Text(
                    text = tr("进程", "Processes"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = if (snapshot == null) {
                        tr("正在通过 Root 读取进程列表…", "Reading the process list via root…")
                    } else {
                        tr(
                            "Root 读取 · 共 ${snapshot.totalCount} 个进程 · 更新于 ${formatClockTime(snapshot.updatedAtMs)}",
                            "Read via root · ${snapshot.totalCount} processes · updated ${formatClockTime(snapshot.updatedAtMs)}",
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary,
                )
            }

            if (snapshot == null) {
                PerfCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = colors.primary,
                            strokeWidth = 2.5.dp,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = tr("正在建立进程列表", "Building process list"),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tr(
                                    "首次读取用于建立 CPU 时间基线，约需数秒。",
                                    "The first scan establishes the CPU time baseline and takes a few seconds.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textTertiary,
                            )
                        }
                    }
                }
                return@Column
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProcessSortChip(
                        label = tr("按 CPU", "By CPU"),
                        icon = Icons.Rounded.Bolt,
                        selected = sortByCpu,
                        onClick = { sortByCpu = true },
                        modifier = Modifier.testTag("process_sort_cpu"),
                    )
                    ProcessSortChip(
                        label = tr("按内存", "By memory"),
                        icon = Icons.Rounded.Memory,
                        selected = !sortByCpu,
                        onClick = { sortByCpu = false },
                        modifier = Modifier.testTag("process_sort_memory"),
                    )
                }
                TagPill(text = "Root", tint = colors.success)
            }

            SectionTitle(
                title = tr("进程列表", "Process list"),
                subtitle = tr(
                    "CPU 为占全部核心总容量的比例，内存为常驻集（RSS）",
                    "CPU is a share of total capacity; memory is resident set size (RSS)",
                ),
            )

            PerfCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tr("进程 / PID", "Process / PID"),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = tr("CPU 占比", "CPU share"),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary,
                    )
                    Spacer(modifier = Modifier.width(20.dp))
                    Text(
                        text = tr("内存", "Memory"),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary,
                    )
                }
                val visible = sorted.take(MAX_VISIBLE_PROCESSES)
                visible.forEachIndexed { index, process ->
                    HorizontalDivider(color = colors.border.copy(alpha = 0.5f))
                    ProcessRow(
                        process = process,
                        sortByCpu = sortByCpu,
                        index = index,
                    )
                }
            }

            Text(
                text = tr(
                    "显示前 ${minOf(MAX_VISIBLE_PROCESSES, sorted.size)} 项，共 ${snapshot.totalCount} 个进程 · 约每 5 秒刷新",
                    "Showing top ${minOf(MAX_VISIBLE_PROCESSES, sorted.size)} of ${snapshot.totalCount} processes · refreshes about every 5 s",
                ),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ProcessRow(
    process: ProcessSample,
    sortByCpu: Boolean,
    index: Int,
) {
    val colors = LocalPerfColors.current
    val accent = when {
        sortByCpu && (process.cpuPercent ?: 0f) >= 20f -> colors.warning
        else -> colors.device
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(
            icon = if (sortByCpu) Icons.Rounded.Bolt else Icons.Rounded.Memory,
            tint = accent,
            size = 34.dp,
            iconSize = 17.dp,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = process.name,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "PID ${process.pid} · UID ${process.uid}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
                maxLines = 1,
            )
        }
        Text(
            text = process.cpuPercent?.let { formatPercent(it, 1) } ?: "—",
            style = MaterialTheme.typography.labelLarge,
            color = if ((process.cpuPercent ?: 0f) >= 20f) colors.warning else colors.textPrimary,
            maxLines = 1,
            modifier = Modifier.width(64.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = formatBytes(process.rssBytes),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 1,
            modifier = Modifier.width(68.dp),
        )
    }
}

@Composable
private fun ProcessSortChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalPerfColors.current
    val tint = if (selected) colors.primary else colors.textSecondary
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = if (selected) colors.primary.copy(alpha = 0.12f) else colors.surfaceMuted,
        border = BorderStroke(
            1.dp,
            if (selected) colors.primary.copy(alpha = 0.28f) else colors.border.copy(alpha = 0.8f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = tint,
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = tint,
                maxLines = 1,
            )
        }
    }
}
