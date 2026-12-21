package de.jona.todo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val shortDate = DateTimeFormatter.ofPattern("dd.MM.")

/** Übersicht aller wiederkehrenden Aufgaben mit Streak, Rekord und Verlauf (wie ein Habit Tracker). */
@Composable
fun StreaksScreen(store: Store, modifier: Modifier = Modifier, showHeader: Boolean = true) {
    val today = LocalDate.now()
    val repeating = store.tasks.filter { it.isRepeating }
        .sortedWith(compareByDescending<Task> { it.currentStreak(today) }.thenBy { it.title.lowercase() })

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (showHeader) item {
            Column(Modifier.padding(top = 24.dp, bottom = 8.dp)) {
                Text("Streaks", style = MaterialTheme.typography.displaySmall)
                Text(
                    "Wiederkehrende Aufgaben, die du pünktlich erledigst, bauen einen Streak auf.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (repeating.isEmpty()) {
            item {
                Text(
                    "Noch keine wiederkehrenden Aufgaben. Lege eine neue Aufgabe an und schalte „Wiederholen“ ein, z. B. für Sport alle 1 Tag.",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
        }
        items(repeating, key = { it.id }) { task -> StreakCard(task, today) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StreakCard(task: Task, today: LocalDate) {
    var expanded by rememberSaveable(task.id) { mutableStateOf(false) }
    val streak = task.currentStreak(today)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable { expanded = !expanded }
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(task.title, style = MaterialTheme.typography.titleLarge)
                Text(
                    "${repeatLabel(task.repeatDays!!)} · ${dueLabel(task, today)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = task.urgency(today).colors().first,
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "🔥 $streak",
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (streak > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                )
                Text("Streak", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Stat("${task.bestStreak()}", "Rekord")
            Stat("${task.history.size}×", "erledigt")
            Stat("${task.history.count { it.onTime }}", "pünktlich")
        }
        if (task.history.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            // Verlauf als Punkte: grün = pünktlich, rot = zu spät
            val shown = if (expanded) task.history else task.history.takeLast(14)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                shown.forEach { c ->
                    Box(Modifier.size(14.dp).clip(CircleShape).background(if (c.onTime) Green else Red))
                }
            }
            if (expanded) {
                Spacer(Modifier.height(12.dp))
                task.history.asReversed().forEach { c ->
                    Text(
                        "${c.date.format(shortDate)}  ${if (c.onTime) "pünktlich" else "zu spät"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Antippen für den ganzen Verlauf",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

