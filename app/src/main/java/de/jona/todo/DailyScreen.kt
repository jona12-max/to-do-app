package de.jona.todo

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayTitle = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)
private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

/**
 * Die Tagesübersicht: Termine aus dem Kalender, heute fällige Aufgaben,
 * tägliche Punkte zum Abhaken (z. B. Nahrungsergänzung) und Messwerte eintragen.
 */
@Composable
fun DailyScreen(
    store: Store,
    daily: DailyStore,
    habits: HabitStore,
    onToggleHabit: (Habit, LocalDate, Boolean) -> Unit,
    settings: AppSettings,
    onComplete: (Task) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val today = LocalDate.now()
    // Wird erhöht, wenn die Kalender-Erlaubnis erteilt wurde, damit die Termine neu geladen werden
    var calendarRefresh by remember { mutableIntStateOf(0) }
    val events = remember(settings.calendarOn, calendarRefresh) {
        if (settings.calendarOn) calendarEventsOn(context, today) else emptyList()
    }
    val calendarPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            settings.calendarOn = true
            calendarRefresh++
        }
    }
    val dueTasks = store.tasks.filter { !it.done && it.daysLeft(today) <= 0 }.sortedBy { it.due }
    val doneCount = daily.items.count { it.isDoneOn(today) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        LazyColumn(
            Modifier.fillMaxSize().systemBarsPadding(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 48.dp),
        ) {
            item {
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            today.format(dayTitle),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text("Dein Tag", style = MaterialTheme.typography.displaySmall)
                    }
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Schließen")
                    }
                }
                if (daily.items.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    ProgressBar(doneCount, daily.items.size)
                }
            }

            // ---- Termine ----
            item { SectionTitle("Termine") }
            if (!settings.calendarOn) {
                item {
                    Text(
                        "Zeige hier die Termine aus deinem Handy-Kalender (z. B. Google Kalender).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(onClick = { calendarPermission.launch(Manifest.permission.READ_CALENDAR) }) {
                        Text("Kalender verbinden")
                    }
                }
            } else if (events.isEmpty()) {
                item { Hint("Heute keine Termine.") }
            } else {
                items(events) { e ->
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (e.allDay) "ganztägig" else "${e.start!!.format(timeFmt)}–${e.end!!.format(timeFmt)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.width(96.dp),
                        )
                        Text(e.title, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            // ---- Heute fällige Aufgaben ----
            item { SectionTitle("Heute fällig") }
            if (dueTasks.isEmpty()) {
                item { Hint("Keine fälligen Aufgaben. 🎉") }
            }
            items(dueTasks, key = { "t" + it.id }) { task ->
                val color = task.urgency(today).colors().first
                Row(
                    Modifier.fillMaxWidth().clickable { onComplete(task) }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(color))
                    Spacer(Modifier.width(12.dp))
                    Text(task.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Text("Erledigt", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }

            // ---- Gewohnheiten ----
            val habitList = habits.habits.filter { it.isOpenToday(today) || it.isDoneOn(today) }
            if (habitList.isNotEmpty()) {
                item { SectionTitle("Gewohnheiten") }
                items(habitList, key = { "h" + it.id }) { habit ->
                    val done = habit.isDoneOn(today)
                    Row(
                        Modifier.fillMaxWidth().clickable { onToggleHabit(habit, today, false) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = done, onCheckedChange = { onToggleHabit(habit, today, false) })
                        Column(Modifier.weight(1f)) {
                            Text(
                                habit.name,
                                style = MaterialTheme.typography.bodyLarge,
                                textDecoration = if (done) TextDecoration.LineThrough else null,
                            )
                            if (habit.anchor.isNotBlank()) {
                                Text(
                                    "Wenn: ${habit.anchor}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        val streak = habit.streak(today)
                        Text(
                            (if (streak.inDanger) "⚠️ " else "🔥 ") + streak.count,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            // ---- Tägliche Punkte ----
            item { SectionTitle("Täglich abhaken") }
            items(daily.items, key = { "d" + it.id }) { item ->
                val done = item.isDoneOn(today)
                Row(
                    Modifier.fillMaxWidth().clickable { daily.toggleItem(item) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = done, onCheckedChange = { daily.toggleItem(item) })
                    Text(
                        item.name,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        textDecoration = if (done) TextDecoration.LineThrough else null,
                    )
                    val streak = item.streak(today)
                    if (streak > 0) Text("🔥 $streak", style = MaterialTheme.typography.labelLarge)
                    IconButton(onClick = { daily.deleteItem(item) }) {
                        Icon(Icons.Filled.Close, contentDescription = "Entfernen", tint = MaterialTheme.colorScheme.outline)
                    }
                }
            }
            item {
                InlineAdd("Neuer Punkt, z. B. Magnesium nehmen") { daily.addItem(it) }
            }

            // ---- Messwerte ----
            item { SectionTitle("Messwerte eintragen") }
            if (daily.metrics.isEmpty()) {
                item { Hint("Lege im Reiter „Werte“ Messwerte an, z. B. Gewicht in kg oder Blutdruck.") }
            }
            items(daily.metrics, key = { "m" + it.id }) { metric ->
                MetricInputRow(metric, today) { daily.addEntry(metric, it) }
            }
        }
    }
}

@Composable
private fun ProgressBar(done: Int, total: Int) {
    val fraction = if (total == 0) 0f else done.toFloat() / total
    Column {
        Text(
            "$done von $total täglichen Punkten erledigt",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier.fillMaxWidth().height(10.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                Modifier.fillMaxWidth(fraction).height(10.dp).clip(CircleShape)
                    .background(if (done == total) Green else MaterialTheme.colorScheme.primary),
            )
        }
    }
}

@Composable
private fun MetricInputRow(metric: Metric, today: LocalDate, onSave: (String) -> Unit) {
    var value by rememberSaveable(metric.id) { mutableStateOf("") }
    val todays = metric.entries.filter { it.time.toLocalDate() == today }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp),
    ) {
        Text(
            metric.name + if (metric.unit.isNotBlank()) " (${metric.unit})" else "",
            style = MaterialTheme.typography.titleMedium,
        )
        if (todays.isNotEmpty()) {
            Text(
                "Heute: " + todays.joinToString(", ") { "${it.value} um ${it.time.format(timeFmt)}" },
                style = MaterialTheme.typography.bodySmall,
                color = Green,
            )
        } else metric.entries.lastOrNull()?.let {
            Text(
                "Zuletzt: ${it.value} am ${it.time.format(DateTimeFormatter.ofPattern("dd.MM."))}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val save: () -> Unit = { if (value.isNotBlank()) { onSave(value); value = "" } }
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                placeholder = { Text("Wert") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            FilledIconButton(onClick = { save() }, enabled = value.isNotBlank()) {
                Icon(Icons.Filled.Check, contentDescription = "Speichern")
            }
        }
    }
}

@Composable
fun InlineAdd(placeholder: String, onAdd: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val submit: () -> Unit = { if (text.isNotBlank()) { onAdd(text); text = "" } }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = { Text(placeholder) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        FilledIconButton(onClick = { submit() }) { Icon(Icons.Filled.Add, contentDescription = "Hinzufügen") }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(top = 28.dp, bottom = 8.dp),
    )
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
