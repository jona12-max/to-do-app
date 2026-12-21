package de.jona.todo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.ui.Alignment
import androidx.core.content.ContextCompat
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val REPO = "jona12-max/to-do-app"
private const val RELEASES_PAGE = "https://github.com/$REPO/releases/latest"

/** Ergebnis der Update-Suche. */
private sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val version: String, val downloadUrl: String) : UpdateState
    /** Konnte nicht automatisch prüfen (z. B. kein Internet oder privates Repo). */
    data object Unknown : UpdateState
}

/**
 * Fragt GitHub nach der neuesten Version. Klappt nur, wenn das Repo öffentlich ist;
 * bei einem privaten Repo antwortet GitHub ohne Anmeldung nicht, dann gibt es [UpdateState.Unknown].
 */
private suspend fun checkForUpdate(): UpdateState = withContext(Dispatchers.IO) {
    runCatching {
        val conn = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        if (conn.responseCode != 200) return@runCatching UpdateState.Unknown
        val json = JSONObject(conn.inputStream.bufferedReader().readText())
        val tag = json.getString("tag_name")               // z. B. "v1.0.7"
        val latest = tag.substringAfterLast('.').toIntOrNull() ?: return@runCatching UpdateState.Unknown
        if (latest <= BuildConfig.VERSION_CODE) {
            UpdateState.UpToDate
        } else {
            val assets = json.getJSONArray("assets")
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { it.getString("name").endsWith(".apk") }
            UpdateState.Available(
                version = tag.removePrefix("v"),
                downloadUrl = apk?.getString("browser_download_url") ?: json.getString("html_url"),
            )
        }
    }.getOrDefault(UpdateState.Unknown)
}

@Composable
fun SettingsScreen(store: Store, settings: AppSettings, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf<UpdateState>(UpdateState.Idle) }
    val openUrl = { url: String -> context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Einstellungen", style = MaterialTheme.typography.displaySmall)

        Section("App-Version") {
            Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            when (val u = update) {
                UpdateState.Idle -> Button(
                    onClick = { scope.launch { update = UpdateState.Checking; update = checkForUpdate() } },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Nach Updates suchen") }

                UpdateState.Checking -> CircularProgressIndicator()

                UpdateState.UpToDate -> Text("✅ Du hast schon die neueste Version.")

                is UpdateState.Available -> {
                    Text("🎉 Version ${u.version} ist verfügbar!")
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { openUrl(u.downloadUrl) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Update herunterladen")
                    }
                    Text(
                        "Danach die heruntergeladene Datei öffnen und „Installieren“ tippen. Deine Aufgaben bleiben erhalten.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                UpdateState.Unknown -> {
                    Text(
                        "Automatisch prüfen ging nicht. Auf der Download-Seite siehst du die neueste Version " +
                            "(Nummer hinter „Meine To-Dos 1.0.“) und kannst sie herunterladen.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { openUrl(RELEASES_PAGE) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Download-Seite öffnen")
                    }
                }
            }
        }

        NotificationSection(settings)

        CalendarSection(settings)

        Section("Aufgaben") {
            val open = store.tasks.count { !it.done }
            val done = store.tasks.count { it.done }
            val repeating = store.tasks.count { it.isRepeating }
            Text("$open offen · $done erledigt · $repeating wiederkehrend")
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = store::deleteDone,
                enabled = done > 0,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Erledigte Aufgaben löschen") }
        }

        Section("Farben") {
            Text("🔴 Rot: überfällig")
            Text("🟠 Dunkelgelb: heute fällig")
            Text("🟡 Hellgelb: in den nächsten 7 Tagen fällig")
            Text("🟢 Grün: mehr als eine Woche Zeit")
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(20.dp),
    ) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

/** Eine Erinnerung: Schalter, Beschreibung und Uhrzeit. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderRow(
    title: String,
    description: String,
    enabled: Boolean,
    minutes: Int,
    onEnabled: (Boolean) -> Unit,
    onMinutes: (Int) -> Unit,
) {
    var pickTime by remember { mutableStateOf(false) }
    Column(Modifier.padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = enabled, onCheckedChange = onEnabled)
        }
        if (enabled) {
            TextButton(onClick = { pickTime = true }) { Text("Uhrzeit: ${formatMinutes(minutes)} ändern") }
        }
    }
    if (pickTime) {
        val state = rememberTimePickerState(initialHour = minutes / 60, initialMinute = minutes % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            confirmButton = {
                TextButton(onClick = { onMinutes(state.hour * 60 + state.minute); pickTime = false }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Abbrechen") } },
            text = { TimePicker(state = state) },
        )
    }
}

@Composable
private fun NotificationSection(settings: AppSettings) {
    val context = LocalContext.current
    // Merkt sich, welche Erinnerung nach der Erlaubnis-Abfrage eingeschaltet werden soll
    var pending by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pending?.invoke(granted)
        pending = null
    }
    val reschedule = { Reminders.scheduleAll(context) }

    // Schaltet ein und fragt vorher (ab Android 13) nach der Erlaubnis für Benachrichtigungen
    fun enable(on: Boolean, apply: (Boolean) -> Unit) {
        val needsPermission = on && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pending = { granted -> if (granted) { apply(true); reschedule() } }
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            apply(on)
            reschedule()
        }
    }

    Section("Benachrichtigungen") {
        ReminderRow(
            "Tagesübersicht",
            "Jeden Morgen: was heute fällig ist und deine täglichen Punkte",
            settings.dailyOn, settings.dailyMinutes,
            onEnabled = { enable(it) { v -> settings.dailyOn = v } },
            onMinutes = { settings.dailyMinutes = it; reschedule() },
        )
        ReminderRow(
            "Wochenübersicht",
            "Jeden Sonntag: was in der nächsten Woche ansteht",
            settings.weeklyOn, settings.weeklyMinutes,
            onEnabled = { enable(it) { v -> settings.weeklyOn = v } },
            onMinutes = { settings.weeklyMinutes = it; reschedule() },
        )
        ReminderRow(
            "Überfällige Aufgaben",
            "Täglich eine Erinnerung, falls etwas überfällig ist",
            settings.overdueOn, settings.overdueMinutes,
            onEnabled = { enable(it) { v -> settings.overdueOn = v } },
            onMinutes = { settings.overdueMinutes = it; reschedule() },
        )
        Text(
            "Erinnerungen kommen ungefähr zur gewählten Zeit (Android bündelt sie manchmal, um Akku zu sparen).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun CalendarSection(settings: AppSettings) {
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        settings.calendarOn = granted
    }
    Section("Kalender") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Termine in der Tagesübersicht", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Zeigt die heutigen Termine aus dem Kalender deines Handys (nur lesen).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = settings.calendarOn,
                onCheckedChange = { on ->
                    if (on) permission.launch(Manifest.permission.READ_CALENDAR) else settings.calendarOn = false
                },
            )
        }
    }
}
