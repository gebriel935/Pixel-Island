package com.pixelisland.app.logic

import java.util.Locale

/** Zapis czasu, np. 4:05 albo 1:02:09. */
fun formatClock(ms: Long): String {
    val total = ms.coerceAtLeast(0L) / 1000L
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val seconds = total % 60
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
    }
}

/** Odliczanie zaokrągla w górę, żeby minutnik pokazywał 0:00 dopiero na samym końcu. */
fun formatCountdown(ms: Long): String = formatClock((ms.coerceAtLeast(0L) + 999L) / 1000L * 1000L)

/** Stoper z setnymi, np. 1:07,42. */
fun formatStopwatch(ms: Long): String =
    formatClock(ms) + String.format(Locale.ROOT, ",%02d", (ms.coerceAtLeast(0L) % 1000L) / 10L)
