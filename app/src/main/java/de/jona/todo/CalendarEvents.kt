package de.jona.todo

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Ein Termin aus dem Kalender des Handys. */
data class CalendarEvent(val title: String, val start: LocalTime?, val end: LocalTime?, val allDay: Boolean)

/**
 * Liest die Termine eines Tages aus allen Kalendern auf dem Handy
 * (z. B. Google Kalender, wenn er auf dem Handy synchronisiert ist). Nur lesen, nichts ändern.
 */
fun calendarEventsOn(context: Context, day: LocalDate): List<CalendarEvent> {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
        return emptyList()
    }
    val zone = ZoneId.systemDefault()
    val begin = day.atStartOfDay(zone).toInstant().toEpochMilli()
    val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
        ContentUris.appendId(it, begin)
        ContentUris.appendId(it, end)
    }.build()
    val columns = arrayOf(
        CalendarContract.Instances.TITLE,
        CalendarContract.Instances.BEGIN,
        CalendarContract.Instances.END,
        CalendarContract.Instances.ALL_DAY,
    )
    val events = mutableListOf<CalendarEvent>()
    runCatching {
        context.contentResolver.query(uri, columns, null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
            while (c.moveToNext()) {
                val allDay = c.getInt(3) == 1
                // Ganztägige Termine sind in UTC gespeichert; nur die vom richtigen Tag nehmen
                if (allDay && Instant.ofEpochMilli(c.getLong(1)).atZone(ZoneOffset.UTC).toLocalDate() != day) continue
                val toTime = { ms: Long -> Instant.ofEpochMilli(ms).atZone(zone).toLocalTime() }
                events += CalendarEvent(
                    title = c.getString(0) ?: "(ohne Titel)",
                    start = if (allDay) null else toTime(c.getLong(1)),
                    end = if (allDay) null else toTime(c.getLong(2)),
                    allDay = allDay,
                )
            }
        }
    }
    return events.sortedWith(compareBy({ !it.allDay }, { it.start }))
}
