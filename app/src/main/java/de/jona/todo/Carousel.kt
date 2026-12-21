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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Das "Revolver"-Karussell: Alle offenen Aufgaben stehen als Karten auf einem Kreis,
 * wie bei einem Karussell, das man leicht von oben sieht. Vorne ist die aktuelle Karte groß
 * und mit Text; die übrigen stehen kleiner im Hintergrund und zeigen nur ihre Farbe.
 * Seitlich wischen dreht das Karussell. Antippen einer hinteren Karte holt sie nach vorne.
 */
@Composable
fun RevolverCarousel(
    tasks: List<Task>,
    today: LocalDate,
    onComplete: (Task) -> Unit,
    onPostpone: (Task) -> Unit,
    onMoveToToday: (Task) -> Unit,
    onDelete: (Task) -> Unit,
    onEdit: (Task) -> Unit,
    onSwipeUp: () -> Unit,
) {
    val n = tasks.size
    // Position im Karussell: 0 = erste Karte vorne, 1 = zweite Karte vorne, ...
    val position = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cardWidth = maxWidth * 0.72f
        val cardHeight = 330.dp
        val screen = LocalDensity.current
        val cardWidthPx = with(screen) { cardWidth.toPx() }
        val radiusPx = with(screen) { (maxWidth * 0.36f).toPx() }
        val liftPx = with(screen) { (cardHeight * 0.5f).toPx() }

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
                    .height(cardHeight * 1.25f)
                    // Nach oben wischen öffnet die Tagesübersicht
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
                tasks.forEachIndexed { i, task ->
                    // Abstand dieser Karte zur vorderen Position, über den Kreis gerechnet
                    var d = ((i - p) % n + n) % n
                    if (d > n / 2f) d -= n
                    val theta = d * 2f * PI.toFloat() / n
                    val depth = (cos(theta) + 1f) / 2f        // 1 = ganz vorne, 0 = ganz hinten
                    val scale = 0.42f + 0.58f * depth
                    val textAlpha = (1f - abs(d) * 2.5f).coerceIn(0f, 1f)
                    val (base, deep, _) = task.urgency(today).colors()

                    key(task.id) {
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
                                        Modifier.clickable { scope.launch { position.animateTo(p + d, spring(stiffness = Spring.StiffnessLow)) } }
                                    } else Modifier
                                ),
                        ) {
                            if (i == front && textAlpha > 0f) {
                                CardContent(
                                    task = task,
                                    today = today,
                                    onComplete = { onComplete(task) },
                                    onPostpone = { onPostpone(task) },
                                    onMoveToToday = { onMoveToToday(task) },
                                    onDelete = { onDelete(task) },
                                    onEdit = { onEdit(task) },
                                    modifier = Modifier.alpha(textAlpha),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "${front + 1} von $n  ·  seitlich wischen zum Drehen, nach oben für den Tag",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Inhalt der vorderen Karte: Fälligkeit, Titel, Wiederholung und Knöpfe. */
@Composable
private fun CardContent(
    task: Task,
    today: LocalDate,
    onComplete: () -> Unit,
    onPostpone: () -> Unit,
    onMoveToToday: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = task.urgency(today).colors().third
    Column(modifier.fillMaxSize().padding(18.dp)) {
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
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "Bearbeiten", tint = content.copy(alpha = 0.8f))
            }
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Refresh, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    "${repeatLabel(task.repeatDays!!)}   ·   🔥 ${task.currentStreak(today)}",
                    color = content.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Button(
            onClick = onComplete,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Ink),
        ) {
            Icon(Icons.Filled.Check, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Erledigt")
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val border = BorderStroke(1.dp, content.copy(alpha = 0.6f))
            val colors = ButtonDefaults.outlinedButtonColors(contentColor = content)
            OutlinedButton(
                onClick = onPostpone,
                modifier = Modifier.weight(1f),
                border = border,
                colors = colors,
            ) { Text("+1 Tag") }
            // Vorziehen: nur sinnvoll, wenn die Aufgabe noch nicht heute (oder früher) fällig ist
            if (task.daysLeft(today) > 0) {
                OutlinedButton(
                    onClick = onMoveToToday,
                    modifier = Modifier.weight(1f),
                    border = border,
                    colors = colors,
                ) { Text("Auf heute") }
            }
        }
    }
}
