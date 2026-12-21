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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExtendedFloatingActionButton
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
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Reminders.createChannel(this)
        Reminders.scheduleAll(this)
        val store = Store.get(this)
        val daily = DailyStore.get(this)
        val settings = AppSettings.get(this)
        setContent {
            AppTheme { App(store, daily, settings) }
        }
    }
}

@Composable
fun App(store: Store, daily: DailyStore, settings: AppSettings) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }
    var showAddMetric by remember { mutableStateOf(false) }
    var showDaily by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Task?>(null) }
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

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            floatingActionButton = {
                when (tab) {
                    0, 1 -> ExtendedFloatingActionButton(
                        onClick = { showAdd = true },
                        icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                        text = { Text("Neue Aufgabe") },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                    2 -> ExtendedFloatingActionButton(
                        onClick = { showAddMetric = true },
                        icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                        text = { Text("Neuer Messwert") },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                    else -> {}
                }
            },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    val items = listOf(
                        Triple("Aufgaben", Icons.Filled.Home, 0),
                        Triple("Streaks", Icons.Filled.Star, 1),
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
                    onComplete = complete,
                    onEdit = { editing = it },
                    onOpenDaily = { showDaily = true },
                    modifier = modifier,
                )
                1 -> StreaksScreen(store, modifier = modifier)
                2 -> MetricsScreen(daily, modifier = modifier)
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
