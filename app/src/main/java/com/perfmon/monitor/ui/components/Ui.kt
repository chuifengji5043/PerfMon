package com.perfmon.monitor.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.perfmon.monitor.ui.theme.LocalPerfColors
import com.perfmon.monitor.ui.tr

/**
 * The rounded, subtly outlined surface used for every primary card.
 */
@Composable
fun PerfCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalPerfColors.current
    val shape = RoundedCornerShape(24.dp)
    val border = BorderStroke(1.dp, colors.border.copy(alpha = 0.9f))
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = colors.surface,
            border = border,
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content,
            )
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = colors.surface,
            border = border,
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content,
            )
        }
    }
}

@Composable
fun IconBadge(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 19.dp,
    backgroundAlpha: Float = 0.13f,
) {
    Box(
        modifier = modifier
            .size(size)
            .background(tint.copy(alpha = backgroundAlpha), RoundedCornerShape(size / 3.2f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = tint,
        )
    }
}

@Composable
fun LivePill(
    sampling: Boolean,
    paused: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalPerfColors.current
    val (tint, label) = when {
        paused -> colors.warning to tr("已暂停", "Paused")
        sampling -> colors.success to tr("实时", "Live")
        else -> colors.textTertiary to tr("准备中", "Starting")
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.22f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(tint, CircleShape),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = tint,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun TagPill(
    text: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.19f)),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalPerfColors.current.textSecondary,
) {
    val colors = LocalPerfColors.current
    Surface(
        onClick = onClick,
        modifier = modifier.size(48.dp),
        shape = CircleShape,
        color = colors.surfaceMuted.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.8f)),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(20.dp),
                tint = tint,
            )
        }
    }
}

@Composable
fun BrandMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val corner = size.minDimension * 0.29f
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFF155575),
                    Color(0xFF3554AA),
                    Color(0xFF5B3B9A),
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            ),
            cornerRadius = CornerRadius(corner, corner),
        )
        // A soft highlight keeps the mark from feeling flat at small sizes.
        drawCircle(
            color = Color(0xFF6BD8FF).copy(alpha = 0.16f),
            radius = size.minDimension * 0.42f,
            center = Offset(size.width * 0.12f, size.height * 0.02f),
        )
        val unit = size.minDimension / 108f
        val strokeWidth = 5.8f * unit
        val points = listOf(
            Offset(25f, 62f),
            Offset(38f, 62f),
            Offset(46f, 41f),
            Offset(57f, 74f),
            Offset(66f, 50f),
            Offset(84f, 50f),
        ).map { Offset(it.x * unit, it.y * unit) }
        val pulse = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (index in 1 until points.size) {
                lineTo(points[index].x, points[index].y)
            }
        }
        drawPath(
            path = pulse,
            color = Color(0xFFF6FBFF),
            style = Stroke(
                width = strokeWidth,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
        drawCircle(
            color = Color(0xFF43DDB1),
            radius = 4.4f * unit,
            center = points.first(),
        )
        drawCircle(
            color = Color(0xFF62C8FF).copy(alpha = 0.35f),
            radius = 10f * unit,
            center = points.last(),
        )
        drawCircle(
            color = Color(0xFF62C8FF),
            radius = 5.5f * unit,
            center = points.last(),
        )
    }
}

@Composable
fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = LocalPerfColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary,
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(10.dp))
            trailing()
        }
    }
}

@Composable
fun InfoTile(
    icon: ImageVector,
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    valueSize: TextUnit = 17.sp,
) {
    val colors = LocalPerfColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = colors.tile,
        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.72f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = tint,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = valueSize,
                    lineHeight = valueSize * 1.34f,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (!supporting.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.labelSmall.copy(lineHeight = 15.sp),
                    color = colors.textTertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * A lightweight equal-height grid. Columns fill the width; an incomplete last
 * row leaves transparent placeholder space so the tiles keep their width.
 */
@Composable
fun <T> AdaptiveGrid(
    items: List<T>,
    columns: Int,
    modifier: Modifier = Modifier,
    spacing: Dp = 12.dp,
    itemContent: @Composable (T) -> Unit,
) {
    val columnCount = columns.coerceAtLeast(1)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        items.chunked(columnCount).forEach { rowItems ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(androidx.compose.foundation.layout.IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(spacing),
            ) {
                rowItems.forEach { item ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        itemContent(item)
                    }
                }
                repeat(columnCount - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun SegmentedBar(
    usedPercent: Float,
    usedColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 10.dp,
) {
    val colors = LocalPerfColors.current
    val track = colors.surfaceMuted
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
    ) {
        val radius = size.height / 2f
        val rounded = Path().apply {
            addRoundRect(
                RoundRect(
                    rect = Rect(0f, 0f, size.width, size.height),
                    cornerRadius = CornerRadius(radius, radius),
                ),
            )
        }
        clipPath(rounded) {
            drawRect(color = track)
            val fraction = (usedPercent / 100f).takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
            if (fraction > 0f) {
                drawRect(
                    color = usedColor,
                    size = Size(size.width * fraction, size.height),
                )
                // A subtle gloss gives the fill a little depth without noise.
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.18f),
                            Color.Transparent,
                        ),
                        startY = 0f,
                        endY = size.height,
                    ),
                    size = Size(size.width * fraction, size.height),
                )
            }
        }
    }
}

@Composable
fun LegendItem(
    color: Color,
    label: String,
    modifier: Modifier = Modifier,
    value: String? = null,
) {
    val colors = LocalPerfColors.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(color, CircleShape),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
            maxLines = 1,
        )
        if (value != null) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textPrimary,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun NoticeCard(
    text: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    icon: ImageVector = Icons.Rounded.Info,
    tint: Color = LocalPerfColors.current.primary,
) {
    val colors = LocalPerfColors.current
    // Keep pseudo-paths such as /proc/stat on one line instead of letting the
    // Chinese line breaker split after the slash.
    val readableText = text.replace("/proc/", "\u2060/\u2060proc\u2060/\u2060")
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = tint.copy(alpha = if (colors.isDark) 0.075f else 0.06f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.17f)),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(17.dp),
                tint = tint,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                if (title != null) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                }
                Text(
                    text = readableText,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                    color = colors.textSecondary,
                )
            }
        }
    }
}

@Composable
fun PrivacyFooter(modifier: Modifier = Modifier) {
    val colors = LocalPerfColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .background(colors.success, CircleShape),
        )
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = tr(
                "数据仅在本机实时计算 · 无网络权限 · 不保存历史",
                "Computed on-device · No network permission · No history stored",
            ),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textTertiary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
fun MetricValue(
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
    valueSize: TextUnit = 50.sp,
    unitSize: TextUnit = 19.sp,
) {
    val colors = LocalPerfColors.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = valueSize,
                lineHeight = valueSize * 1.06f,
            ),
            color = colors.textPrimary,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = unit,
            modifier = Modifier.padding(bottom = (valueSize.value * 0.13f).dp),
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = unitSize,
                fontWeight = FontWeight.Medium,
            ),
            color = colors.textSecondary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun ActionChip(
    text: String,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalPerfColors.current.primary,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { role = Role.Button },
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.21f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = tint,
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = tint,
                maxLines = 1,
            )
        }
    }
}
