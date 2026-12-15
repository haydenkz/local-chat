package com.llamacpp.mobile.ui.util

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

fun formatBytes(bytes: Long?): String {
    if (bytes == null || bytes <= 0L) return "—"
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var index = 0
    while (value >= 1024.0 && index < units.lastIndex) {
        value /= 1024.0
        index++
    }
    return if (index == 0) "$bytes ${units[index]}"
    else String.format(Locale.US, "%.2f %s", value, units[index])
}

fun formatParams(count: Long?): String {
    if (count == null || count <= 0L) return "—"
    return when {
        count >= 1_000_000_000L -> String.format(Locale.US, "%.1fB", count / 1e9)
        count >= 1_000_000L -> String.format(Locale.US, "%.1fM", count / 1e6)
        count >= 1_000L -> String.format(Locale.US, "%.1fK", count / 1e3)
        else -> count.toString()
    }
}

fun formatTokens(count: Long?): String {
    if (count == null) return "—"
    return String.format(Locale.US, "%,d", count)
}

fun formatCompactTokens(count: Long?): String {
    if (count == null || count < 0L) return "—"
    return when {
        count >= 1_000_000L -> String.format(Locale.US, "%.1fM", count / 1e6)
        count >= 10_000L -> String.format(Locale.US, "%.0fK", count / 1e3)
        count >= 1_000L -> String.format(Locale.US, "%.1fK", count / 1e3)
        else -> count.toString()
    }
}

fun formatSpeed(value: Double?): String =
    if (value == null || value <= 0.0) "—" else String.format(Locale.US, "%.1f t/s", value)

fun formatDuration(ms: Double?): String {
    if (ms == null || ms <= 0.0) return "—"
    val totalSeconds = ms / 1000.0
    if (totalSeconds < 60.0) {
        return String.format(Locale.US, "%.1fs", totalSeconds)
    }
    val whole = totalSeconds.toLong()
    val minutes = whole / 60L
    val seconds = whole % 60L
    return if (seconds == 0L) "${minutes}m" else "${minutes}m ${seconds}s"
}

fun formatFloat(value: Float): String {
    val normalized = if (value == 0f) 0f else value
    return if (normalized.isFinite() && abs(normalized) < 1e7f && normalized == floor(normalized)) {
        normalized.toLong().toString()
    } else {
        String.format(Locale.US, "%.3f", normalized).trimEnd('0').trimEnd('.')
    }
}
