package com.example.flow

import com.example.flow.data.models.Song


/**
 * formats milliseconds as a short time.
 *
 * combines what's left in days, hours and minutes:
 * "3m", "2h", "2h 15m", "1d", "1d 3m", "1d 3h 20m".
 * parts that are zero are left out.
 * under a minute, "<1m".
 */
fun formatRemainingTime(remainingMs: Long): String {
    val totalMinutes = (remainingMs / 60_000).toInt()
    if (totalMinutes < 1) return "<1m"

    val minutesPerDay = 24 * 60

    val days = totalMinutes / minutesPerDay
    val hours = (totalMinutes % minutesPerDay) / 60
    val minutes = totalMinutes % 60

    val parts = buildList {
        if (days > 0) add("${days}d")
        if (hours > 0) add("${hours}h")
        if (minutes > 0) add("${minutes}m")
    }

    return parts.joinToString(" ")
}