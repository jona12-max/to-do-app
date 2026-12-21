package de.jona.todo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter

private val entryTime = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm")

/** Übersicht aller Messwerte mit Verlauf (analog zur Streak-Seite). */
@Composable
fun MetricsScreen(daily: DailyStore, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    var toDelete by remember { mutableStateOf<Metric?>(null) }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(Modifier.padding(top = 24.dp, bottom = 8.dp)) {
                Text("Werte", style = MaterialTheme.typography.displaySmall)
                Text(
                    "Deine Messwerte mit Datum. Eintragen geht in der Tagesübersicht oder hier.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Neuer Messwert")
                }
            }
        }
        if (daily.metrics.isEmpty()) {
            item {
                Text(
                    "Noch keine Messwerte. Tippe oben auf „Neuer Messwert“ und lege z. B. „Gewicht“ mit Einheit „kg“ an.",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
        }
        items(daily.metrics, key = { it.id }) { metric ->
            MetricCard(metric, daily, onDelete = { toDelete = metric })
        }
    }

    toDelete?.let { metric ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Messwert löschen?") },
            text = { Text("„${metric.name}“ und alle ${metric.entries.size} Einträge werden gelöscht.") },
            confirmButton = { TextButton(onClick = { daily.deleteMetric(metric); toDelete = null }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun MetricCard(metric: Metric, daily: DailyStore, onDelete: () -> Unit) {
    var expanded by rememberSaveable(metric.id) { mutableStateOf(false) }
    val last = metric.entries.lastOrNull()
    val unit = if (metric.unit.isNotBlank()) " ${metric.unit}" else ""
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
                Text(metric.name, style = MaterialTheme.typography.titleLarge)
                Text(
                    "${metric.entries.size} Einträge",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(last?.let { it.value + unit } ?: "–", style = MaterialTheme.typography.headlineMedium)
                Text("zuletzt", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Messwert löschen", tint = MaterialTheme.colorScheme.outline)
            }
        }

        val numbers = metric.entries.takeLast(30).mapNotNull { it.number }
        if (numbers.size >= 2) {
            Spacer(Modifier.height(12.dp))
            LineChart(numbers)
            Text(
                "min ${fmt(numbers.min())}$unit  ·  max ${fmt(numbers.max())}$unit  ·  letzte ${numbers.size} Werte",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(12.dp))
        InlineAdd("Neuer Wert$unit") { daily.addEntry(metric, it) }

        if (metric.entries.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            val shown = metric.entries.asReversed().let { if (expanded) it else it.take(3) }
            shown.forEach { e ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        e.time.format(entryTime),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(e.value + unit, style = MaterialTheme.typography.bodyLarge)
                    if (expanded) {
                        IconButton(onClick = { daily.deleteEntry(metric, e) }) {
                            Icon(Icons.Filled.Close, contentDescription = "Eintrag löschen", tint = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            }
            if (!expanded && metric.entries.size > 3) {
                Text(
                    "Antippen für alle ${metric.entries.size} Einträge",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

private fun fmt(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else "%.1f".format(d)

/** Einfaches Liniendiagramm der letzten Werte. */
@Composable
private fun LineChart(values: List<Double>) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(90.dp)) {
        val min = values.min()
        val max = values.max()
        val range = (max - min).takeIf { it > 0 } ?: 1.0
        val stepX = size.width / (values.size - 1)
        val pad = 6.dp.toPx()
        fun point(i: Int) = Offset(
            i * stepX,
            pad + (size.height - 2 * pad) * (1f - ((values[i] - min) / range).toFloat()),
        )
        val path = Path().apply {
            moveTo(point(0).x, point(0).y)
            for (i in 1 until values.size) lineTo(point(i).x, point(i).y)
        }
        drawPath(path, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color, radius = 5.dp.toPx(), center = point(values.size - 1))
    }
}

/** Dialog zum Anlegen eines neuen Messwerts. */
@Composable
fun AddMetricDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var unit by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Neuer Messwert") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Name") }, placeholder = { Text("z. B. Gewicht") }, singleLine = true,
                )
                OutlinedTextField(
                    value = unit, onValueChange = { unit = it },
                    label = { Text("Einheit (optional)") }, placeholder = { Text("z. B. kg, mmHg, mg/dl") }, singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, unit) }, enabled = name.isNotBlank()) { Text("Anlegen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
