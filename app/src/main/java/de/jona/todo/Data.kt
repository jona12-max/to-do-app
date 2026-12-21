package de.jona.todo

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * Wie dringend eine Aufgabe ist:
 * überfällig (rot), heute fällig (dunkelgelb), in den nächsten 7 Tagen (hellgelb), später (grün).
 */
enum class Urgency { OVERDUE, TODAY, WEEK, LATER }

/** Bis zu so vielen Tagen bis zur Fälligkeit gilt eine Aufgabe als "diese Woche" (hellgelb). */
const val WEEK_DAYS = 7

/**
 * Ein Eintrag im Verlauf: an diesem Tag erledigt, ob es pünktlich war,
 * und wann die Aufgabe davor fällig war (für "Rückgängig").
 */
data class Completion(val date: LocalDate, val onTime: Boolean, val wasDue: LocalDate)

/**
 * Eine Aufgabe. Ist [repeatDays] gesetzt, wiederholt sie sich:
 * nach dem Erledigen wird sie automatisch neu fällig, [repeatDays] Tage später.
 */
data class Task(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val due: LocalDate,
    val repeatDays: Int? = null,
    val done: Boolean = false,
    val history: List<Completion> = emptyList(),
) {
    val isRepeating get() = repeatDays != null

    fun daysLeft(today: LocalDate = LocalDate.now()) = ChronoUnit.DAYS.between(today, due).toInt()

    fun urgency(today: LocalDate = LocalDate.now()): Urgency {
        val left = daysLeft(today)
        return when {
            left < 0 -> Urgency.OVERDUE
            left == 0 -> Urgency.TODAY
            left <= WEEK_DAYS -> Urgency.WEEK
            else -> Urgency.LATER
        }
    }

    /**
     * Aktueller Streak: wie oft die Aufgabe zuletzt hintereinander pünktlich erledigt wurde.
     * Ist sie gerade überfällig, ist der Streak gerissen (0).
     */
    fun currentStreak(today: LocalDate = LocalDate.now()): Int {
        if (urgency(today) == Urgency.OVERDUE) return 0
        return history.takeLastWhile { it.onTime }.size
    }

    /** Anteil der letzten (bis zu 10) Erledigungen, die pünktlich waren. */
    fun onTimeQuota(): Float? {
        val recent = history.takeLast(10)
        if (recent.isEmpty()) return null
        return recent.count { it.onTime }.toFloat() / recent.size
    }

    /** Längster Streak, der je erreicht wurde. */
    fun bestStreak(): Int {
        var best = 0
        var run = 0
        for (c in history) {
            run = if (c.onTime) run + 1 else 0
            best = maxOf(best, run)
        }
        return maxOf(best, currentStreak())
    }
}

/**
 * Speichert alle Aufgaben lokal auf dem Handy (als JSON-Text in den
 * App-Einstellungen). Kein Internet und kein Konto nötig.
 */
class Store private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("daten", Context.MODE_PRIVATE)

    companion object {
        @Volatile private var instance: Store? = null

        /** Es gibt nur einen Speicher für die ganze App (auch für Benachrichtigungen). */
        fun get(context: Context): Store =
            instance ?: synchronized(this) {
                instance ?: Store(context.applicationContext).also { instance = it }
            }
    }

    val tasks = mutableStateListOf<Task>().apply { addAll(load()) }

    fun add(title: String, due: LocalDate, repeatDays: Int?) {
        if (title.isBlank()) return
        tasks.add(Task(title = title.trim(), due = due, repeatDays = repeatDays))
        save()
    }

    fun update(task: Task) {
        val i = tasks.indexOfFirst { it.id == task.id }
        if (i >= 0) {
            tasks[i] = task
            save()
        }
    }

    /**
     * Erledigt eine Aufgabe. Einmalige Aufgaben wandern zu "Erledigt".
     * Wiederkehrende Aufgaben bekommen einen Eintrag im Verlauf und
     * werden ab heute in [Task.repeatDays] Tagen wieder fällig.
     */
    fun complete(task: Task, today: LocalDate = LocalDate.now()) {
        val entry = Completion(today, onTime = !today.isAfter(task.due), wasDue = task.due)
        val repeat = task.repeatDays
        val updated = if (repeat != null) {
            task.copy(due = today.plusDays(repeat.toLong()), history = task.history + entry)
        } else {
            task.copy(done = true, history = task.history + entry)
        }
        update(updated)
    }

    /** Macht das letzte Erledigen rückgängig. */
    fun undo(task: Task) {
        val last = task.history.lastOrNull() ?: return
        update(task.copy(due = last.wasDue, done = false, history = task.history.dropLast(1)))
    }

    /**
     * Verschiebt eine Aufgabe um einen Tag nach hinten. Ist sie heute fällig oder überfällig,
     * wird sie morgen fällig. Liegt sie schon in der Zukunft, kommt ein Tag dazu.
     * Der Streak bleibt dabei erhalten.
     */
    fun postponeOneDay(task: Task) {
        val today = LocalDate.now()
        val base = if (task.due.isBefore(today)) today else task.due
        update(task.copy(due = base.plusDays(1)))
    }

    /** Zieht eine Aufgabe auf heute vor. */
    fun moveToToday(task: Task) = update(task.copy(due = LocalDate.now()))

    fun delete(task: Task) {
        tasks.removeAll { it.id == task.id }
        save()
    }

    fun deleteDone() {
        tasks.removeAll { it.done }
        save()
    }

    // ---- Laden & Speichern ----

    private fun save() {
        val array = JSONArray()
        tasks.forEach { t ->
            val history = JSONArray()
            t.history.forEach {
                history.put(
                    JSONObject().put("date", it.date.toString()).put("onTime", it.onTime)
                        .put("wasDue", it.wasDue.toString())
                )
            }
            array.put(
                JSONObject()
                    .put("id", t.id)
                    .put("title", t.title)
                    .put("due", t.due.toString())
                    .put("repeatDays", t.repeatDays ?: 0)
                    .put("done", t.done)
                    .put("history", history)
            )
        }
        prefs.edit().putString("tasks_v2", array.toString()).apply()
    }

    private fun load(): List<Task> = runCatching {
        val array = JSONArray(prefs.getString("tasks_v2", "[]"))
        List(array.length()) { i ->
            val o = array.getJSONObject(i)
            val h = o.optJSONArray("history") ?: JSONArray()
            Task(
                id = o.getString("id"),
                title = o.getString("title"),
                due = LocalDate.parse(o.getString("due")),
                repeatDays = o.optInt("repeatDays", 0).takeIf { it > 0 },
                done = o.optBoolean("done"),
                history = List(h.length()) { j ->
                    val c = h.getJSONObject(j)
                    val date = LocalDate.parse(c.getString("date"))
                    Completion(
                        date = date,
                        onTime = c.optBoolean("onTime", true),
                        wasDue = LocalDate.parse(c.optString("wasDue", date.toString())),
                    )
                },
            )
        }
    }.getOrDefault(emptyList())
}
