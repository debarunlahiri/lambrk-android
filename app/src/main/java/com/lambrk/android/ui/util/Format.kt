package com.lambrk.android.ui.util

import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun parseInstant(raw: String?): Instant? {
    if (raw.isNullOrBlank()) return null
    return runCatching { OffsetDateTime.parse(raw).toInstant() }.getOrNull()
        ?: runCatching { Instant.parse(raw) }.getOrNull()
        ?: runCatching {
            LocalDateTime.parse(raw).atZone(ZoneId.systemDefault()).toInstant()
        }.getOrNull()
}

/** "Online", or how long ago they were; null when that isn't known. */
fun presence(online: Boolean, lastSeenAt: String?): String? {
    if (online) return "Online"
    val then = parseInstant(lastSeenAt) ?: return null
    val s = Duration.between(then, Instant.now()).seconds
    fun ago(n: Long, unit: String) = "Last seen $n $unit${if (n == 1L) "" else "s"} ago"
    return when {
        s < 60 -> "Last seen just now"
        s < 3600 -> ago(s / 60, "minute")
        s < 86400 -> ago(s / 3600, "hour")
        s < 86400 * 30 -> ago(s / 86400, "day")
        else -> ago(s / (86400 * 30), "month")
    }
}

/** Same buckets as lambrk-web's formatTimeAgo: now, 5m, 3h, 2d, 4mo. */
fun timeAgo(raw: String?): String {
    val then = parseInstant(raw) ?: return ""
    val s = Duration.between(then, Instant.now()).seconds
    return when {
        s < 60 -> "now"
        s < 3600 -> "${s / 60}m"
        s < 86400 -> "${s / 3600}h"
        s < 86400 * 30 -> "${s / 86400}d"
        else -> "${s / (86400 * 30)}mo"
    }
}

fun joinedDate(raw: String?): String {
    val i = parseInstant(raw) ?: return ""
    return DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
        .withZone(ZoneId.systemDefault()).format(i)
}

fun joinedShort(raw: String?): String {
    val i = parseInstant(raw) ?: return ""
    return DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault())
        .withZone(ZoneId.systemDefault()).format(i)
}

fun compact(n: Int): String = when {
    n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1_000_000f).replace(".0", "")
    n >= 1_000 -> String.format(Locale.US, "%.1fK", n / 1_000f).replace(".0", "")
    else -> n.toString()
}

fun fileSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> String.format(Locale.US, "%.1f GB", bytes / (1L shl 30).toFloat())
    bytes >= 1L shl 20 -> String.format(Locale.US, "%.1f MB", bytes / (1L shl 20).toFloat())
    bytes >= 1L shl 10 -> String.format(Locale.US, "%.0f KB", bytes / (1L shl 10).toFloat())
    else -> "$bytes B"
}
