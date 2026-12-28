package uk.sume.brolly.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class TempUnit { C, F }
enum class RainUnit { MmH, InH }
enum class WindUnit { Kmh, Mph, Ms }

/** Follow the system's animation setting, or hold the sky still whatever the system says. */
enum class MotionMode { System, Calm }

data class Prefs(
    val temp: TempUnit = TempUnit.C,
    val rain: RainUnit = RainUnit.MmH,
    val wind: WindUnit = WindUnit.Kmh,
    val motion: MotionMode = MotionMode.System,
    val widgetMinutes: Int = 30,
)

/**
 * The few things a person can change. Held as Compose state, so any screen that formats a value or
 * draws the sky recomposes the moment a setting changes; stored in SharedPreferences between runs.
 * Data stays metric everywhere inside the app: units are applied only when a value is shown (see ui/Units.kt).
 */
object UserSettings {
    private var store: android.content.SharedPreferences? = null

    var prefs by mutableStateOf(Prefs())
        private set

    private lateinit var app: Context

    @Synchronized fun init(context: Context) {
        app = context.applicationContext
        if (store != null) return
        val sp = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        store = sp
        prefs = Prefs(
            temp = sp.read("temp", TempUnit.C),
            rain = sp.read("rain", RainUnit.MmH),
            wind = sp.read("wind", WindUnit.Kmh),
            motion = sp.read("motion", MotionMode.System),
            widgetMinutes = sp.getInt("widgetMinutes", 30),
        )
    }

    fun update(change: (Prefs) -> Prefs) {
        val next = change(prefs)
        prefs = next
        store?.edit()
            ?.putString("temp", next.temp.name)
            ?.putString("rain", next.rain.name)
            ?.putString("wind", next.wind.name)
            ?.putString("motion", next.motion.name)
            ?.putInt("widgetMinutes", next.widgetMinutes)
            ?.apply()
        if (store != null) uk.sume.brolly.widgets.Widgets.changed(app, reschedule = true)
    }

    private inline fun <reified T : Enum<T>> android.content.SharedPreferences.read(key: String, default: T): T =
        getString(key, null)?.let { s -> runCatching { enumValueOf<T>(s) }.getOrNull() } ?: default
}
