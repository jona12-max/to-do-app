package de.jona.todo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * Der Gewohnheiten-Bereich. Oben umschaltbar zwischen den eigenen Gewohnheiten
 * und den Streaks der wiederkehrenden Aufgaben.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitsScreen(
    store: Store,
    habits: HabitStore,
    onAdd: () -> Unit,
    onEdit: (Habit) -> Unit,
    onToggle: (Habit, LocalDate, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Gewohnheiten", style = MaterialTheme.typography.displaySmall, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            listOf("Gewohnheiten", "Wiederkehrende").forEachIndexed { i, label ->
                SegmentedButton(
                    selected = section == i,
                    onClick = { section = i },
                    shape = SegmentedButtonDefaults.itemShape(i, 2),
                ) { Text(label, maxLines = 1) }
            }
        }
        if (section == 0) {
            HabitList(habits, onAdd, onEdit, onToggle)
        } else {
            StreaksScreen(store, showHeader = false)
        }
    }
}

@Composable
private fun HabitList(
    habits: HabitStore,
    onAdd: () -> Unit,
    onEdit: (Habit) -> Unit,
    onToggle: (Habit, LocalDate, Boolean) -> Unit,
) {
    val today = LocalDate.now()
    val building = habits.building()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Neue Gewohnheit")
            }
        }

        // Neustart-Tage: Montage und Monatsanfänge sind gute Momente für etwas Neues
        val freshStart = when {
            today.dayOfMonth == 1 -> "Neuer Monat"
            today.dayOfWeek == DayOfWeek.MONDAY -> "Neue Woche"
            else -> null
        }
        if (freshStart != null && building.size < 2) {
            item { InfoBanner("🌱 $freshStart, guter Moment für eine neue Gewohnheit.") }
        }
        // Nicht zu viel auf einmal
        if (building.size > 2) {
            item {
                InfoBanner(
                    "💡 Du baust gerade ${building.size} Gewohnheiten gleichzeitig auf. " +
                        "Jede braucht Aufmerksamkeit. Vielleicht erst 1 bis 2 festigen, bevor neue dazukommen."
                )
            }
        }

        if (habits.habits.isEmpty()) {
            item {
                Text(
                    "Noch keine Gewohnheiten. Lege eine an, z. B. „Sport“ 4× pro Woche nach der Arbeit. " +
                        "Ruhetage über dein Ziel hinaus verschlechtern die Quote nicht.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        items(habits.habits, key = { it.id }) { habit ->
            HabitCard(habit, today, habits, onEdit = { onEdit(habit) }, onToggle = onToggle)
        }
        item {
            Text(
                "So funktioniert's: Eine Gewohnheit braucht im Schnitt etwa 66 Tage, bis sie automatisch läuft. " +
                    "Ein einzelner Aussetzer schadet kaum. Deshalb gibt es Joker und die Regel „nie zweimal verpassen“: " +
                    "Nach einem Fehltag wird der Streak gelb ⚠️, erst beim zweiten reißt er.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun InfoBanner(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
            .padding(16.dp),
    )
}

@Composable
private fun HabitCard(
    habit: Habit,
    today: LocalDate,
    habits: HabitStore,
    onEdit: () -> Unit,
    onToggle: (Habit, LocalDate, Boolean) -> Unit,
) {
    val streak = habit.streak(today)
    val quota = habit.quota(today)
    val doneToday = habit.isDoneOn(today)
    val restToday = habit.isRestOn(today)
    val onSurface = MaterialTheme.colorScheme.onSurface
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    habit.name + if (habit.isMature) "  🏅" else "",
                    style = MaterialTheme.typography.titleLarge,
                )
                val details = listOfNotNull(
                    targetLabel(habit.targetPerWeek),
                    habit.anchor.takeIf { it.isNotBlank() }?.let { "Wenn: $it" },
                    habit.afterHabitId?.let { id -> habits.byId(id)?.let { "nach „${it.name}“" } },
                )
                Text(details.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (habit.reward.isNotBlank()) {
                    Text("🎁 ${habit.reward}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    (if (streak.inDanger) "⚠️ " else "🔥 ") + streak.count,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (streak.inDanger) YellowDeep else onSurface,
                )
                Text(streak.unit, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Bearbeiten") }
        }
        if (streak.inDanger) {
            Text(
                "Streak in Gefahr: einmal verpasst. Heute machen, dann läuft er weiter.",
                style = MaterialTheme.typography.bodySmall,
                color = YellowDeep,
            )
        }
        streak.jokersLeft?.let {
            Text("🃏 $it von $JOKERS_PER_MONTH Jokern diesen Monat übrig", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Spacer(Modifier.height(14.dp))
        if (quota != null) {
            QuotaBar("Quote letzte 30 Tage", quota, onSurface, MaterialTheme.colorScheme.surfaceVariant)
            Spacer(Modifier.height(12.dp))
        }
        // Reife-Balken: wie weit die Gewohnheit schon "ins Autopilot-System" gewandert ist
        val maturity = (habit.totalDone.toFloat() / MATURITY_DAYS).coerceAtMost(1f)
        Row {
            Text(
                if (habit.isMature) "Gewohnheit gefestigt 🏅" else "Gewohnheit festigt sich",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f),
            )
            Text("${habit.totalDone.coerceAtMost(MATURITY_DAYS)} von ~$MATURITY_DAYS Tagen", style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(
                Modifier.fillMaxWidth(maturity.coerceAtLeast(0.02f)).height(10.dp).clip(CircleShape)
                    .background(HabitColors.first),
            )
        }

        // Letzte 14 Tage. Antippen trägt nach (oder entfernt).
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (offset in 13 downTo 0) {
                val day = today.minusDays(offset.toLong())
                val done = habit.isDoneOn(day)
                val mini = day.toString() in habit.miniDays
                val rest = habit.isRestOn(day)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.GERMAN),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Box(
                        Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    done && mini -> HabitColors.first.copy(alpha = 0.5f)
                                    done -> HabitColors.first
                                    rest -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                }
                            )
                            .clickable { onToggle(habit, day, false) },
                    )
                }
            }
        }
        Text(
            "● erledigt  ◐ Mini  ○ Pause · Tage antippen zum Nachtragen",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onToggle(habit, today, false) },
                modifier = Modifier.weight(1f),
                colors = if (doneToday) ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.White)
                else ButtonDefaults.buttonColors(),
            ) { Text(if (doneToday) "Heute geschafft ✓" else "Heute geschafft", maxLines = 1) }
            if (!doneToday && habit.mini.isNotBlank()) {
                OutlinedButton(onClick = { onToggle(habit, today, true) }) { Text("Mini", maxLines = 1) }
            }
            if (!doneToday) {
                OutlinedButton(onClick = { habits.toggleRest(habit) }) {
                    Text(if (restToday) "Pause ✓" else "Pause", maxLines = 1)
                }
            }
        }
        if (habit.mini.isNotBlank()) {
            Text(
                "Mini-Version: ${habit.mini}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}
