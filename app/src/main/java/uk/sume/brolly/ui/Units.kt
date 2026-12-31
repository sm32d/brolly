package uk.sume.brolly.ui

import android.content.Context
import java.util.Locale
import uk.sume.brolly.R
import uk.sume.brolly.data.Pollutant
import uk.sume.brolly.data.PollutantReading
import uk.sume.brolly.data.Reading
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
    fun temp(c: Double, unit: TempUnit = UserSettings.prefs.temp): Double =
        if (unit == TempUnit.F) c * 9.0 / 5.0 + 32.0 else c

    fun tempInt(c: Double): String = "${temp(c).roundToInt()}°"

    fun tempOne(c: Double): String = "%.1f°".format(temp(c))

    private fun rainNumber(mmH: Double): String = when (UserSettings.prefs.rain) {
        RainUnit.MmH -> if (mmH < 0.05) "0" else if (mmH >= 10) "%.0f".format(mmH) else "%.1f".format(mmH)
        RainUnit.InH -> (mmH / 25.4).let { v -> if (v < 0.005) "0" else if (v >= 1) "%.1f".format(v) else "%.2f".format(v) }
    }

    fun rainUnit(unit: RainUnit) = if (unit == RainUnit.InH) R.string.unit_in_h else R.string.unit_mm_h

    fun rain(ctx: Context, mmH: Double): String =
        ctx.getString(R.string.with_unit, rainNumber(mmH), ctx.getString(rainUnit(UserSettings.prefs.rain)))

    fun windUnit(unit: WindUnit) = when (unit) {
        WindUnit.Kmh -> R.string.unit_kmh
        WindUnit.Mph -> R.string.unit_mph
        WindUnit.Ms -> R.string.unit_ms
    }

    fun wind(ctx: Context, kmh: Double, unit: WindUnit = UserSettings.prefs.wind): String {
        val v = when (unit) {
            WindUnit.Kmh -> kmh
            WindUnit.Mph -> kmh * 0.621371
            WindUnit.Ms -> kmh / 3.6
        }
        return ctx.getString(R.string.with_unit, v.roundToInt().toString(), ctx.getString(windUnit(unit)))
    }

    /** Formats a pollutant concentration without implying precision the upstream feed did not report. */
    fun pollutantNumber(p: PollutantReading, locale: Locale = Locale.getDefault()): String = when {
        p.pollutant == Pollutant.CO && p.value == 0.0 && (p.subIndex ?: 0) > 0 -> "< 1"
        p.pollutant == Pollutant.CO && p.value >= 10.0 -> "%.0f".format(locale, p.value)
        p.pollutant == Pollutant.CO && p.value > 0.0 && p.value < 1.0 -> "%.2f".format(locale, p.value)
        p.pollutant == Pollutant.CO && p.value == 0.0 -> "0"
        p.pollutant == Pollutant.CO -> "%.1f".format(locale, p.value)
        p.value >= 100.0 || p.value % 1.0 == 0.0 -> "%.0f".format(locale, p.value)
        else -> "%.1f".format(locale, p.value)
    }

    fun pollutantUnit(p: PollutantReading): String =
        if (p.unit == "mg/m³") "mg/m³" else "µg/m³"

    fun hourlyPm25Number(reading: Reading): String = "%d".format(reading.value.roundToInt())

    fun hourlyPm25(ctx: Context, reading: Reading): String =
        ctx.getString(R.string.with_unit, hourlyPm25Number(reading), reading.unit)

    fun pollutant(ctx: Context, p: PollutantReading): String =
        ctx.getString(R.string.with_unit, pollutantNumber(p), pollutantUnit(p))
}
