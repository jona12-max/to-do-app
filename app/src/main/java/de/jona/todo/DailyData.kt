package de.jona.todo

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

/** Ein täglicher Punkt zum Abhaken, z. B. "Vitamin D nehmen". Wird jeden Tag neu abgehakt. */
data class DailyItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val doneDays: Set<String> = emptySet(),
) {
    fun isDoneOn(day: LocalDate) = day.toString() in doneDays

    /** Wie viele Tage am Stück abgehakt (heute zählt mit, falls schon erledigt). */
    fun streak(today: LocalDate = LocalDate.now()): Int {
        var day = if (isDoneOn(today)) today else today.minusDays(1)
        var count = 0
        while (isDoneOn(day)) {
            count++
            day = day.minusDays(1)
        }
        return count
    }
}

/** Ein Messwert, den man selbst benennt, z. B. "Gewicht" in "kg". */
data class Metric(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val unit: String = "",
    val entries: List<MetricEntry> = emptyList(),
)

/** Eine einzelne Messung. Der Wert ist Text, damit auch "120/80" (Blutdruck) geht. */
data class MetricEntry(
    val id: String = UUID.randomUUID().toString(),
    val time: LocalDateTime,
    val value: String,
) {
    /** Erste Zahl im Wert (für das Diagramm). "120/80" ergibt 120, "72,5" ergibt 72.5 */
    val number: Double?
        get() = Regex("""-?\d+([.,]\d+)?""").find(value)?.value?.replace(',', '.')?.toDoubleOrNull()
}

/** Speichert tägliche Punkte und Messwerte lokal auf dem Handy. */
class DailyStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("daily", Context.MODE_PRIVATE)

    val items = mutableStateListOf<DailyItem>().apply { addAll(loadItems()) }
    val metrics = mutableStateListOf<Metric>().apply { addAll(loadMetrics()) }

    companion object {
        @Volatile private var instance: DailyStore? = null
        fun get(context: Context): DailyStore =
            instance ?: synchronized(this) {
                instance ?: DailyStore(context.applicationContext).also { instance = it }
            }
    }

    // ---- Tägliche Punkte ----

    fun addItem(name: String) {
        if (name.isBlank()) return
        items.add(DailyItem(name = name.trim()))
        saveItems()
    }

    fun toggleItem(item: DailyItem, day: LocalDate = LocalDate.now()) {
        val i = items.indexOfFirst { it.id == item.id }
        if (i < 0) return
        val key = day.toString()
        items[i] = item.copy(doneDays = if (key in item.doneDays) item.doneDays - key else item.doneDays + key)
        saveItems()
    }

    fun deleteItem(item: DailyItem) {
        items.removeAll { it.id == item.id }
        saveItems()
    }

    // ---- Messwerte ----

    fun addMetric(name: String, unit: String) {
        if (name.isBlank()) return
        metrics.add(Metric(name = name.trim(), unit = unit.trim()))
        saveMetrics()
    }

    fun deleteMetric(metric: Metric) {
        metrics.removeAll { it.id == metric.id }
        saveMetrics()
    }

    fun addEntry(metric: Metric, value: String) {
        if (value.isBlank()) return
        val i = metrics.indexOfFirst { it.id == metric.id }
        if (i < 0) return
        val entry = MetricEntry(time = LocalDateTime.now().withSecond(0).withNano(0), value = value.trim())
        metrics[i] = metrics[i].copy(entries = metrics[i].entries + entry)
        saveMetrics()
    }

    fun deleteEntry(metric: Metric, entry: MetricEntry) {
        val i = metrics.indexOfFirst { it.id == metric.id }
        if (i < 0) return
        metrics[i] = metrics[i].copy(entries = metrics[i].entries.filterNot { it.id == entry.id })
        saveMetrics()
    }

    // ---- Laden & Speichern ----

    private fun saveItems() {
        val a = JSONArray()
        items.forEach {
            a.put(JSONObject().put("id", it.id).put("name", it.name).put("doneDays", JSONArray(it.doneDays.sorted())))
        }
        prefs.edit().putString("items", a.toString()).apply()
    }

    private fun loadItems(): List<DailyItem> = runCatching {
        val a = JSONArray(prefs.getString("items", "[]"))
        List(a.length()) { i ->
            val o = a.getJSONObject(i)
            val d = o.optJSONArray("doneDays") ?: JSONArray()
            DailyItem(o.getString("id"), o.getString("name"), List(d.length()) { d.getString(it) }.toSet())
        }
    }.getOrDefault(emptyList())

    private fun saveMetrics() {
        val a = JSONArray()
        metrics.forEach { m ->
            val e = JSONArray()
            m.entries.forEach {
                e.put(JSONObject().put("id", it.id).put("time", it.time.toString()).put("value", it.value))
            }
            a.put(JSONObject().put("id", m.id).put("name", m.name).put("unit", m.unit).put("entries", e))
        }
        prefs.edit().putString("metrics", a.toString()).apply()
    }

    private fun loadMetrics(): List<Metric> = runCatching {
        val a = JSONArray(prefs.getString("metrics", "[]"))
        List(a.length()) { i ->
            val o = a.getJSONObject(i)
            val e = o.optJSONArray("entries") ?: JSONArray()
            Metric(
                id = o.getString("id"),
                name = o.getString("name"),
                unit = o.optString("unit"),
                entries = List(e.length()) { j ->
                    val x = e.getJSONObject(j)
                    MetricEntry(x.getString("id"), LocalDateTime.parse(x.getString("time")), x.getString("value"))
                },
            )
        }
    }.getOrDefault(emptyList())
}
