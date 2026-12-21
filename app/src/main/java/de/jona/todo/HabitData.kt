package de.jona.todo

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.UUID

/** Nach der Forschung (Lally et al. 2010) dauert es im Mittel etwa 66 Tage, bis eine Gewohnheit automatisch läuft. */
const val MATURITY_DAYS = 66

/** Joker pro Monat für tägliche Gewohnheiten: ein verpasster Tag verbraucht einen Joker, der Streak bleibt. */
const val JOKERS_PER_MONTH = 2

/** Meilensteine, bei denen es eine kleine Feier gibt. */
val MILESTONES = setOf(7, 21, 66, 100, 200, 365)

/**
 * Eine Gewohnheit, die man aufbauen möchte.
 *
 * @param anchor Wenn-Dann-Anker: wann oder wonach man es macht, z. B. "Nach dem Zähneputzen".
 * @param afterHabitId Gewohnheits-Kette: kommt direkt nach dieser anderen Gewohnheit.
 * @param targetPerWeek Ziel: an wie vielen Tagen pro Woche (1 bis 7). Ruhetage darüber hinaus schaden nicht.
 * @param mini Mini-Version für schlechte Tage (zählt auch), z. B. "1 Liegestütz".
 * @param reward Sofortige Belohnung, die man daran koppelt, z. B. "Podcast nur beim Sport".
 */
data class Habit(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val anchor: String = "",
    val afterHabitId: String? = null,
    val targetPerWeek: Int = 7,
    val mini: String = "",
    val reward: String = "",
    val created: LocalDate = LocalDate.now(),
    val doneDays: Set<String> = emptySet(),
    /** Teilmenge von [doneDays]: an diesen Tagen nur die Mini-Version. */
    val miniDays: Set<String> = emptySet(),
    /** Bewusste Pausen (z. B. Regenerationstag). Zählen nicht negativ. */
    val restDays: Set<String> = emptySet(),
) {
    val isDaily get() = targetPerWeek >= 7

    fun isDoneOn(day: LocalDate) = day.toString() in doneDays
    fun isRestOn(day: LocalDate) = day.toString() in restDays

    /** Wie oft insgesamt erledigt (für den Reife-Balken). */
    val totalDone get() = doneDays.size

    val isMature get() = totalDone >= MATURITY_DAYS

    fun doneInWeekOf(day: LocalDate): Int {
        val monday = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return (0L..6L).count { isDoneOn(monday.plusDays(it)) }
    }

    /** Soll die Gewohnheit heute im Karussell auftauchen? */
    fun isOpenToday(today: LocalDate = LocalDate.now()) =
        !isDoneOn(today) && !isRestOn(today) && (isDaily || doneInWeekOf(today) < targetPerWeek)

    /**
     * Quote der letzten 30 Tage, gemessen am eigenen Ziel (0.0 bis 1.0).
     * Beispiel: Ziel 4× pro Woche, in 30 Tagen 17× gemacht → 17 / (30 × 4/7) ≈ 99 %.
     * Heute zählt erst mit, wenn es erledigt ist, damit die Quote morgens nicht fällt.
     */
    fun quota(today: LocalDate = LocalDate.now()): Float? {
        val start = maxOf(created, today.minusDays(29))
        val end = if (isDoneOn(today)) today else today.minusDays(1)
        if (end.isBefore(start)) return null
        val days = ChronoUnit.DAYS.between(start, end).toInt() + 1
        var done = 0
        var rest = 0
        var d = start
        while (!d.isAfter(end)) {
            if (isDoneOn(d)) done++ else if (isRestOn(d)) rest++
            d = d.plusDays(1)
        }
        val expected = if (isDaily) (days - rest).toFloat() else days * targetPerWeek / 7f
        if (expected <= 0f) return null
        return (done / expected).coerceAtMost(1f)
    }

    /** Streak mit Jokern und der Regel "nie zweimal verpassen". */
    fun streak(today: LocalDate = LocalDate.now()): StreakInfo = if (isDaily) dailyStreak(today) else weeklyStreak(today)

    private fun dailyStreak(today: LocalDate): StreakInfo {
        var streak = 0
        var misses = 0
        val jokers = mutableMapOf<YearMonth, Int>()
        var d = created
        while (!d.isAfter(today)) {
            val month = YearMonth.from(d)
            when {
                isDoneOn(d) -> { streak++; misses = 0 }
                d == today || isRestOn(d) -> {}
                streak > 0 && (jokers[month] ?: 0) < JOKERS_PER_MONTH -> jokers[month] = (jokers[month] ?: 0) + 1
                else -> { misses++; if (misses >= 2) streak = 0 }
            }
            d = d.plusDays(1)
        }
        return StreakInfo(
            count = streak,
            unit = if (streak == 1) "Tag" else "Tage",
            inDanger = streak > 0 && misses == 1 && !isDoneOn(today),
            jokersLeft = JOKERS_PER_MONTH - (jokers[YearMonth.from(today)] ?: 0),
        )
    }

    private fun weeklyStreak(today: LocalDate): StreakInfo {
        val thisWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val firstWeek = created.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        var streak = 0
        var misses = 0
        var w = firstWeek
        while (!w.isAfter(thisWeek)) {
            val met = doneInWeekOf(w) >= targetPerWeek
            when {
                met -> { streak++; misses = 0 }
                w == thisWeek || w == firstWeek -> {} // laufende Woche / angebrochene erste Woche: neutral
                else -> { misses++; if (misses >= 2) streak = 0 }
            }
            w = w.plusWeeks(1)
        }
        return StreakInfo(
            count = streak,
            unit = if (streak == 1) "Woche" else "Wochen",
            inDanger = streak > 0 && misses == 1 && doneInWeekOf(today) < targetPerWeek,
            jokersLeft = null,
        )
    }
}

data class StreakInfo(val count: Int, val unit: String, val inDanger: Boolean, val jokersLeft: Int?)

fun targetLabel(perWeek: Int) = if (perWeek >= 7) "täglich" else "$perWeek× pro Woche"

/** Speichert Gewohnheiten lokal auf dem Handy. */
class HabitStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("habits", Context.MODE_PRIVATE)

    val habits = mutableStateListOf<Habit>().apply { addAll(load()) }

    companion object {
        @Volatile private var instance: HabitStore? = null
        fun get(context: Context): HabitStore =
            instance ?: synchronized(this) {
                instance ?: HabitStore(context.applicationContext).also { instance = it }
            }
    }

    fun byId(id: String?) = habits.firstOrNull { it.id == id }

    /** Gewohnheiten, die noch im Aufbau sind (Reife-Balken nicht voll). */
    fun building() = habits.filter { !it.isMature }

    fun save(habit: Habit) {
        val i = habits.indexOfFirst { it.id == habit.id }
        if (i >= 0) habits[i] = habit else habits.add(habit)
        persist()
    }

    fun delete(habit: Habit) {
        habits.removeAll { it.id == habit.id }
        // Ketten, die auf diese Gewohnheit zeigen, lösen
        for (i in habits.indices) {
            if (habits[i].afterHabitId == habit.id) habits[i] = habits[i].copy(afterHabitId = null)
        }
        persist()
    }

    /**
     * Hakt eine Gewohnheit an einem Tag ab (oder wieder aus).
     * Gibt den erreichten Meilenstein zurück, falls es einen gibt.
     */
    fun toggle(habit: Habit, day: LocalDate = LocalDate.now(), mini: Boolean = false): Int? {
        val current = byId(habit.id) ?: return null
        val key = day.toString()
        val updated = if (current.isDoneOn(day)) {
            current.copy(doneDays = current.doneDays - key, miniDays = current.miniDays - key)
        } else {
            current.copy(
                doneDays = current.doneDays + key,
                miniDays = if (mini) current.miniDays + key else current.miniDays - key,
                restDays = current.restDays - key,
            )
        }
        save(updated)
        return if (!current.isDoneOn(day) && updated.totalDone in MILESTONES) updated.totalDone else null
    }

    /** Heute bewusst Pause (Regenerationstag). Nochmal tippen hebt die Pause auf. */
    fun toggleRest(habit: Habit, day: LocalDate = LocalDate.now()) {
        val current = byId(habit.id) ?: return
        val key = day.toString()
        save(current.copy(restDays = if (key in current.restDays) current.restDays - key else current.restDays + key))
    }

    /** Die Gewohnheit, die in der Kette als Nächstes kommt. */
    fun nextInChain(habit: Habit, today: LocalDate = LocalDate.now()) =
        habits.firstOrNull { it.afterHabitId == habit.id && it.isOpenToday(today) }

    private fun persist() {
        val a = JSONArray()
        habits.forEach { h ->
            a.put(
                JSONObject()
                    .put("id", h.id).put("name", h.name).put("anchor", h.anchor)
                    .put("afterHabitId", h.afterHabitId ?: "")
                    .put("targetPerWeek", h.targetPerWeek)
                    .put("mini", h.mini).put("reward", h.reward)
                    .put("created", h.created.toString())
                    .put("doneDays", JSONArray(h.doneDays.sorted()))
                    .put("miniDays", JSONArray(h.miniDays.sorted()))
                    .put("restDays", JSONArray(h.restDays.sorted()))
            )
        }
        prefs.edit().putString("habits", a.toString()).apply()
    }

    private fun load(): List<Habit> = runCatching {
        fun JSONObject.set(key: String): Set<String> {
            val arr = optJSONArray(key) ?: return emptySet()
            return List(arr.length()) { arr.getString(it) }.toSet()
        }
        val a = JSONArray(prefs.getString("habits", "[]"))
        List(a.length()) { i ->
            val o = a.getJSONObject(i)
            Habit(
                id = o.getString("id"),
                name = o.getString("name"),
                anchor = o.optString("anchor"),
                afterHabitId = o.optString("afterHabitId").ifBlank { null },
                targetPerWeek = o.optInt("targetPerWeek", 7),
                mini = o.optString("mini"),
                reward = o.optString("reward"),
                created = LocalDate.parse(o.optString("created", LocalDate.now().toString())),
                doneDays = o.set("doneDays"),
                miniDays = o.set("miniDays"),
                restDays = o.set("restDays"),
            )
        }
    }.getOrDefault(emptyList())
}
