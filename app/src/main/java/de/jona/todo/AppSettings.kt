package de.jona.todo

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf

/** Einstellungen der App (Benachrichtigungen, Kalender). Uhrzeiten in Minuten ab Mitternacht. */
class AppSettings private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    companion object {
        @Volatile private var instance: AppSettings? = null
        fun get(context: Context): AppSettings =
            instance ?: synchronized(this) {
                instance ?: AppSettings(context.applicationContext).also { instance = it }
            }
    }

    private fun bool(key: String, default: Boolean) = mutableStateOf(prefs.getBoolean(key, default))
    private fun int(key: String, default: Int) = mutableIntStateOf(prefs.getInt(key, default))

    private val _dailyOn = bool("dailyOn", false)
    private val _dailyMinutes = int("dailyMinutes", 7 * 60 + 30)
    private val _weeklyOn = bool("weeklyOn", false)
    private val _weeklyMinutes = int("weeklyMinutes", 18 * 60)
    private val _overdueOn = bool("overdueOn", false)
    private val _overdueMinutes = int("overdueMinutes", 18 * 60)
    private val _calendarOn = bool("calendarOn", false)

    /** Morgens: was heute ansteht. */
    var dailyOn by PrefBool(_dailyOn, "dailyOn")
    var dailyMinutes by PrefInt(_dailyMinutes, "dailyMinutes")
    /** Sonntags: Übersicht der nächsten Woche. */
    var weeklyOn by PrefBool(_weeklyOn, "weeklyOn")
    var weeklyMinutes by PrefInt(_weeklyMinutes, "weeklyMinutes")
    /** Täglich: Erinnerung an überfällige Aufgaben. */
    var overdueOn by PrefBool(_overdueOn, "overdueOn")
    var overdueMinutes by PrefInt(_overdueMinutes, "overdueMinutes")
    /** Termine aus dem Handy-Kalender auf der Tagesseite zeigen. */
    var calendarOn by PrefBool(_calendarOn, "calendarOn")

    private inner class PrefBool(val state: androidx.compose.runtime.MutableState<Boolean>, val key: String) {
        operator fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>) = state.value
        operator fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: Boolean) {
            state.value = value
            prefs.edit().putBoolean(key, value).apply()
        }
    }

    private inner class PrefInt(val state: androidx.compose.runtime.MutableIntState, val key: String) {
        operator fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>) = state.intValue
        operator fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: Int) {
            state.intValue = value
            prefs.edit().putInt(key, value).apply()
        }
    }
}

fun formatMinutes(minutes: Int) = "%02d:%02d Uhr".format(minutes / 60, minutes % 60)
