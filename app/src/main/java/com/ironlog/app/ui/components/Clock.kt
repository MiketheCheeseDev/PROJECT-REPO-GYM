package com.ironlog.app.ui.components

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A time of day as the phone shows it: "18:05" or "6:05 PM". */
fun formatClock(
    millis: Long,
    is24Hour: Boolean,
    zone: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault(),
): String = Instant.ofEpochMilli(millis).atZone(zone).format(clockFormat(is24Hour, locale))

/** "Fri, 18 Dec · 18:05" or "Fri, 18 Dec · 6:05 PM". */
fun dayAndClock(
    millis: Long,
    is24Hour: Boolean,
    zone: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault(),
): String {
    val time = Instant.ofEpochMilli(millis).atZone(zone)
    return time.format(DateTimeFormatter.ofPattern("EEE, d MMM", locale)) + " · " + time.format(clockFormat(is24Hour, locale))
}

private fun clockFormat(is24Hour: Boolean, locale: Locale): DateTimeFormatter =
    DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm a", locale)

/** Whether the phone is set to the 24 hour clock. */
@Composable
fun rememberIs24Hour(): Boolean {
    val context = LocalContext.current
    return remember(context) { DateFormat.is24HourFormat(context) }
}
