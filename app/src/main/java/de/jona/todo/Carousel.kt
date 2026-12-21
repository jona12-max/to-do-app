package de.jona.todo

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Höhe des Karussells im Verhältnis zur Kartenhöhe (Platz für die hinteren Karten). */
const val CAROUSEL_HEIGHT_FACTOR = 1.22f

/** Ein Eintrag im Karussell: eine Aufgabe oder eine Gewohnheit, die heute ansteht. */
sealed interface CarouselEntry {
    val id: String

    data class TaskEntry(val task: Task) : CarouselEntry {
        override val id get() = "t" + task.id
    }

    data class HabitEntry(val habit: Habit) : CarouselEntry {
        override val id get() = "h" + habit.id
    }
}

/** Was man auf den Karten im Karussell tun kann. */
class CarouselActions(
    val completeTask: (Task) -> Unit,
    val postponeTask: (Task) -> Unit,
    val moveTaskToToday: (Task) -> Unit,
    val editTask: (Task) -> Unit,
    val deleteTask: (Task) -> Unit,
    val completeHabit: (Habit, Boolean) -> Unit,
    val restHabit: (Habit) -> Unit,
    val editHabit: (Habit) -> Unit,
)

/**
 * Das "Revolver"-Karussell: Alle offenen Aufgaben und heutigen Gewohnheiten stehen als Karten
 * auf einem Kreis, wie bei einem Karussell, das man leicht von oben sieht. Vorne ist die aktuelle
 * Karte groß und mit Text; die übrigen stehen kleiner im Hintergrund und zeigen nur ihre Farbe.
 * Seitlich wischen dreht das Karussell, nach oben wischen öffnet die Tagesübersicht.
 */
@Composable
fun RevolverCarousel(
    entries: List<CarouselEntry>,
    today: LocalDate,
    actions: CarouselActions,
    onSwipeUp: () -> Unit,
    cardHeight: Dp = 360.dp,
) {
    val n = entries.size
    // Position im Karussell: 0 = erste Karte vorne, 1 = zweite Karte vorne, ...
    val position = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cardWidth = maxWidth * 0.74f
        val screen = LocalDensity.current
        val cardWidthPx = with(screen) { cardWidth.toPx() }
        val radiusPx = with(screen) { (maxWidth * 0.36f).toPx() }
        val liftPx = with(screen) { (cardHeight * 0.48f).toPx() }

        val p = position.value
        val front = Math.floorMod(p.roundToInt(), n)

        fun snapToNearest(target: Float) {
            scope.launch {
                position.animateTo(
                    target.roundToInt().toFloat(),
                    spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(cardHeight * CAROUSEL_HEIGHT_FACTOR)
                    .pointerInput(Unit) {
                        var total = 0f
                        detectVerticalDragGestures(
                            onDragStart = { total = 0f },
                            onDragEnd = { if (total < -60.dp.toPx()) onSwipeUp() },
                        ) { change, dragAmount ->
                            change.consume()
                            total += dragAmount
                        }
                    }
                    .pointerInput(n) {
                        val tracker = VelocityTracker()
                        detectHorizontalDragGestures(
                            onDragStart = { tracker.resetTracking() },
                            onDragEnd = {
                                val velocity = tracker.calculateVelocity().x
                                snapToNearest(position.value - velocity / cardWidthPx * 0.25f)
                            },
                            onDragCancel = { snapToNearest(position.value) },
                        ) { change, dragAmount ->
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            scope.launch { position.snapTo(position.value - dragAmount / cardWidthPx) }
                        }
                    },
                contentAlignment = Alignment.BottomCenter,
            ) {
                entries.forEachIndexed { i, entry ->
                    // Abstand dieser Karte zur vorderen Position, über den Kreis gerechnet
                    var d = ((i - p) % n + n) % n
                    if (d > n / 2f) d -= n
                    val theta = d * 2f * PI.toFloat() / n
                    val depth = (cos(theta) + 1f) / 2f        // 1 = ganz vorne, 0 = ganz hinten
                    val scale = 0.42f + 0.58f * depth
                    val textAlpha = (1f - abs(d) * 2.5f).coerceIn(0f, 1f)
                    val (base, deep, _) = entry.colors(today)

                    key(entry.id) {
                        Box(
                            Modifier
                                .zIndex(depth)
                                .width(cardWidth)
                                .height(cardHeight)
                                .graphicsLayer {
                                    translationX = sin(theta) * radiusPx
                                    translationY = -(1f - depth) * liftPx
                                    scaleX = scale
                                    scaleY = scale
                                    rotationY = -sin(theta) * 28f
                                    cameraDistance = 14f * density
                                }
                                .clip(RoundedCornerShape(32.dp))
                                .background(Brush.linearGradient(listOf(base, deep)))
                                // Hintere Karten etwas abdunkeln, damit Tiefe entsteht
                                .drawWithContent {
                                    drawContent()
                                    drawRect(Color.Black.copy(alpha = (1f - depth) * 0.28f))
                                }
                                .then(
                                    if (i != front) {
                                        Modifier.clickable {
                                            scope.launch { position.animateTo(p + d, spring(stiffness = Spring.StiffnessLow)) }
                                        }
                                    } else Modifier
                                ),
                        ) {
                            if (i == front && textAlpha > 0f) {
                                val m = Modifier.alpha(textAlpha)
                                when (entry) {
                                    is CarouselEntry.TaskEntry -> TaskCardContent(entry.task, today, actions, m)
                                    is CarouselEntry.HabitEntry -> HabitCardContent(entry.habit, today, actions, m)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "${front + 1} von $n  ·  seitlich wischen zum Drehen",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

fun CarouselEntry.colors(today: LocalDate): Triple<Color, Color, Color> = when (this) {
    is CarouselEntry.TaskEntry -> task.urgency(today).colors()
    is CarouselEntry.HabitEntry -> HabitColors
}

/** Kopfzeile einer Karte: Etikett links, Bearbeiten und Löschen rechts (ohne Überlappung). */
@Composable
private fun CardHeader(label: String, content: Color, onEdit: () -> Unit, onDelete: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            shape = CircleShape,
            color = content.copy(alpha = 0.18f),
            modifier = Modifier.weight(1f, fill = false),
        ) {
            Text(
                label,
                color = content,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        Spacer(Modifier.weight(0.01f))
        IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Filled.Edit, contentDescription = "Bearbeiten", tint = content.copy(alpha = 0.8f))
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Filled.Delete, contentDescription = "Löschen", tint = content.copy(alpha = 0.8f))
            }
        }
    }
}

/** Farbiger Quoten-Balken: ab 90 % grün, ab 80 % gelb, ab 50 % rot, darunter schwarz. */
@Composable
fun QuotaBar(label: String, quota: Float, textColor: Color, track: Color) {
    Column {
        Row {
            Text(label, color = textColor.copy(alpha = 0.9f), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            Text("${(quota * 100).roundToInt()} %", color = textColor, style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(track)) {
            Box(
                Modifier.fillMaxWidth(quota.coerceIn(0.02f, 1f)).height(10.dp).clip(CircleShape)
                    .background(quotaColor(quota)),
            )
        }
    }
}

@Composable
private fun TaskCardContent(task: Task, today: LocalDate, actions: CarouselActions, modifier: Modifier) {
    val content = task.urgency(today).colors().third
    Column(modifier.fillMaxSize().padding(16.dp)) {
        CardHeader(dueLabel(task, today), content, { actions.editTask(task) }, { actions.deleteTask(task) })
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Refresh, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    "${repeatLabel(task.repeatDays!!)}   ·   🔥 ${task.currentStreak(today)}",
                    color = content.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            task.onTimeQuota()?.let {
                Spacer(Modifier.height(10.dp))
                QuotaBar("Pünktlich erledigt", it, content, content.copy(alpha = 0.2f))
            }
        }
        Spacer(Modifier.weight(1f))
        Button(
            onClick = { actions.completeTask(task) },
            modifier = Modifier.fillMaxWidth().height(46.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Ink),
        ) {
            Icon(Icons.Filled.Check, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Erledigt")
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallOutlined("+1 Tag", content, Modifier.weight(1f)) { actions.postponeTask(task) }
            // Vorziehen: nur sinnvoll, wenn die Aufgabe noch nicht heute (oder früher) fällig ist
            if (task.daysLeft(today) > 0) {
                SmallOutlined("Auf heute", content, Modifier.weight(1f)) { actions.moveTaskToToday(task) }
            }
        }
    }
}

@Composable
private fun HabitCardContent(habit: Habit, today: LocalDate, actions: CarouselActions, modifier: Modifier) {
    val content = HabitColors.third
    val streak = habit.streak(today)
    val label = if (habit.isDaily) "Gewohnheit · täglich"
    else "Gewohnheit · ${habit.doneInWeekOf(today)}/${habit.targetPerWeek} diese Woche"
    Column(modifier.fillMaxSize().padding(16.dp)) {
        CardHeader(label, content, { actions.editHabit(habit) }, null)
        Spacer(Modifier.weight(1f))
        if (habit.anchor.isNotBlank()) {
            Text(
                "Wenn: ${habit.anchor}",
                color = content.copy(alpha = 0.85f),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            habit.name,
            style = MaterialTheme.typography.headlineMedium,
            color = content,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            (if (streak.inDanger) "⚠️ " else "🔥 ") + "${streak.count} ${streak.unit}" +
                (streak.jokersLeft?.let { "  ·  🃏 $it Joker" } ?: ""),
            color = content.copy(alpha = 0.9f),
            style = MaterialTheme.typography.bodyLarge,
        )
        habit.quota(today)?.let {
            Spacer(Modifier.height(10.dp))
            QuotaBar("Quote 30 Tage (Ziel ${targetLabel(habit.targetPerWeek)})", it, content, content.copy(alpha = 0.2f))
        }
        Spacer(Modifier.weight(1f))
        Button(
            onClick = { actions.completeHabit(habit, false) },
            modifier = Modifier.fillMaxWidth().height(46.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Ink),
        ) {
            Icon(Icons.Filled.Check, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Geschafft")
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (habit.mini.isNotBlank()) {
                SmallOutlined("Mini", content, Modifier.weight(1f)) { actions.completeHabit(habit, true) }
            }
            SmallOutlined("Heute Pause", content, Modifier.weight(1f)) { actions.restHabit(habit) }
        }
    }
}

@Composable
private fun SmallOutlined(text: String, content: Color, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        border = BorderStroke(1.dp, content.copy(alpha = 0.6f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = content),
    ) { Text(text, maxLines = 1) }
}
