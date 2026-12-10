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
        w.neaTiming && w.nowcastWet -> c.getString(R.string.rain_nowcast)
        w.neaTiming && outlookLine(c, w) != null -> outlookLine(c, w)!!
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

/** NEA's next wet stretch in its 24-hour forecast, as a sentence ("Showers expected this afternoon."), or null if none. */
private fun outlookLine(c: Context, w: PlaceWeather): String? {
    val now = System.currentTimeMillis()
    val zone = java.time.ZoneId.of("Asia/Singapore")
    // a stretch already under way only counts while more than an hour of it is left
    val p = w.outlook.firstOrNull { it.wet && it.endMs - now > 60 * 60_000L } ?: return null
    val start = java.time.Instant.ofEpochMilli(maxOf(p.startMs, now)).atZone(zone)
    val tomorrow = p.startMs > now && start.toLocalDate() != java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val part = java.time.Instant.ofEpochMilli(p.startMs).atZone(zone).hour.let { if (it in 5..11) 0 else if (it in 12..17) 1 else if (it in 0..4) 3 else 2 }
    return c.getString(
        when {
            part == 3 -> R.string.rain_overnight
            tomorrow -> intArrayOf(R.string.rain_tomorrow_morning, R.string.rain_tomorrow_afternoon, R.string.rain_tomorrow_night)[part]
            else -> intArrayOf(R.string.rain_this_morning, R.string.rain_this_afternoon, R.string.rain_tonight)[part]
        },
    )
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
