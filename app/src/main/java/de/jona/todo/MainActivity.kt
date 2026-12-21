package de.jona.todo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Reminders.createChannel(this)
        Reminders.scheduleAll(this)
        val store = Store.get(this)
        val daily = DailyStore.get(this)
        val settings = AppSettings.get(this)
        val habits = HabitStore.get(this)
        setContent {
            AppTheme { App(store, daily, settings, habits) }
        }
    }
}

@Composable
fun App(store: Store, daily: DailyStore, settings: AppSettings, habits: HabitStore) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }
    var showAddMetric by remember { mutableStateOf(false) }
    var showDaily by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Task?>(null) }
    // Gewohnheit im Bearbeiten-Fenster: null = zu, "neu" = neue anlegen, sonst die ID
    var habitSheet by remember { mutableStateOf<String?>(null) }
    val haptic = LocalHapticFeedback.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Erledigen mit "Rückgängig"-Möglichkeit
    val complete: (Task) -> Unit = { task ->
        store.complete(task)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = "„${task.title}“ erledigt",
                actionLabel = "Rückgängig",
                withDismissAction = true,
            )
            if (result == SnackbarResult.ActionPerformed) {
                store.tasks.firstOrNull { it.id == task.id }?.let { store.undo(it) }
            }
        }
    }

    // Gewohnheit abhaken: kurzes Vibrieren als sofortige Belohnung, Meilensteine feiern,
    // und bei einer Kette die nächste Gewohnheit vorschlagen.
    val toggleHabit: (Habit, LocalDate, Boolean) -> Unit = { habit, day, mini ->
        val wasDone = habit.isDoneOn(day)
        val milestone = habits.toggle(habit, day, mini)
        if (!wasDone) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            val next = habits.nextInChain(habit)
            val message = when {
                milestone != null -> "🎉 ${milestone}× „${habit.name}“ geschafft! Stark."
                next != null -> "✓ ${habit.name}. Als Nächstes: ${next.name}"
                habit.reward.isNotBlank() -> "✓ ${habit.name}. Gönn dir: ${habit.reward}"
                else -> "✓ ${habit.name}"
            }
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(message, withDismissAction = true)
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    val items = listOf(
                        Triple("Aufgaben", Icons.Filled.Home, 0),
                        Triple("Gewohnheiten", Icons.Filled.Star, 1),
                        Triple("Werte", Icons.Filled.Favorite, 2),
                        Triple("Einstellungen", Icons.Filled.Settings, 3),
                    )
                    items.forEach { (label, icon, index) ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = { Icon(icon, contentDescription = null) },
                            label = { Text(label, maxLines = 1) },
                        )
                    }
                }
            },
        ) { padding ->
            val modifier = Modifier.padding(padding)
            when (tab) {
                0 -> TasksScreen(
                    store,
                    habits,
                    onComplete = complete,
                    onEdit = { editing = it },
                    onCompleteHabit = { h, mini -> toggleHabit(h, LocalDate.now(), mini) },
                    onEditHabit = { habitSheet = it.id },
                    onAdd = { showAdd = true },
                    onOpenDaily = { showDaily = true },
                    modifier = modifier,
                )
                1 -> HabitsScreen(
                    store,
                    habits,
                    onAdd = { habitSheet = "neu" },
                    onEdit = { habitSheet = it.id },
                    onToggle = toggleHabit,
                    modifier = modifier,
                )
                2 -> MetricsScreen(daily, onAdd = { showAddMetric = true }, modifier = modifier)
                else -> SettingsScreen(store, settings, modifier = modifier)
            }
        }

        // Tagesübersicht: fährt von unten hoch (Wisch nach oben im Karussell)
        AnimatedVisibility(
            visible = showDaily,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
        ) {
            DailyScreen(
                store = store,
                daily = daily,
                habits = habits,
                onToggleHabit = toggleHabit,
                settings = settings,
                onComplete = complete,
                onClose = { showDaily = false },
            )
        }
    }
    BackHandler(enabled = showDaily) { showDaily = false }

    if (showAdd) {
        TaskSheet(
            onDismiss = { showAdd = false },
            onSave = { title, due, repeat ->
                store.add(title, due, repeat)
                showAdd = false
            },
        )
    }
    editing?.let { task ->
        TaskSheet(
            initial = task,
            onDismiss = { editing = null },
            onSave = { title, due, repeat ->
                store.update(task.copy(title = title.trim(), due = due, repeatDays = repeat))
                editing = null
            },
        )
    }
    habitSheet?.let { id ->
        HabitSheet(
            initial = habits.byId(id),
            others = habits.habits.toList(),
            onDismiss = { habitSheet = null },
            onSave = { habits.save(it); habitSheet = null },
            onDelete = { habits.delete(it); habitSheet = null },
        )
    }
    if (showAddMetric) {
        AddMetricDialog(
            onDismiss = { showAddMetric = false },
            onSave = { name, unit ->
                daily.addMetric(name, unit)
                showAddMetric = false
            },
        )
    }
}
