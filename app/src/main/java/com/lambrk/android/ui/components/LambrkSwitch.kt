package com.lambrk.android.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lambrk.android.ui.theme.Lambrk

/**
 * Monochrome switch. On: solid black track (white in dark mode) with a contrasting round thumb.
 * Off: light grey track, clear outline and a visible grey thumb, so it never looks washed out.
 */
@Composable
fun LambrkSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = Lambrk.colors
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = c.onAccent,
            checkedTrackColor = c.accent,
            checkedBorderColor = c.accent,
            uncheckedThumbColor = c.muted,
            uncheckedTrackColor = c.surface,
            uncheckedBorderColor = c.muted.copy(alpha = 0.6f),
            disabledCheckedThumbColor = c.onAccent.copy(alpha = 0.8f),
            disabledCheckedTrackColor = c.accent.copy(alpha = 0.3f),
            disabledUncheckedThumbColor = c.muted.copy(alpha = 0.4f),
            disabledUncheckedTrackColor = c.surface,
            disabledUncheckedBorderColor = c.border,
        ),
    )
}
