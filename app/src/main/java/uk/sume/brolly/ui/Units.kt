package uk.sume.brolly.ui

import uk.sume.brolly.data.RainUnit
import uk.sume.brolly.data.TempUnit
import uk.sume.brolly.data.UserSettings
import uk.sume.brolly.data.WindUnit
import kotlin.math.roundToInt

/**
 * The only place a value becomes text in the person's units. Everything stored and compared inside the app is
 * metric (°C, mm/h, km/h); call these when showing a value, never before. They read Compose state, so the
 * screen that calls them redraws when a setting changes.
 */
object Fmt {
    fun temp(c: Double): Double = if (UserSettings.prefs.temp == TempUnit.F) c * 9.0 / 5.0 + 32.0 else c

    fun tempInt(c: Double): String = "${temp(c).roundToInt()}°"

    fun tempOne(c: Double): String = "%.1f°".format(temp(c))

    private fun rainNumber(mmH: Double): String = when (UserSettings.prefs.rain) {
        RainUnit.MmH -> if (mmH < 0.05) "0" else if (mmH >= 10) "%.0f".format(mmH) else "%.1f".format(mmH)
        RainUnit.InH -> (mmH / 25.4).let { v -> if (v < 0.005) "0" else if (v >= 1) "%.1f".format(v) else "%.2f".format(v) }
    }

    fun rainUnit(): String = if (UserSettings.prefs.rain == RainUnit.InH) "in/h" else "mm/h"

    fun rain(mmH: Double): String = "${rainNumber(mmH)} ${rainUnit()}"

    fun windUnit(): String = when (UserSettings.prefs.wind) {
        WindUnit.Kmh -> "km/h"
        WindUnit.Mph -> "mph"
        WindUnit.Ms -> "m/s"
    }

    fun wind(kmh: Double): String {
        val v = when (UserSettings.prefs.wind) {
            WindUnit.Kmh -> kmh
            WindUnit.Mph -> kmh * 0.621371
            WindUnit.Ms -> kmh / 3.6
        }
        return "${v.roundToInt()} ${windUnit()}"
    }
}
