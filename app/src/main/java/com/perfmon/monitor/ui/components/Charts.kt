package com.perfmon.monitor.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.perfmon.monitor.data.AxisScale
import com.perfmon.monitor.data.ResourceHistory
import com.perfmon.monitor.data.calculateBinaryAxisScale
import com.perfmon.monitor.ui.tr
import com.perfmon.monitor.ui.theme.LocalPerfColors
import kotlin.math.max

data class ChartSeries(
    val values: List<Float>,
    val color: Color,
    val filled: Boolean = false,
    val label: String = "",
)

/**
 * A live time-series chart built for a fixed window of the most recent samples.
 * New points enter at the right edge and the window fills from right to left
 * while data is still being collected.
 */
@Composable
fun LiveChart(
    series: List<ChartSeries>,
    modifier: Modifier = Modifier,
    fixedMaximum: Float? = null,
    axisFormatter: (Float) -> String,
    autoFloor: Float = 0f,
    capacity: Int = ResourceHistory.MAX_POINTS,
    height: Dp = 190.dp,
    emptyText: String? = null,
    chartDescription: String? = null,
) {
    val colors = LocalPerfColors.current
    val maxValue = series.flatMap { it.values }.maxOrNull() ?: 0f
    val scale: AxisScale = if (fixedMaximum != null && fixedMaximum > 0f) {
        AxisScale(
            maximum = fixedMaximum,
            step = fixedMaximum / 4f,
            ticks = (0..4).map { fixedMaximum * it / 4f },
        )
    } else {
        calculateBinaryAxisScale(maxValue, intervals = 4, floor = autoFloor)
    }
    val empty = series.all { it.values.isEmpty() }
    val resolvedEmptyText = emptyText ?: tr("正在等待采样数据", "Waiting for samples")
    val resolvedDescription = chartDescription
        ?: tr("最近 60 次采样的实时趋势图", "Live trend of the last 60 samples")
    val axisStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 9.5.sp,
        lineHeight = 12.sp,
    )
    val axisColor = colors.chartAxis

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(height),
        ) {
            Column(
                modifier = Modifier
                    .width(60.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.Start,
            ) {
                scale.ticks.asReversed().forEach { tick ->
                    Text(
                        text = axisFormatter(tick),
                        style = axisStyle,
                        color = axisColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .semantics { contentDescription = resolvedDescription },
                ) {
                    drawLiveChart(
                        series = series,
                        scale = scale,
                        capacity = capacity,
                        gridColor = colors.chartGrid,
                        dotInnerColor = colors.surface,
                    )
                }
                if (empty) {
                    Text(
                        text = resolvedEmptyText,
                        modifier = Modifier.align(Alignment.Center),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 66.dp, top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(tr("60 次前", "60 ago"), style = axisStyle, color = axisColor)
            Text(tr("30 次前", "30 ago"), style = axisStyle, color = axisColor)
            Text(tr("现在", "Now"), style = axisStyle, color = axisColor)
        }
    }
}

private fun DrawScope.drawLiveChart(
    series: List<ChartSeries>,
    scale: AxisScale,
    capacity: Int,
    gridColor: Color,
    dotInnerColor: Color,
) {
    val verticalInset = 7.dp.toPx()
    val horizontalInset = 4.dp.toPx()
    val plotTop = verticalInset
    val plotBottom = size.height - verticalInset
    val plotHeight = (plotBottom - plotTop).coerceAtLeast(1f)
    val plotLeft = horizontalInset
    val plotRight = size.width - horizontalInset
    val plotWidth = (plotRight - plotLeft).coerceAtLeast(1f)
    val gridStroke = 1.dp.toPx()
    val maximum = max(scale.maximum, 0.0001f)
    val tickCount = scale.ticks.size

    // Horizontal grid lines, one for every labelled tick.
    scale.ticks.forEachIndexed { index, _ ->
        val fraction = if (tickCount > 1) index.toFloat() / (tickCount - 1) else 0f
        val y = plotBottom - fraction * plotHeight
        drawLine(
            color = gridColor,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = gridStroke,
        )
    }
    // Quiet vertical guides divide the rolling window into five intervals.
    for (index in 1 until 5) {
        val x = size.width * index / 5f
        drawLine(
            color = gridColor.copy(alpha = 0.55f),
            start = Offset(x, plotTop),
            end = Offset(x, plotBottom),
            strokeWidth = gridStroke,
        )
    }

    val slotWidth = plotWidth / (capacity - 1).coerceAtLeast(1)
    fun pointsFor(values: List<Float>): List<Offset> {
        val visible = values.takeLast(capacity)
        val startSlot = capacity - visible.size
        return visible.mapIndexed { index, rawValue ->
            val value = if (rawValue.isFinite()) rawValue.coerceIn(0f, maximum) else 0f
            Offset(
                x = plotLeft + (startSlot + index) * slotWidth,
                y = plotBottom - (value / maximum) * plotHeight,
            )
        }
    }

    val allPoints = series.map { pointsFor(it.values) }

    // Soft area fills sit behind every line.
    series.forEachIndexed { index, item ->
        val points = allPoints[index]
        if (!item.filled || points.isEmpty()) return@forEachIndexed
        val area = Path().apply {
            moveTo(points.first().x, plotBottom)
            lineTo(points.first().x, points.first().y)
            for (pointIndex in 1 until points.size) {
                lineTo(points[pointIndex].x, points[pointIndex].y)
            }
            lineTo(points.last().x, plotBottom)
            close()
        }
        drawPath(
            path = area,
            brush = Brush.verticalGradient(
                colors = listOf(
                    item.color.copy(alpha = 0.34f),
                    item.color.copy(alpha = 0.14f),
                    item.color.copy(alpha = 0.0f),
                ),
                startY = plotTop,
                endY = plotBottom,
            ),
        )
    }

    // Crisp lines with a small glowing marker at the newest sample.
    series.forEachIndexed { index, item ->
        val points = allPoints[index]
        if (points.isEmpty()) return@forEachIndexed
        if (points.size > 1) {
            val line = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (pointIndex in 1 until points.size) {
                    lineTo(points[pointIndex].x, points[pointIndex].y)
                }
            }
            drawPath(
                path = line,
                color = item.color,
                style = Stroke(
                    width = 2.2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
        val last = points.last()
        drawCircle(
            color = item.color.copy(alpha = 0.18f),
            radius = 7.5.dp.toPx(),
            center = last,
        )
        drawCircle(
            color = item.color,
            radius = 3.6.dp.toPx(),
            center = last,
        )
        drawCircle(
            color = dotInnerColor,
            radius = 1.4.dp.toPx(),
            center = last,
        )
    }
}

/**
 * A compact, axis-free version of the live chart used inside overview cards.
 */
@Composable
fun MiniSparkline(
    values: List<Float>,
    color: Color,
    modifier: Modifier = Modifier,
    fixedMaximum: Float? = null,
    capacity: Int = ResourceHistory.MAX_POINTS,
    chartDescription: String? = null,
) {
    val colors = LocalPerfColors.current
    val resolvedDescription = chartDescription ?: tr("实时趋势缩略图", "Live sparkline")
    Canvas(
        modifier = modifier.semantics { contentDescription = resolvedDescription },
    ) {
        val dataMax = values.maxOrNull() ?: 0f
        val maximum = fixedMaximum?.takeIf { it > 0f }
            ?: calculateBinaryAxisScale(dataMax, intervals = 2, floor = 64f * 1024f).maximum
        val inset = 4.dp.toPx()
        val left = inset
        val right = size.width - inset
        val top = inset
        val bottom = size.height - inset * 0.5f
        val width = (right - left).coerceAtLeast(1f)
        val height = (bottom - top).coerceAtLeast(1f)

        // A quiet reference line makes even a flat occupancy chart readable.
        drawLine(
            color = colors.chartGrid.copy(alpha = 0.65f),
            start = Offset(0f, bottom),
            end = Offset(size.width, bottom),
            strokeWidth = 1.dp.toPx(),
        )

        val visible = values.takeLast(capacity)
        if (visible.isEmpty()) return@Canvas
        val slotWidth = width / (capacity - 1).coerceAtLeast(1)
        val startSlot = capacity - visible.size
        val points = visible.mapIndexed { index, raw ->
            val value = if (raw.isFinite()) raw.coerceIn(0f, maximum) else 0f
            Offset(
                x = left + (startSlot + index) * slotWidth,
                y = bottom - value / maximum * height,
            )
        }

        if (points.size > 1) {
            val area = Path().apply {
                moveTo(points.first().x, bottom)
                lineTo(points.first().x, points.first().y)
                for (index in 1 until points.size) {
                    lineTo(points[index].x, points[index].y)
                }
                lineTo(points.last().x, bottom)
                close()
            }
            drawPath(
                path = area,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        color.copy(alpha = 0.28f),
                        color.copy(alpha = 0f),
                    ),
                    startY = top,
                    endY = bottom,
                ),
            )
            val line = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (index in 1 until points.size) {
                    lineTo(points[index].x, points[index].y)
                }
            }
            drawPath(
                path = line,
                color = color,
                style = Stroke(
                    width = 1.8.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
        val last = points.last()
        drawCircle(color = color.copy(alpha = 0.22f), radius = 4.5.dp.toPx(), center = last)
        drawCircle(color = color, radius = 2.4.dp.toPx(), center = last)
    }
}
