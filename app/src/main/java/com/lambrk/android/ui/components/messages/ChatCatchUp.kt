package com.lambrk.android.ui.components.messages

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.shared.*

/** Fewer unread than this and there is nothing worth summarizing. */
internal const val CATCH_UP_FROM = 8

/** "N unread messages: What did I miss?", which turns into a one-line summary once asked for. */
@Composable
internal fun CatchUpCard(count: Int, summary: String?, loading: Boolean, onAsk: () -> Unit, onDismiss: () -> Unit) {
    val c = Lambrk.colors
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(shape).background(c.surface).border(1.dp, c.border, shape)
            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Fa.Sparkle, null, tint = c.accent, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            if (summary != null) {
                Text(summary, style = MaterialTheme.typography.bodyMedium)
            } else {
                Text("$count unread messages", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                if (loading) Text("Reading what you missed…", style = MaterialTheme.typography.labelMedium, color = c.muted)
                else Text(
                    "What did I miss?",
                    style = MaterialTheme.typography.labelLarge,
                    color = c.accent,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable(onClick = onAsk)
                )
            }
        }
        if (loading) CircularProgressIndicator(Modifier.size(18.dp).padding(end = 0.dp), strokeWidth = 2.dp)
        IconButton(onClick = onDismiss) { Icon(Fa.Close, "Dismiss", tint = c.muted, modifier = Modifier.size(14.dp)) }
    }
}
