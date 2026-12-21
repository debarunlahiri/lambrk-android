package com.lambrk.android.ui.components.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lambrk.android.ui.theme.Lambrk
import kotlin.math.roundToInt

/** One series per chart, so one hue: a blue stepped for the surface it sits on. */
@Composable
private fun seriesColor(): Color = if (Lambrk.colors.background.luminance() < 0.5f) Color(0xFF3987E5) else Color(0xFF2A78D6)

/** Which of [count] slots a finger at [x] is over. */
private fun slot(x: Float, width: Int, count: Int) = ((x / width) * count).toInt().coerceIn(0, count - 1)

/**
 * A bar per day. Touch or slide across it to read a day; the reading sits above the plot, so no number
 * has to be printed on every bar.
 */
@Composable
fun DailyBars(values: List<Float>, labels: List<String>, format: (Float) -> String, description: String) {
    val c = Lambrk.colors
    val color = seriesColor()
    var picked by remember(values) { mutableIntStateOf(values.lastIndex) }
    val top = values.maxOrNull()?.takeIf { it > 0f } ?: 1f
    Row(Modifier.fillMaxWidth()) {
        Text(labels.getOrElse(picked) { "" }, color = c.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(format(values.getOrElse(picked) { 0f }), fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.height(8.dp))
    Canvas(
        Modifier.fillMaxWidth().height(140.dp)
            .semantics { contentDescription = "$description. " + labels.zip(values).joinToString { "${it.first} ${format(it.second)}" } }
            .pointerInput(values) { detectTapGestures { picked = slot(it.x, size.width, values.size) } }
            .pointerInput(values) {
                detectHorizontalDragGestures { change, _ ->
                    picked = slot(change.position.x, size.width, values.size)
                }
            },
    ) {
        val grid = c.border
        for (i in 0..2) drawLine(grid, Offset(0f, size.height * i / 2), Offset(size.width, size.height * i / 2), 1.dp.toPx())
        val step = size.width / values.size
        // A gap of the surface between neighbours, and bars no fatter than needed.
        val width = minOf(step - 2.dp.toPx(), 18.dp.toPx())
        val radius = CornerRadius(4.dp.toPx())
        values.forEachIndexed { i, value ->
            if (value <= 0f) return@forEachIndexed
            val height = maxOf(size.height * value / top, 2.dp.toPx())
            val bar = Path().apply {
                // Rounded at the data end only; square on the baseline.
                addRoundRect(
                    RoundRect(
                        left = step * i + (step - width) / 2,
                        top = size.height - height,
                        right = step * i + (step + width) / 2,
                        bottom = size.height,
                        topLeftCornerRadius = radius,
                        topRightCornerRadius = radius,
                    ),
                )
            }
            drawPath(bar, color.copy(alpha = if (i == picked) 1f else 0.55f))
        }
    }
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth()) {
        Text(labels.firstOrNull().orEmpty(), color = c.muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
        Text(labels.lastOrNull().orEmpty(), color = c.muted, style = MaterialTheme.typography.labelSmall)
    }
}

/** How many were still watching at each point of the video: [shares] run from its start to its end, 0 to 1. */
@Composable
fun RetentionCurve(shares: List<Float>, timeAt: (Float) -> String) {
    val c = Lambrk.colors
    val color = seriesColor()
    var picked by remember(shares) { mutableIntStateOf(shares.lastIndex) }
    fun nearest(x: Float, width: Int) = ((x / width) * shares.lastIndex).roundToInt().coerceIn(0, shares.lastIndex)
    Row(Modifier.fillMaxWidth()) {
        Text(
            "At ${timeAt(picked.toFloat() / shares.lastIndex)}",
            color = c.muted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        Text("${(shares[picked] * 100).roundToInt()}% watching", fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.height(10.dp))
    Canvas(
        Modifier.fillMaxWidth().height(130.dp)
            .semantics {
                contentDescription =
                    "Share of viewers still watching, from " + "${(shares.first() * 100).roundToInt()}% at the start to ${(shares.last() * 100).roundToInt()}% at the end"
            }
            .pointerInput(shares) { detectTapGestures { picked = nearest(it.x, size.width) } }
            .pointerInput(shares) { detectHorizontalDragGestures { change, _ -> picked = nearest(change.position.x, size.width) } },
    ) {
        for (i in 0..2) drawLine(c.border, Offset(0f, size.height * i / 2), Offset(size.width, size.height * i / 2), 1.dp.toPx())
        fun point(i: Int) = Offset(size.width * i / shares.lastIndex, size.height * (1f - shares[i].coerceIn(0f, 1f)))
        val line = Path().apply {
            moveTo(point(0).x, point(0).y)
            for (i in 1..shares.lastIndex) lineTo(point(i).x, point(i).y)
        }
        val area = Path().apply {
            addPath(line)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(area, color.copy(alpha = 0.12f))
        drawPath(line, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val at = point(picked)
        drawLine(c.muted, Offset(at.x, 0f), Offset(at.x, size.height), 1.dp.toPx())
        // Ringed in the surface colour so it stays clear over the line.
        drawCircle(c.surface, 6.dp.toPx(), at)
        drawCircle(color, 4.dp.toPx(), at)
    }
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth()) {
        Text("Start", color = c.muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
        Text("End", color = c.muted, style = MaterialTheme.typography.labelSmall)
    }
}
