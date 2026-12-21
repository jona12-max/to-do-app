package de.jona.todo

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** Die drei Arten von Erinnerungen. */
enum class ReminderKind(val requestCode: Int) { DAILY(1), WEEKLY(2), OVERDUE(3) }

private const val CHANNEL_ID = "erinnerungen"
private const val EXTRA_KIND = "kind"

object Reminders {

    /** Plant alle eingeschalteten Erinnerungen neu (und löscht ausgeschaltete). */
    fun scheduleAll(context: Context) {
        val settings = AppSettings.get(context)
        schedule(context, ReminderKind.DAILY, settings.dailyOn, settings.dailyMinutes, weekly = false)
        schedule(context, ReminderKind.WEEKLY, settings.weeklyOn, settings.weeklyMinutes, weekly = true)
        schedule(context, ReminderKind.OVERDUE, settings.overdueOn, settings.overdueMinutes, weekly = false)
    }

    private fun schedule(context: Context, kind: ReminderKind, enabled: Boolean, minutes: Int, weekly: Boolean) {
        val alarm = context.getSystemService(AlarmManager::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            kind.requestCode,
            Intent(context, ReminderReceiver::class.java).putExtra(EXTRA_KIND, kind.name),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarm.cancel(pending)
        if (!enabled) return

        val now = LocalDateTime.now()
        var next = LocalDate.now().atStartOfDay().plusMinutes(minutes.toLong())
        if (weekly) {
            while (next.dayOfWeek != DayOfWeek.SUNDAY || !next.isAfter(now)) next = next.plusDays(1)
        } else if (!next.isAfter(now)) {
            next = next.plusDays(1)
        }
        val millis = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // Nicht auf die Minute genau (spart Akku), meist aber nur wenige Minuten daneben.
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
    }

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "Erinnerungen", NotificationManager.IMPORTANCE_DEFAULT)
        channel.description = "Tagesübersicht, Wochenübersicht und überfällige Aufgaben"
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** Baut den Text der Benachrichtigung. Gibt null zurück, wenn es nichts zu melden gibt. */
    fun content(context: Context, kind: ReminderKind): Pair<String, List<String>>? {
        val today = LocalDate.now()
        val open = Store.get(context).tasks.filter { !it.done }.sortedBy { it.due }
        return when (kind) {
            ReminderKind.DAILY -> {
                val dueNow = open.filter { it.daysLeft(today) <= 0 }
                val daily = DailyStore.get(context).items.filter { !it.isDoneOn(today) }
                val habits = HabitStore.get(context).habits.filter { it.isOpenToday(today) }
                if (dueNow.isEmpty() && daily.isEmpty() && habits.isEmpty()) return null
                val lines = dueNow.map { (if (it.daysLeft(today) < 0) "⚠️ " else "• ") + it.title } +
                    habits.map { "🔥 ${it.name}" + if (it.anchor.isNotBlank()) " (wenn: ${it.anchor})" else "" } +
                    daily.map { "☐ ${it.name}" }
                "Heute: ${dueNow.size} Aufgaben, ${habits.size} Gewohnheiten" to lines
            }
            ReminderKind.WEEKLY -> {
                val week = open.filter { it.daysLeft(today) in 1..7 }
                // Neustart-Effekt: Montag ist ein guter Moment für eine neue Gewohnheit
                val building = HabitStore.get(context).building().size
                val freshStart = if (building < 2) listOf("🌱 Neue Woche: guter Moment für eine neue Gewohnheit") else emptyList()
                if (week.isEmpty() && freshStart.isEmpty()) return null
                val lines = week.map {
                    it.due.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.GERMAN) + ": " + it.title
                } + freshStart
                "Deine nächste Woche: ${week.size} Aufgaben" to lines
            }
            ReminderKind.OVERDUE -> {
                val overdue = open.filter { it.daysLeft(today) < 0 }
                if (overdue.isEmpty()) return null
                "${overdue.size} überfällige Aufgaben" to overdue.map { "⚠️ ${it.title} (${dueLabel(it, today)})" }
            }
        }
    }

    fun show(context: Context, kind: ReminderKind) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val (title, lines) = content(context, kind) ?: return
        createChannel(context)
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val style = NotificationCompat.InboxStyle().setBigContentTitle(title)
        lines.take(7).forEach { style.addLine(it) }
        if (lines.size > 7) style.setSummaryText("und ${lines.size - 7} weitere")
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(lines.take(3).joinToString(", "))
            .setStyle(style)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(kind.requestCode, notification)
    }
}

/** Wird vom System zur geplanten Zeit (und nach dem Neustart des Handys) aufgerufen. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        intent.getStringExtra(EXTRA_KIND)?.let { name ->
            runCatching { ReminderKind.valueOf(name) }.getOrNull()?.let { Reminders.show(context, it) }
        }
        // Nächsten Termin planen (Alarme gelten immer nur einmal)
        Reminders.scheduleAll(context)
    }
}
