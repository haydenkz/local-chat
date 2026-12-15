package com.llamacpp.mobile.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.llamacpp.mobile.ui.theme.LocalLlamaColors

/** Brand emblem (`>_` inside a minimal obsidian/paper rounded badge) for hero canvases and onboarding. */
@Composable
fun BrandEmblem(
    size: Dp = 52.dp,
    modifier: Modifier = Modifier,
) {
    val colors = LocalLlamaColors.current
    val bgBrush = if (colors.isDark) {
        Brush.linearGradient(listOf(Color(0xFF1F1F24), Color(0xFF111114)))
    } else {
        Brush.linearGradient(listOf(Color(0xFF232328), Color(0xFF121215)))
    }
    val emerald = Color(0xFF10B981)
    Surface(
        shape = RoundedCornerShape(size * 0.28f),
        border = BorderStroke(1.dp, if (colors.isDark) Color(0x28FFFFFF) else Color(0x22000000)),
        color = Color.Transparent,
        modifier = modifier.size(size),
    ) {
        Box(
            modifier = Modifier.background(bgBrush),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(size * 0.56f)) {
                val w = this.size.width
                val h = this.size.height
                val stroke = w * 0.135f
                val chevron = Path().apply {
                    moveTo(w * 0.14f, h * 0.24f)
                    lineTo(w * 0.44f, h * 0.50f)
                    lineTo(w * 0.14f, h * 0.76f)
                }
                drawPath(
                    path = chevron,
                    color = Color(0xFFF5F5F4),
                    style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawRoundRect(
                    color = emerald,
                    topLeft = Offset(w * 0.54f, h * 0.65f),
                    size = Size(w * 0.36f, stroke),
                    cornerRadius = CornerRadius(stroke / 2f, stroke / 2f),
                )
            }
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(36.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        if (!message.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun SectionCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalLlamaColors.current
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = colors.elevatedSurface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(1.dp, colors.border),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            if (title != null) {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
            }
            content()
        }
    }
}

@Composable
fun LabeledValue(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(116.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun InfoChip(
    text: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
) {
    val colors = LocalLlamaColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = if (accent) colors.accentSoft else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (accent) colors.statusOnline else MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun LlamaDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(color = LocalLlamaColors.current.border, modifier = modifier)
}
