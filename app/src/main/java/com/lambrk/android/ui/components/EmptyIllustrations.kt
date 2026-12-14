package com.lambrk.android.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.lambrk.android.ui.theme.Lambrk
import kotlin.math.PI
import kotlin.math.sin

/** Which line-art illustration an empty state shows. */
enum class EmptyArt { Posts, Notifications, Messages, Comments, Search, Bookmarks, People, Files, Explore, Generic }

private class ArtColors(val ink: Color, val paper: Color, val blob: Color, val soft: Color)

/**
 * Monochrome line-art illustration drawn with Canvas (no image assets), so it follows
 * light/dark mode. It floats gently and has twinkling sparkles around it.
 */
@Composable
fun EmptyIllustration(art: EmptyArt, modifier: Modifier = Modifier) {
    val c = Lambrk.colors
    val colors = ArtColors(ink = c.foreground, paper = c.card, blob = c.surface, soft = c.muted.copy(alpha = 0.45f))
    val motion = rememberInfiniteTransition(label = "emptyArt")
    val float by motion.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "float",
    )
    val clock by motion.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "clock",
    )

    Canvas(modifier.size(width = 200.dp, height = 150.dp)) {
        val u = size.minDimension / 150f // 1 design unit
        val center = Offset(size.width / 2f, size.height / 2f)

        // Soft blob + ground shadow
        drawCircle(colors.blob, radius = 60f * u, center = center)
        drawOval(
            colors.soft.copy(alpha = 0.25f),
            topLeft = Offset(center.x - 34f * u, center.y + 54f * u),
            size = Size(68f * u * (1f - 0.08f * float), 8f * u),
        )

        sparkle(center + Offset(-74f * u, -38f * u), 7f * u, twinkle(clock, 0f), colors.ink)
        sparkle(center + Offset(70f * u, -50f * u), 5f * u, twinkle(clock, 0.33f), colors.ink)
        sparkle(center + Offset(78f * u, 30f * u), 6f * u, twinkle(clock, 0.66f), colors.ink)
        dot(center + Offset(-66f * u, 36f * u), 2.5f * u, colors.soft)
        dot(center + Offset(52f * u, -66f * u), 2f * u, colors.soft)

        translate(top = float * 4f * u) {
            when (art) {
                EmptyArt.Posts -> posts(center, u, colors)
                EmptyArt.Notifications -> bell(center, u, colors, swing = sin(clock * 2 * PI).toFloat() * 10f)
                EmptyArt.Messages -> messages(center, u, colors)
                EmptyArt.Comments -> comments(center, u, colors)
                EmptyArt.Search -> search(center, u, colors)
                EmptyArt.Bookmarks -> bookmark(center, u, colors)
                EmptyArt.People -> people(center, u, colors)
                EmptyArt.Files -> folder(center, u, colors)
                EmptyArt.Explore -> compass(center, u, colors, spin = sin(clock * 2 * PI).toFloat() * 18f)
                EmptyArt.Generic -> tray(center, u, colors)
            }
        }
    }
}

// ─── Helpers ───

private fun twinkle(clock: Float, phase: Float): Float = 0.35f + 0.65f * ((sin((clock + phase) * 2 * PI) + 1) / 2).toFloat()

private fun DrawScope.line(u: Float) = Stroke(width = 3f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun DrawScope.dot(at: Offset, r: Float, color: Color) = drawCircle(color, r, at)

/** Four-point star. */
private fun DrawScope.sparkle(at: Offset, r: Float, alpha: Float, color: Color) {
    val p = Path().apply {
        moveTo(at.x, at.y - r)
        quadraticTo(at.x, at.y, at.x + r, at.y)
        quadraticTo(at.x, at.y, at.x, at.y + r)
        quadraticTo(at.x, at.y, at.x - r, at.y)
        quadraticTo(at.x, at.y, at.x, at.y - r)
        close()
    }
    drawPath(p, color.copy(alpha = alpha))
}

private fun DrawScope.card(topLeft: Offset, size: Size, radius: Float, u: Float, colors: ArtColors, fill: Color = colors.paper) {
    drawRoundRect(fill, topLeft, size, CornerRadius(radius))
    drawRoundRect(colors.ink, topLeft, size, CornerRadius(radius), style = line(u))
}

// ─── Illustrations ───

private fun DrawScope.posts(c: Offset, u: Float, k: ArtColors) {
    val w = 64f * u
    val h = 76f * u
    rotate(-12f, pivot = c) {
        card(Offset(c.x - w / 2 - 10f * u, c.y - h / 2 + 4f * u), Size(w, h), 10f * u, u, k, fill = k.blob)
    }
    rotate(7f, pivot = c) {
        val tl = Offset(c.x - w / 2 + 8f * u, c.y - h / 2 - 4f * u)
        card(tl, Size(w, h), 10f * u, u, k)
        // photo area
        val inner = Offset(tl.x + 8f * u, tl.y + 8f * u)
        val iw = w - 16f * u
        val ih = 44f * u
        drawRoundRect(k.blob, inner, Size(iw, ih), CornerRadius(6f * u))
        drawCircle(k.ink, 5f * u, Offset(inner.x + iw - 11f * u, inner.y + 11f * u))
        val m = Path().apply {
            moveTo(inner.x + 4f * u, inner.y + ih - 4f * u)
            lineTo(inner.x + iw * 0.38f, inner.y + ih * 0.42f)
            lineTo(inner.x + iw * 0.6f, inner.y + ih * 0.72f)
            lineTo(inner.x + iw * 0.74f, inner.y + ih * 0.55f)
            lineTo(inner.x + iw - 4f * u, inner.y + ih - 4f * u)
            close()
        }
        drawPath(m, k.ink)
        // caption lines
        drawLine(k.ink, Offset(inner.x, tl.y + h - 18f * u), Offset(inner.x + iw * 0.8f, tl.y + h - 18f * u), 3f * u, StrokeCap.Round)
        drawLine(k.soft, Offset(inner.x, tl.y + h - 10f * u), Offset(inner.x + iw * 0.5f, tl.y + h - 10f * u), 3f * u, StrokeCap.Round)
    }
}

private fun DrawScope.bell(c: Offset, u: Float, k: ArtColors, swing: Float) {
    val top = Offset(c.x, c.y - 38f * u)
    rotate(swing, pivot = top) {
        val body = Path().apply {
            moveTo(c.x - 34f * u, c.y + 18f * u)
            lineTo(c.x - 26f * u, c.y - 2f * u)
            cubicTo(c.x - 26f * u, c.y - 38f * u, c.x + 26f * u, c.y - 38f * u, c.x + 26f * u, c.y - 2f * u)
            lineTo(c.x + 34f * u, c.y + 18f * u)
            close()
        }
        drawPath(body, k.paper)
        drawPath(body, k.ink, style = line(u))
        card(Offset(c.x - 40f * u, c.y + 16f * u), Size(80f * u, 9f * u), 4.5f * u, u, k, fill = k.ink)
        drawCircle(k.ink, 7f * u, Offset(c.x, c.y + 33f * u))
        drawCircle(k.ink, 4f * u, top)
        drawLine(k.soft, Offset(c.x - 12f * u, c.y - 18f * u), Offset(c.x - 15f * u, c.y + 4f * u), 3f * u, StrokeCap.Round)
    }
    // ring waves
    val s = line(u)
    drawArc(k.ink, 200f, 50f, false, Offset(c.x - 62f * u, c.y - 40f * u), Size(40f * u, 50f * u), style = s)
    drawArc(k.ink, -70f, 50f, false, Offset(c.x + 22f * u, c.y - 40f * u), Size(40f * u, 50f * u), style = s)
}

private fun DrawScope.messages(c: Offset, u: Float, k: ArtColors) {
    // big bubble
    val tl = Offset(c.x - 50f * u, c.y - 36f * u)
    val big = Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(tl.x, tl.y, tl.x + 70f * u, tl.y + 46f * u, CornerRadius(14f * u)))
        moveTo(tl.x + 14f * u, tl.y + 44f * u)
        lineTo(tl.x + 8f * u, tl.y + 58f * u)
        lineTo(tl.x + 28f * u, tl.y + 45f * u)
    }
    drawPath(big, k.paper)
    drawPath(big, k.ink, style = line(u))
    drawLine(k.ink, Offset(tl.x + 12f * u, tl.y + 16f * u), Offset(tl.x + 54f * u, tl.y + 16f * u), 3f * u, StrokeCap.Round)
    drawLine(k.soft, Offset(tl.x + 12f * u, tl.y + 28f * u), Offset(tl.x + 40f * u, tl.y + 28f * u), 3f * u, StrokeCap.Round)
    // reply bubble (filled) with typing dots
    val r = Offset(c.x - 2f * u, c.y + 2f * u)
    drawRoundRect(k.ink, r, Size(56f * u, 34f * u), CornerRadius(14f * u))
    val tail = Path().apply {
        moveTo(r.x + 40f * u, r.y + 32f * u)
        lineTo(r.x + 52f * u, r.y + 44f * u)
        lineTo(r.x + 50f * u, r.y + 28f * u)
        close()
    }
    drawPath(tail, k.ink)
    for (i in 0..2) drawCircle(k.paper, 3.5f * u, Offset(r.x + 16f * u + i * 12f * u, r.y + 17f * u))
}

private fun DrawScope.comments(c: Offset, u: Float, k: ArtColors) {
    val tl = Offset(c.x - 44f * u, c.y - 34f * u)
    val bubble = Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(tl.x, tl.y, tl.x + 88f * u, tl.y + 58f * u, CornerRadius(16f * u)))
        moveTo(tl.x + 22f * u, tl.y + 56f * u)
        lineTo(tl.x + 16f * u, tl.y + 74f * u)
        lineTo(tl.x + 40f * u, tl.y + 57f * u)
    }
    drawPath(bubble, k.paper)
    drawPath(bubble, k.ink, style = line(u))
    listOf(0.78f to k.ink, 0.6f to k.soft, 0.4f to k.soft).forEachIndexed { i, (len, col) ->
        val y = tl.y + 16f * u + i * 13f * u
        drawLine(col, Offset(tl.x + 14f * u, y), Offset(tl.x + 14f * u + 60f * u * len, y), 3f * u, StrokeCap.Round)
    }
    drawCircle(k.ink, 13f * u, Offset(c.x + 44f * u, c.y + 30f * u))
    drawLine(k.paper, Offset(c.x + 38f * u, c.y + 30f * u), Offset(c.x + 50f * u, c.y + 30f * u), 3f * u, StrokeCap.Round)
    drawLine(k.paper, Offset(c.x + 44f * u, c.y + 24f * u), Offset(c.x + 44f * u, c.y + 36f * u), 3f * u, StrokeCap.Round)
}

private fun DrawScope.search(c: Offset, u: Float, k: ArtColors) {
    val lens = Offset(c.x - 8f * u, c.y - 8f * u)
    drawLine(k.ink, lens + Offset(24f * u, 24f * u), lens + Offset(50f * u, 50f * u), 12f * u, StrokeCap.Round)
    drawCircle(k.paper, 32f * u, lens)
    drawCircle(k.ink, 32f * u, lens, style = Stroke(5f * u))
    drawArc(k.soft, 200f, 70f, false, lens - Offset(22f * u, 22f * u), Size(44f * u, 44f * u), style = line(u))
    sparkle(lens + Offset(6f * u, 4f * u), 8f * u, 1f, k.ink)
}

private fun DrawScope.bookmark(c: Offset, u: Float, k: ArtColors) {
    val w = 56f * u
    val h = 78f * u
    val tl = Offset(c.x - w / 2, c.y - h / 2)
    val ribbon = Path().apply {
        moveTo(tl.x + 8f * u, tl.y)
        lineTo(tl.x + w - 8f * u, tl.y)
        quadraticTo(tl.x + w, tl.y, tl.x + w, tl.y + 8f * u)
        lineTo(tl.x + w, tl.y + h)
        lineTo(c.x, tl.y + h - 20f * u)
        lineTo(tl.x, tl.y + h)
        lineTo(tl.x, tl.y + 8f * u)
        quadraticTo(tl.x, tl.y, tl.x + 8f * u, tl.y)
        close()
    }
    drawPath(ribbon, k.paper)
    drawPath(ribbon, k.ink, style = line(u))
    // heart
    val hc = Offset(c.x, c.y - 10f * u)
    val heart = Path().apply {
        moveTo(hc.x, hc.y + 12f * u)
        cubicTo(hc.x - 22f * u, hc.y - 2f * u, hc.x - 10f * u, hc.y - 18f * u, hc.x, hc.y - 6f * u)
        cubicTo(hc.x + 10f * u, hc.y - 18f * u, hc.x + 22f * u, hc.y - 2f * u, hc.x, hc.y + 12f * u)
        close()
    }
    drawPath(heart, k.ink)
}

private fun DrawScope.people(c: Offset, u: Float, k: ArtColors) {
    fun person(at: Offset, scale: Float, fill: Color) {
        drawCircle(fill, 14f * u * scale, at - Offset(0f, 22f * u * scale))
        drawCircle(k.ink, 14f * u * scale, at - Offset(0f, 22f * u * scale), style = line(u))
        val tl = Offset(at.x - 26f * u * scale, at.y)
        val sz = Size(52f * u * scale, 52f * u * scale)
        drawArc(fill, 180f, 180f, true, tl, sz)
        drawArc(k.ink, 180f, 180f, true, tl, sz, style = line(u))
    }
    person(c + Offset(22f * u, 4f * u), 0.85f, k.paper)
    person(c + Offset(-14f * u, 14f * u), 1f, k.ink)
}

private fun DrawScope.folder(c: Offset, u: Float, k: ArtColors) {
    val tl = Offset(c.x - 46f * u, c.y - 30f * u)
    val back = Path().apply {
        moveTo(tl.x, tl.y + 8f * u)
        quadraticTo(tl.x, tl.y, tl.x + 8f * u, tl.y)
        lineTo(tl.x + 30f * u, tl.y)
        lineTo(tl.x + 38f * u, tl.y + 10f * u)
        lineTo(tl.x + 84f * u, tl.y + 10f * u)
        quadraticTo(tl.x + 92f * u, tl.y + 10f * u, tl.x + 92f * u, tl.y + 18f * u)
        lineTo(tl.x + 92f * u, tl.y + 60f * u)
        lineTo(tl.x, tl.y + 60f * u)
        close()
    }
    drawPath(back, k.blob)
    drawPath(back, k.ink, style = line(u))
    // a sheet peeking out
    card(Offset(tl.x + 18f * u, tl.y + 4f * u), Size(52f * u, 36f * u), 4f * u, u, k)
    card(Offset(tl.x - 4f * u, tl.y + 24f * u), Size(100f * u, 40f * u), 8f * u, u, k)
    drawLine(k.ink, Offset(c.x - 12f * u, tl.y + 44f * u), Offset(c.x + 12f * u, tl.y + 44f * u), 3f * u, StrokeCap.Round)
}

private fun DrawScope.compass(c: Offset, u: Float, k: ArtColors, spin: Float) {
    drawCircle(k.paper, 40f * u, c)
    drawCircle(k.ink, 40f * u, c, style = Stroke(4f * u))
    for (i in 0 until 4) {
        rotate(i * 90f, pivot = c) {
            drawLine(k.ink, Offset(c.x, c.y - 34f * u), Offset(c.x, c.y - 28f * u), 3f * u, StrokeCap.Round)
        }
    }
    rotate(35f + spin, pivot = c) {
        val north = Path().apply {
            moveTo(c.x, c.y - 26f * u); lineTo(c.x + 8f * u, c.y); lineTo(c.x - 8f * u, c.y); close()
        }
        val south = Path().apply {
            moveTo(c.x, c.y + 26f * u); lineTo(c.x + 8f * u, c.y); lineTo(c.x - 8f * u, c.y); close()
        }
        drawPath(north, k.ink)
        drawPath(south, k.paper)
        drawPath(south, k.ink, style = line(u))
    }
    drawCircle(k.ink, 4f * u, c)
}

private fun DrawScope.tray(c: Offset, u: Float, k: ArtColors) {
    val tl = Offset(c.x - 44f * u, c.y - 10f * u)
    card(Offset(c.x - 26f * u, c.y - 40f * u), Size(52f * u, 40f * u), 6f * u, u, k)
    drawLine(k.soft, Offset(c.x - 16f * u, c.y - 28f * u), Offset(c.x + 14f * u, c.y - 28f * u), 3f * u, StrokeCap.Round)
    val box = Path().apply {
        moveTo(tl.x, tl.y)
        lineTo(tl.x + 26f * u, tl.y)
        lineTo(tl.x + 32f * u, tl.y + 12f * u)
        lineTo(tl.x + 56f * u, tl.y + 12f * u)
        lineTo(tl.x + 62f * u, tl.y)
        lineTo(tl.x + 88f * u, tl.y)
        lineTo(tl.x + 88f * u, tl.y + 40f * u)
        lineTo(tl.x, tl.y + 40f * u)
        close()
    }
    drawPath(box, k.paper)
    drawPath(box, k.ink, style = line(u))
}
