package de.jona.todo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val pickedDate = DateTimeFormatter.ofPattern("EE, d. MMM", Locale.GERMAN)

/**
 * Das Fenster, das von unten hochfährt, um eine Aufgabe anzulegen
 * oder (wenn [initial] gesetzt ist) zu bearbeiten.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskSheet(initial: Task? = null, onDismiss: () -> Unit, onSave: (String, LocalDate, Int?) -> Unit) {
    val today = LocalDate.now()
    var title by rememberSaveable { mutableStateOf(initial?.title ?: "") }
    var due by remember { mutableStateOf(initial?.due ?: today) }
    var repeat by rememberSaveable { mutableStateOf(initial?.repeatDays != null) }
    var repeatDays by rememberSaveable { mutableIntStateOf(initial?.repeatDays ?: 7) }
    var showPicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
        ) {
            Text(if (initial == null) "Neue Aufgabe" else "Aufgabe bearbeiten", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = { Text("z. B. Wohnung saugen") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(20.dp))
            Text("Fällig", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            val presets = listOf("Heute" to today, "Morgen" to today.plusDays(1), "In 1 Woche" to today.plusDays(7))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.forEach { (label, date) ->
                    FilterChip(selected = due == date, onClick = { due = date }, label = { Text(label) })
                }
                val custom = presets.none { it.second == due }
                FilterChip(
                    selected = custom,
                    onClick = { showPicker = true },
                    label = { Text(if (custom) due.format(pickedDate) else "Datum wählen …") },
                )
            }
            Spacer(Modifier.height(8.dp))
            // Oder: in wie vielen Tagen
            val days = ChronoUnit.DAYS.between(today, due).toInt()
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = { due = due.minusDays(1) }) { Text("–") }
                Text(
                    when {
                        days == 0 -> "heute"
                        days == 1 -> "in 1 Tag"
                        days > 1 -> "in $days Tagen"
                        days == -1 -> "seit 1 Tag überfällig"
                        else -> "seit ${-days} Tagen überfällig"
                    } + "  ·  " + due.format(pickedDate),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                FilledTonalIconButton(onClick = { due = due.plusDays(1) }) { Text("+") }
            }

            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Wiederholen", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Nach dem Erledigen automatisch wieder fällig. Zählt als Streak.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = repeat, onCheckedChange = { repeat = it })
            }
            if (repeat) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton(onClick = { if (repeatDays > 1) repeatDays-- }) { Text("–") }
                    Text(
                        if (repeatDays == 1) "jeden Tag" else "alle $repeatDays Tage",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    FilledTonalIconButton(onClick = { if (repeatDays < 365) repeatDays++ }) { Text("+") }
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 3, 7, 14, 30).forEach { d ->
                        FilterChip(
                            selected = repeatDays == d,
                            onClick = { repeatDays = d },
                            label = { Text(repeatLabel(d)) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Row {
                TextButton(onClick = onDismiss) { Text("Abbrechen") }
                Spacer(Modifier.width(8.dp).weight(1f))
                Button(
                    onClick = { onSave(title, due, if (repeat) repeatDays else null) },
                    enabled = title.isNotBlank(),
                ) { Text("Speichern") }
            }
        }
    }

    if (showPicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = due.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        due = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showPicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Abbrechen") } },
        ) {
            DatePicker(state = state)
        }
    }
}
