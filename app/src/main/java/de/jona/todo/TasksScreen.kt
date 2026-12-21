package de.jona.todo

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.absoluteValue

private val headerDate = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)

@Composable
fun TasksScreen(store: Store, onComplete: (Task) -> Unit, modifier: Modifier = Modifier) {
    val today = LocalDate.now()
    val open = store.tasks.filter { !it.done }.sortedBy { it.due }
    val done = store.tasks.filter { it.done }.sortedByDescending { it.history.lastOrNull()?.date }
    var toDelete by remember { mutableStateOf<Task?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        item { Header(today, open) }

        item {
            if (open.isEmpty()) {
                EmptyCard()
            } else {
                val pager = rememberPagerState { open.size }
                Carousel(open, pager, today, onComplete, store::moveToToday) { toDelete = it }
                Spacer(Modifier.height(4.dp))
                PageDots(open, pager, today)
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
    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 20.dp)) {
        Text(
            today.format(headerDate),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text("Deine Aufgaben", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CountChip(count(Urgency.OVERDUE), "überfällig", Red)
            CountChip(count(Urgency.TODAY), "heute", Amber)
            CountChip(count(Urgency.WEEK), "diese Woche", YellowDeep)
            CountChip(count(Urgency.LATER), "später", Green)
        }
    }
}

@Composable
private fun CountChip(count: Int, label: String, color: Color) {
    Surface(shape = CircleShape, color = color.copy(alpha = 0.14f)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(6.dp))
            Text("$count $label", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/**
 * Das "Revolver"-Karussell: Karten lassen sich seitlich wischen.
 * Die mittlere Karte ist groß, die Nachbarn sind kleiner, leicht gedreht und blasser.
 * Dahinter liegt ein Kreis wie eine Revolvertrommel: jede Aufgabe ist ein farbiges Stück,
 * die aktuelle Aufgabe steht oben. So sieht man auf einen Blick, wie viele rote,
 * gelbe und grüne Aufgaben es gibt. Der Kreis dreht sich beim Wischen mit.
 */
@Composable
private fun Carousel(
    tasks: List<Task>,
    pager: PagerState,
    today: LocalDate,
    onComplete: (Task) -> Unit,
    onMoveToToday: (Task) -> Unit,
    onDelete: (Task) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val radius = minOf(maxWidth / 2 - 10.dp, 190.dp)
        val cardHeight = radius * 2 - 64.dp
        val ringTrack = MaterialTheme.colorScheme.surfaceVariant
        val colors = tasks.map { it.urgency(today).colors().first }
        Box(
            Modifier.fillMaxWidth().height(radius * 2 + 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.matchParentSize()) {
                val r = radius.toPx()
                val thin = 14.dp.toPx()
                val thick = 24.dp.toPx()
                val c = center
                drawCircle(ringTrack, radius = r, center = c, style = Stroke(thick))
                val n = colors.size
                val step = 360f / n
                val gap = minOf(4f, step * 0.3f)
                val position = pager.currentPage + pager.currentPageOffsetFraction
                colors.forEachIndexed { i, color ->
                    val mid = -90f + (i - position) * step
                    val isCurrent = i == pager.currentPage
                    val w = if (isCurrent) thick else thin
                    drawArc(
                        color = if (isCurrent) color else color.copy(alpha = 0.85f),
                        startAngle = mid - (step - gap) / 2f,
                        sweepAngle = if (n == 1) 359.9f else step - gap,
                        useCenter = false,
                        topLeft = Offset(c.x - r, c.y - r),
                        size = Size(r * 2, r * 2),
                        style = Stroke(w, cap = StrokeCap.Round),
                    )
                }
                // Kleiner Zeiger oben, der auf die aktuelle Aufgabe zeigt
                drawCircle(Color.White, radius = 4.dp.toPx(), center = Offset(c.x, c.y - r))
            }
            HorizontalPager(
                state = pager,
                contentPadding = PaddingValues(horizontal = 48.dp),
                pageSpacing = 4.dp,
                key = { tasks[it].id },
            ) { page ->
                val task = tasks[page]
                val offset = ((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(-1f, 1f)
                TaskCard(
                    task = task,
                    today = today,
                    onComplete = { onComplete(task) },
                    onMoveToToday = { onMoveToToday(task) },
                    onDelete = { onDelete(task) },
                    modifier = Modifier
                        .height(cardHeight)
                        .graphicsLayer {
                            val f = 1f - offset.absoluteValue
                            val scale = 0.86f + 0.14f * f
                            scaleX = scale
                            scaleY = scale
                            alpha = 0.55f + 0.45f * f
                            rotationY = offset * 14f
                            cameraDistance = 12f * density
                        },
                )
            }
        }
    }
}

@Composable
private fun TaskCard(
    task: Task,
    today: LocalDate,
    onComplete: () -> Unit,
    onMoveToToday: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val urgency = task.urgency(today)
    val (base, deep, content) = urgency.colors()
    val top by animateColorAsState(base, label = "farbe")
    val bottom by animateColorAsState(deep, label = "verlauf")
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(Brush.linearGradient(listOf(top, bottom)))
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = content.copy(alpha = 0.18f)) {
                Text(
                    dueLabel(task, today),
                    color = content,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Löschen", tint = content.copy(alpha = 0.8f))
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            task.title,
            style = MaterialTheme.typography.headlineMedium,
            color = content,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        if (task.isRepeating) {
            Spacer(Modifier.height(6.dp))
            val streak = task.currentStreak(today)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Refresh, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    "${repeatLabel(task.repeatDays!!)}   ·   🔥 $streak",
                    color = content.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onComplete,
                modifier = Modifier.weight(1f).height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Ink),
            ) {
                Icon(Icons.Filled.Check, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Erledigt")
            }
            // Vorziehen: nur sinnvoll, wenn die Aufgabe noch nicht heute (oder früher) fällig ist
            if (task.daysLeft(today) > 0) {
                OutlinedButton(
                    onClick = onMoveToToday,
                    modifier = Modifier.height(52.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = content),
                    border = BorderStroke(1.dp, content.copy(alpha = 0.6f)),
                ) { Text("Auf heute") }
            }
        }
    }
}

@Composable
private fun PageDots(tasks: List<Task>, pager: PagerState, today: LocalDate) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Bei sehr vielen Aufgaben nur die Nachbarn der aktuellen Karte zeigen
        val start = (pager.currentPage - 6).coerceAtLeast(0)
        val end = (start + 13).coerceAtMost(tasks.size)
        for (i in start until end) {
            val selected = i == pager.currentPage
            Box(
                Modifier
                    .padding(horizontal = 3.dp)
                    .size(if (selected) 10.dp else 6.dp)
                    .clip(CircleShape)
                    .background(tasks[i].urgency(today).colors().first.copy(alpha = if (selected) 1f else 0.5f)),
            )
        }
    }
    Text(
        "${pager.currentPage + 1} von ${tasks.size}",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        textAlign = TextAlign.Center,
    )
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
            "Tippe auf „Neue Aufgabe“, um etwas hinzuzufügen.",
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
