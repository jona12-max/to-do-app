package de.jona.todo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val headerDate = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)

@Composable
fun TasksScreen(
    store: Store,
    habits: HabitStore,
    onComplete: (Task) -> Unit,
    onEdit: (Task) -> Unit,
    onCompleteHabit: (Habit, Boolean) -> Unit,
    onEditHabit: (Habit) -> Unit,
    onAdd: () -> Unit,
    onOpenDaily: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = LocalDate.now()
    val open = store.tasks.filter { !it.done }.sortedBy { it.due }
    // Karussell: überfällige Aufgaben zuerst, dann heutige Gewohnheiten und heute Fälliges, dann der Rest
    val entries = (
        open.map { CarouselEntry.TaskEntry(it) to it.due } +
            habits.habits.filter { it.isOpenToday(today) }.map { CarouselEntry.HabitEntry(it) to today }
        ).sortedBy { it.second }.map { it.first }
    val done = store.tasks.filter { it.done }.sortedByDescending { it.history.lastOrNull()?.date }
    var toDelete by remember { mutableStateOf<Task?>(null) }

    // Die Kartengröße richtet sich nach der Bildschirmhöhe, damit Kopf, Karussell und die
    // beiden Knöpfe darunter ohne Scrollen über das untere Menü passen.
    BoxWithConstraints(modifier.fillMaxSize()) {
    val cardHeight = ((maxHeight - 290.dp) / CAROUSEL_HEIGHT_FACTOR).coerceIn(270.dp, 380.dp)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item { Header(today, open) }

        item {
            if (entries.isEmpty()) {
                EmptyCard()
            } else {
                RevolverCarousel(
                    entries = entries,
                    today = today,
                    actions = CarouselActions(
                        completeTask = onComplete,
                        postponeTask = store::postponeOneDay,
                        moveTaskToToday = store::moveToToday,
                        editTask = onEdit,
                        deleteTask = { toDelete = it },
                        completeHabit = onCompleteHabit,
                        restHabit = { habits.toggleRest(it) },
                        editHabit = onEditHabit,
                    ),
                    onSwipeUp = onOpenDaily,
                    cardHeight = cardHeight,
                )
            }
        }

        item {
            // Die beiden Hauptknöpfe nebeneinander, damit nichts überlappt.
            // Tagesübersicht geht alternativ mit Wisch nach oben im Karussell.
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalButton(onClick = onOpenDaily, modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Mein Tag", maxLines = 1)
                }
                Button(onClick = onAdd, modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Neue Aufgabe", maxLines = 1)
                }
            }
        }

        if (done.isNotEmpty()) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 32.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Erledigt", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = store::deleteDone) { Text("Aufräumen") }
                }
            }
            items(done, key = { it.id }) { task -> DoneRow(task, store) }
        }
    }

    }

    toDelete?.let { task ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Aufgabe löschen?") },
            text = {
                Text(
                    if (task.isRepeating) "„${task.title}“ und der ganze Streak-Verlauf werden gelöscht."
                    else "„${task.title}“ wird gelöscht."
                )
            },
            confirmButton = { TextButton(onClick = { store.delete(task); toDelete = null }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Abbrechen") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Header(today: LocalDate, open: List<Task>) {
    fun count(u: Urgency) = open.count { it.urgency(today) == u }
    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)) {
        Text(
            today.format(headerDate),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text("Deine Aufgaben", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CountChip(count(Urgency.OVERDUE), "überfällig", Red)
            CountChip(count(Urgency.TODAY), "heute", Amber)
            CountChip(count(Urgency.WEEK), "Woche", YellowDeep)
            CountChip(count(Urgency.LATER), "später", Green)
        }
    }
}

@Composable
private fun CountChip(count: Int, label: String, color: Color) {
    Surface(shape = CircleShape, color = color.copy(alpha = 0.14f)) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(5.dp))
            Text("$count $label", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun EmptyCard() {
    Column(
        Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .height(260.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("🎉", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(8.dp))
        Text("Alles erledigt!", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Tippe unten auf „Neue Aufgabe“, um etwas hinzuzufügen.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DoneRow(task: Task, store: Store) {
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(Green),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            task.title,
            modifier = Modifier.weight(1f),
            textDecoration = TextDecoration.LineThrough,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = { store.undo(task) }) { Text("Zurückholen") }
    }
}

fun dueLabel(task: Task, today: LocalDate): String {
    val left = task.daysLeft(today)
    return when {
        left < -1 -> "Seit ${-left} Tagen überfällig"
        left == -1 -> "Seit gestern überfällig"
        left == 0 -> "Heute fällig"
        left == 1 -> "Morgen fällig"
        else -> "In $left Tagen fällig"
    }
}

fun repeatLabel(days: Int): String = when (days) {
    1 -> "Täglich"
    7 -> "Wöchentlich"
    else -> "Alle $days Tage"
}
