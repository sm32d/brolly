package uk.sume.brolly.ui

import uk.sume.brolly.data.active
import uk.sume.brolly.data.hasFreshNowcast
import uk.sume.brolly.data.Freshness
import uk.sume.brolly.data.Reading
import android.content.Context
import uk.sume.brolly.R
import uk.sume.brolly.data.AirBand
import uk.sume.brolly.data.PlaceWeather
import uk.sume.brolly.data.Singapore
import uk.sume.brolly.data.Sky
import uk.sume.brolly.data.UvBand
import uk.sume.brolly.data.band
import uk.sume.brolly.data.needsAttention
import uk.sume.brolly.data.uvBand

/** One honest sentence that answers the glance question: what is the sky doing and what changes next. */
fun headline(c: Context, w: PlaceWeather, now: Long = System.currentTimeMillis()): String {
    val elapsed = ((now - w.fetchedAtMs) / 60_000L).coerceAtLeast(0)
    val minutes = w.minutesToRain?.minus(elapsed.toInt())
    val currentPrecip = w.active("rain", now)
    val gauge = w.readings.firstOrNull { it.kind == "rain" }
    val forecast = w.nowcastText?.takeIf { w.hasFreshNowcast(now) }
    val first = when {
        elapsed >= 60 -> c.getString(R.string.last_update, ageText(c, elapsed.toInt()))
        gauge != null && gauge.freshness(now) == Freshness.Delayed && w.rainMmH >= 0.1 ->
            c.getString(R.string.rain_observed, ageText(c, gauge.ageMinutes(now)))
        currentPrecip && w.sky == Sky.Snow -> c.getString(R.string.sky_snow)
        currentPrecip && w.rainMmH >= 0.1 -> when (w.sky) {
            Sky.Thunder -> c.getString(R.string.sky_thunder)
            Sky.Drizzle -> c.getString(R.string.sky_drizzle)
            else -> c.getString(R.string.rain_now)
        }
        forecast != null -> {
            val fmt = android.text.format.DateFormat.getTimeFormat(c).apply {
                timeZone = java.util.TimeZone.getTimeZone("Asia/Singapore")
            }
            c.getString(if (Singapore.isWet(forecast)) R.string.nowcast_window else R.string.forecast_until,
                forecast.substringBefore(" ("), fmt.format(java.util.Date(w.nowcastEnd)))
        }
        !currentPrecip || w.hasFreshNowcast(now) || (minutes != null && minutes <= 0) -> c.getString(R.string.rain_unavailable)
        minutes != null && w.snowNext -> if (minutes < 120) c.getString(R.string.snow_in_min, roundTo15(minutes))
            else c.getString(R.string.snow_in_h, (minutes + 30) / 60)
        minutes != null && minutes < 120 -> c.getString(R.string.rain_in_min, roundTo15(minutes))
        minutes != null -> c.getString(R.string.rain_in_h, (minutes + 30) / 60)
        else -> when (w.sky) {
            Sky.Clear -> c.getString(R.string.sky_clear)
            Sky.PartlyCloudy -> c.getString(R.string.sky_partly)
            Sky.Overcast -> c.getString(R.string.sky_overcast)
            Sky.Haze -> c.getString(R.string.sky_haze)
            else -> c.getString(R.string.no_rain_detected)
        }
    }
    val air = w.air?.takeIf { w.active("air", now) }?.band()
    val uv = w.uv?.takeIf { w.active("uv", now) }?.let { uvBand(it) }
    val airWord = air?.let { airLabel(c, it) }
    val uvWord = uv?.takeIf { it >= UvBand.High }?.let { uvLabel(c, it) }
    val second = when {
        airWord != null && uvWord != null -> c.getString(R.string.air_uv_is, airWord, uvWord)
        airWord != null -> c.getString(R.string.air_is, airWord)
        uvWord != null -> c.getString(R.string.uv_is, uvWord)
        else -> null
    }
    val urgentAir = air?.needsAttention() == true
    return (if (urgentAir) listOfNotNull(second, first) else listOfNotNull(first, second)).joinToString(" ")
}

// The model runs on a 15-minute grid, so never claim finer than that.
private fun roundTo15(min: Int): Int = ((min + 7) / 15 * 15).coerceAtLeast(15)

/** The current condition in one or two words, for the hero and the daily rows. */
internal fun skyWordRes(sky: Sky): Int = when (sky) {
    Sky.Clear -> R.string.sky_word_clear
    Sky.PartlyCloudy -> R.string.sky_word_partly
    Sky.Overcast -> R.string.sky_word_overcast
    Sky.Haze -> R.string.sky_word_haze
    Sky.Drizzle -> R.string.sky_word_drizzle
    Sky.Rain -> R.string.sky_word_rain
    Sky.Thunder -> R.string.sky_word_thunder
    Sky.Snow -> R.string.sky_word_snow
}

fun airLabel(c: Context, b: AirBand): String = c.getString(
    when (b) {
        AirBand.Good -> R.string.air_good
        AirBand.Moderate -> R.string.air_moderate
        AirBand.UnhealthyForSensitiveGroups -> R.string.air_unhealthy_sensitive_groups
        AirBand.Unhealthy -> R.string.air_unhealthy
        AirBand.VeryUnhealthy -> R.string.air_very_unhealthy
        AirBand.Hazardous -> R.string.air_hazardous
    },
)

fun uvLabel(c: Context, b: UvBand): String = c.getString(
    when (b) {
        UvBand.Low -> R.string.uv_low
        UvBand.Moderate -> R.string.uv_moderate
        UvBand.High -> R.string.uv_high
        UvBand.VeryHigh -> R.string.uv_very_high
        UvBand.Extreme -> R.string.uv_extreme
    },
)

internal fun Reading.ageLabel(c: Context, now: Long): String {
    val age = ageText(c, ageMinutes(now))
    return if (freshness(now) == Freshness.Delayed) c.getString(R.string.delayed_age, age) else age
}

fun ageText(c: Context, minutes: Int): String = when {
    minutes < 1 -> c.getString(R.string.age_now)
    minutes < 90 -> c.getString(R.string.age_min, minutes)
    else -> c.getString(R.string.age_h, minutes / 60)
}
