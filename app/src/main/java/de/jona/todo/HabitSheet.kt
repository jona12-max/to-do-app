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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp

/** Gewohnheit anlegen oder (wenn [initial] gesetzt) bearbeiten. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HabitSheet(
    initial: Habit?,
    others: List<Habit>,
    onDismiss: () -> Unit,
    onSave: (Habit) -> Unit,
    onDelete: (Habit) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var anchor by rememberSaveable { mutableStateOf(initial?.anchor ?: "") }
    var after by rememberSaveable { mutableStateOf(initial?.afterHabitId) }
    var target by rememberSaveable { mutableIntStateOf(initial?.targetPerWeek ?: 7) }
    var mini by rememberSaveable { mutableStateOf(initial?.mini ?: "") }
    var reward by rememberSaveable { mutableStateOf(initial?.reward ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    val chainOptions = others.filter { it.id != initial?.id }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
        ) {
            Text(if (initial == null) "Neue Gewohnheit" else "Gewohnheit bearbeiten", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text("Was?") }, placeholder = { Text("z. B. 10 Liegestütze") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(20.dp))
            Label("Wann oder wonach machst du das?", "Ein fester Auslöser ist der stärkste Hebel (Wenn-Dann-Plan).")
            OutlinedTextField(
                value = anchor, onValueChange = { anchor = it },
                placeholder = { Text("z. B. Nach dem Zähneputzen morgens") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            if (chainOptions.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("Oder direkt nach einer anderen Gewohnheit (Kette):", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    chainOptions.forEach { h ->
                        FilterChip(
                            selected = after == h.id,
                            onClick = { after = if (after == h.id) null else h.id },
                            label = { Text("nach „${h.name}“") },
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Label("Ziel", "An wie vielen Tagen pro Woche? Ruhetage darüber hinaus verschlechtern die Quote nicht.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..7).forEach { t ->
                    FilterChip(
                        selected = target == t,
                        onClick = { target = t },
                        label = { Text(if (t == 7) "täglich" else "${t}×") },
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Label("Mini-Version (optional)", "Für schlechte Tage. Zählt auch, damit die Verknüpfung im Kopf bleibt.")
            OutlinedTextField(
                value = mini, onValueChange = { mini = it },
                placeholder = { Text("z. B. 1 Liegestütz") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(20.dp))
            Label("Belohnung dabei (optional)", "Etwas Angenehmes, das es nur bei dieser Gewohnheit gibt.")
            OutlinedTextField(
                value = reward, onValueChange = { reward = it },
                placeholder = { Text("z. B. Lieblings-Podcast nur beim Sport") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(24.dp))
            Row {
                if (initial != null) {
                    TextButton(onClick = { confirmDelete = true }) { Text("Löschen") }
                }
                TextButton(onClick = onDismiss) { Text("Abbrechen") }
                Spacer(Modifier.width(8.dp).weight(1f))
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        val base = initial ?: Habit(name = name.trim())
                        onSave(
                            base.copy(
                                name = name.trim(),
                                anchor = anchor.trim(),
                                afterHabitId = after,
                                targetPerWeek = target,
                                mini = mini.trim(),
                                reward = reward.trim(),
                            )
                        )
                    },
                ) { Text("Speichern") }
            }
        }
    }

    if (confirmDelete && initial != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Gewohnheit löschen?") },
            text = { Text("„${initial.name}“ und der ganze Verlauf werden gelöscht.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete(initial) }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun Label(title: String, hint: String) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(8.dp))
}
