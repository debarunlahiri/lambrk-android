package com.lambrk.android.ui.components.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lambrk.android.domain.model.AiUsage
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.*
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.shared.*
import kotlinx.coroutines.flow.*

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = Lambrk.colors.muted,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 6.dp, top = 24.dp, bottom = 8.dp),
    )
}

/** A titled, rounded group of rows with hairline dividers between them. */
@Composable
internal fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    val c = Lambrk.colors
    val shape = RoundedCornerShape(20.dp)
    SectionLabel(title)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, c.border, shape),
    ) {
        // Every row draws a hairline on its top edge; shifting the column up 1dp hides the first row's.
        Column(Modifier.offset(y = (-1).dp), content = content)
    }
}

/** Hairline along the row's top edge, inset to line up with the text (not the icon tile). */
private fun Modifier.topHairline(color: Color): Modifier = drawBehind {
    val inset = 66.dp.toPx()
    drawLine(color, Offset(inset, 0.5.dp.toPx()), Offset(size.width, 0.5.dp.toPx()), strokeWidth = 1.dp.toPx())
}

/** Fixed-size icon tile so every row's text starts at the same x. */
@Composable
private fun IconTile(icon: ImageVector, danger: Boolean) {
    val c = Lambrk.colors
    Box(
        Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (danger) c.error.copy(alpha = 0.12f) else c.surface),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (danger) c.error else c.foreground, modifier = Modifier.size(17.dp)) }
}

@Composable
private fun RowText(title: String, subtitle: String?, danger: Boolean, modifier: Modifier = Modifier) {
    val c = Lambrk.colors
    Column(modifier) {
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (danger) c.error else c.foreground
        )
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.muted)
    }
}

/** The month's AI credits: how many are left, with a bar; basic replies take over when they run out. */
@Composable
internal fun ColumnScope.AiUsageRow(usage: AiUsage) {
    val c = Lambrk.colors
    val resets = runCatching {
        java.time.OffsetDateTime.parse(usage.resetsAt).atZoneSameInstant(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("d MMM"))
    }.getOrNull()
    Column(Modifier.fillMaxWidth().topHairline(c.border).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Fa.Sparkle, false)
            Spacer(Modifier.width(14.dp))
            RowText(
                "${usage.limit} credits a month",
                if (usage.exhausted) "All used. Basic replies are used${resets?.let { " until $it" } ?: ""}"
                else "Suggested replies use 1 credit each" + (resets?.let { " · resets $it" } ?: ""),
                false,
                Modifier.weight(1f),
            )
            Text("${usage.creditsLeft} left", style = MaterialTheme.typography.bodyMedium, color = c.muted)
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { if (usage.limit == 0) 0f else (usage.used.toFloat() / usage.limit).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = if (usage.exhausted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            trackColor = c.border,
            drawStopIndicator = {},
        )
    }
}

@Composable
internal fun ColumnScope.SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    trailingText: String? = null,
    danger: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val c = Lambrk.colors
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .topHairline(c.border)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, danger)
        Spacer(Modifier.width(14.dp))
        RowText(title, subtitle, danger, Modifier.weight(1f))
        if (trailingText != null) Text(trailingText, style = MaterialTheme.typography.bodyMedium, color = c.muted)
        else if (onClick != null && !danger) Icon(Fa.ChevronRight, null, tint = c.muted, modifier = Modifier.size(14.dp))
    }
}

@Composable
internal fun ColumnScope.SettingsSwitch(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onChange(!checked) }
            .topHairline(Lambrk.colors.border)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, danger = false)
        Spacer(Modifier.width(14.dp))
        RowText(title, subtitle, danger = false, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        LambrkSwitch(checked, onChange, enabled = enabled)
    }
}
