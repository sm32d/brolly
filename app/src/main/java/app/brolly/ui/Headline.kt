package app.brolly.ui

import android.content.Context
import app.brolly.R
import app.brolly.data.AirBand
import app.brolly.data.PlaceWeather
import app.brolly.data.Sky
import app.brolly.data.UvBand
import app.brolly.data.band
import app.brolly.data.uvBand

/** One honest sentence that answers the glance question: what is the sky doing and what changes next. */
fun headline(c: Context, w: PlaceWeather): String {
    val first = when {
        w.minutesToRain == 0 || w.sky == Sky.Rain || w.sky == Sky.Thunder || w.sky == Sky.Drizzle -> when (w.sky) {
            Sky.Thunder -> c.getString(R.string.sky_thunder)
            Sky.Drizzle -> c.getString(R.string.sky_drizzle)
            else -> if (w.minutesToRain == 0) c.getString(R.string.rain_now) else c.getString(R.string.sky_rain)
        }
        w.sky == Sky.Snow -> c.getString(R.string.sky_snow)
        w.minutesToRain != null && w.minutesToRain in 1..119 -> c.getString(R.string.rain_in_min, roundTo15(w.minutesToRain))
        w.minutesToRain != null -> c.getString(R.string.rain_in_h, (w.minutesToRain + 30) / 60)
        else -> when (w.sky) {
            Sky.Clear -> c.getString(R.string.sky_clear)
            Sky.PartlyCloudy -> c.getString(R.string.sky_partly)
            Sky.Overcast -> c.getString(R.string.sky_overcast)
            Sky.Haze -> c.getString(R.string.sky_haze)
            else -> c.getString(R.string.no_rain)
        }
    }
    val air = w.air?.band()
    val uv = w.uv?.let { uvBand(it) }
    val airWord = air?.let { airLabel(c, it) }
    val uvWord = uv?.takeIf { it >= UvBand.High }?.let { uvLabel(c, it) }
    val second = when {
        airWord != null && uvWord != null -> c.getString(R.string.air_uv_is, airWord, uvWord)
        airWord != null -> c.getString(R.string.air_is, airWord)
        uvWord != null -> c.getString(R.string.uv_is, uvWord)
        else -> null
    }
    return listOfNotNull(first, second).joinToString(" ")
}

// The model runs on a 15-minute grid, so never claim finer than that.
private fun roundTo15(min: Int): Int = ((min + 7) / 15 * 15).coerceAtLeast(15)

fun airLabel(c: Context, b: AirBand): String = c.getString(
    when (b) {
        AirBand.Good -> R.string.air_good
        AirBand.Moderate -> R.string.air_moderate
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

fun ageText(c: Context, minutes: Int): String = when {
    minutes < 1 -> c.getString(R.string.age_now)
    minutes < 90 -> c.getString(R.string.age_min, minutes)
    else -> c.getString(R.string.age_h, minutes / 60)
}
