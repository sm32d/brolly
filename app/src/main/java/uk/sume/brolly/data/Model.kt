package uk.sume.brolly.data

import kotlinx.serialization.Serializable

enum class Sky { Clear, PartlyCloudy, Overcast, Haze, Drizzle, Rain, Thunder, Snow }

/** How much to trust a reading right now. Drawn as line form in the UI, never colour alone. */
enum class Freshness { Live, Delayed, Model, Stale }

@Serializable
data class Place(
    val id: String,
    val name: String,
    val region: String = "",
    val country: String = "",
    val countryCode: String = "",
    val lat: Double,
    val lon: Double,
    /** Station the user chose to drive the hero, per reading kind (kind -> station name). */
    val pinned: Map<String, String> = emptyMap(),
    val rainAlerts: Boolean = false,
    val rainEnds: Boolean = false,
)

@Serializable
data class Reading(
    val kind: String, // temp | rain | humidity | wind | uv | air | pm25
    val value: Double,
    val unit: String,
    val station: String,
    val source: String,
    val observedAtMs: Long,
    val cadenceMin: Int,
    val modelled: Boolean = false,
    /** Straight-line distance from the place to the station; null for model data. */
    val distanceKm: Double? = null,
) {
    fun freshness(nowMs: Long): Freshness = when {
        kind == "rain" && !modelled && source == Singapore.SOURCE -> when {
            nowMs - observedAtMs > 30 * 60_000L -> Freshness.Stale
            nowMs - observedAtMs > Singapore.RAIN_LIVE_MS -> Freshness.Delayed
            else -> Freshness.Live
        }
        ageMinutes(nowMs) > cadenceMin * 2 -> Freshness.Stale
        modelled -> Freshness.Model
        else -> Freshness.Live
    }

    fun ageMinutes(nowMs: Long): Int = ((nowMs - observedAtMs) / 60_000L).toInt().coerceAtLeast(0)
}

@Serializable
data class HourPoint(
    val timeMs: Long,
    val tempC: Double,
    val rainMm: Double,
    val sky: Sky,
    val isDay: Boolean,
    val rainKnown: Boolean = false,
    val rainChance: Int? = null,
)

/** One day of the daily forecast. dayStartMs is local midnight; offsetS is that place's UTC offset, so the day name is the place's own. */
@Serializable
data class DayPoint(
    val dayStartMs: Long,
    val offsetS: Int,
    val highC: Double,
    val lowC: Double,
    val sky: Sky,
    /** NEA's own summary line ("Afternoon thundery showers"), when it wrote one. */
    val summary: String? = null,
    /** Chance of rain, 0-100, where the source gives one. */
    val rainChance: Int? = null,
)

/** One stretch of NEA's 24-hour forecast for the area (morning, afternoon, night), as NEA wrote it. */
@Serializable
data class OutlookPeriod(val startMs: Long, val endMs: Long, val text: String, val wet: Boolean)

enum class Pollutant { PM25, PM10, NO2, O3, SO2, CO }

/** Averaging window reported by the source; never conflate hourly model values with 24h means. */
enum class PollutantWindow { Current, Hour1, Hour1Max, Hour8Max, Hour24 }

@Serializable
data class PollutantReading(
    val pollutant: Pollutant,
    /** Stored in µg/m³ for PM2.5, PM10, NO₂, O₃ and SO₂; mg/m³ for CO. */
    val value: Double,
    val unit: String,
    val window: PollutantWindow = PollutantWindow.Current,
    /** Official regional sub-index when published by the source (e.g. NEA PSI sub-index). */
    val subIndex: Int? = null,
    /** Separate observation time for readings published independently of the index. */
    val observedAtMs: Long? = null,
)

@Serializable
data class AirQuality(
    val value: Int,
    val scale: String,
    val source: String,
    val observedAtMs: Long,
    val pollutants: List<PollutantReading> = emptyList(),
)

@Serializable
data class SunTimes(val date: String, val riseMs: Long?, val setMs: Long?)

@Serializable
data class PlaceWeather(
    val placeId: String,
    val zone: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val nowcastEnd: Long = 0,
    val nowcastText: String? = null,
    val snowNext: Boolean = false,
    val todayRange: DayPoint? = null,
    val neaDays: Boolean = false,
    val fetchedAtMs: Long,
    val tempC: Double,
    val tempSource: String,
    val tempObservedAtMs: Long,
    val tempModelled: Boolean,
    val sky: Sky,
    val isDay: Boolean,
    val rainMmH: Double,
    val humidity: Int?,
    val windKmh: Double?,
    val windFromDeg: Int?,
    val uv: Double?,
    val air: AirQuality?,
    val minutesToRain: Int?,
    val hours: List<HourPoint>,
    val readings: List<Reading>,
    /** Gauge behind rainMmH when it is measured, so the hero can name it when it differs from the temperature station. */
    val rainSource: String? = null,

    /** NEA's 24-hour forecast periods for the area, soonest first. Empty outside Singapore. */
    val outlook: List<OutlookPeriod> = emptyList(),
    /** True when rain timing comes from NEA, not from the global model. */
    val neaTiming: Boolean = false,
    val neaUpdatedMs: Long = 0,
    val feelsLikeC: Double? = null,
    val currentChance: Int? = null,
    val days: List<DayPoint> = emptyList(),
    val sunTimes: List<SunTimes> = emptyList(),
    val windDirectionTimeMs: Long? = null,
)

internal fun List<Reading>.hourlyPm25(now: Long): Reading? =
    firstOrNull { it.kind == "pm25" && !it.modelled && it.observedAtMs <= now && it.freshness(now) != Freshness.Stale }

// Older debug caches stored the separate hourly observation inside the PSI breakdown.
internal fun PlaceWeather.restoreHourlyPm25(): PlaceWeather {
    if (air?.scale != "PSI" || readings.any { it.kind == "pm25" }) return this
    val hourly = air.pollutants.firstOrNull {
        it.pollutant == Pollutant.PM25 && it.window == PollutantWindow.Hour1
    } ?: return this
    val index = readings.firstOrNull { it.kind == "air" && it.unit == "PSI" } ?: return this
    val reading = index.copy(kind = "pm25", value = hourly.value, unit = hourly.unit,
        observedAtMs = hourly.observedAtMs ?: return this)
    return copy(air = air.copy(pollutants = air.pollutants - hourly), readings = readings + reading)
}

data class WeatherState(
    val weather: PlaceWeather? = null,
    val loading: Boolean = false,
    val failed: Boolean = false,
) {
    internal fun acceptCached(incoming: PlaceWeather): WeatherState {
        val previous = weather?.fetchedAtMs ?: Long.MIN_VALUE
        if (incoming.fetchedAtMs < previous) return this
        // Rain-only writes share the report timestamp and cannot clear a full refresh failure.
        return copy(weather = incoming, failed = failed && incoming.fetchedAtMs == previous)
    }
}

/** Singapore PSI and US AQI use different bands; keep the legend and classification in sync. */
enum class AirBand { Good, Moderate, UnhealthyForSensitiveGroups, Unhealthy, VeryUnhealthy, Hazardous }

data class AirBandRange(val low: Int, val band: AirBand)

private val psiBands = listOf(
    AirBandRange(0, AirBand.Good),
    AirBandRange(51, AirBand.Moderate),
    AirBandRange(101, AirBand.Unhealthy),
    AirBandRange(201, AirBand.VeryUnhealthy),
    AirBandRange(301, AirBand.Hazardous),
)

private val usAqiBands = listOf(
    AirBandRange(0, AirBand.Good),
    AirBandRange(51, AirBand.Moderate),
    AirBandRange(101, AirBand.UnhealthyForSensitiveGroups),
    AirBandRange(151, AirBand.Unhealthy),
    AirBandRange(201, AirBand.VeryUnhealthy),
    AirBandRange(301, AirBand.Hazardous),
)

fun airBands(scale: String): List<AirBandRange> = if (scale == "PSI") psiBands else usAqiBands

fun AirQuality.band(): AirBand = airBands(scale).let { ranges ->
    (ranges.lastOrNull { value >= it.low } ?: ranges.first()).band
}

/** Air quality above moderate leads the headline, including risk to sensitive groups. */
fun AirBand.needsAttention(): Boolean = when (this) {
    AirBand.Good, AirBand.Moderate -> false
    AirBand.UnhealthyForSensitiveGroups, AirBand.Unhealthy, AirBand.VeryUnhealthy, AirBand.Hazardous -> true
}

/** NEA's official four bands for 1-hour PM2.5 concentration (µg/m³). */
enum class Pm25Band { Normal, Elevated, High, VeryHigh }

data class Pm25BandRange(val low: Int, val band: Pm25Band)

val pm25Bands = listOf(
    Pm25BandRange(0, Pm25Band.Normal),
    Pm25BandRange(56, Pm25Band.Elevated),
    Pm25BandRange(151, Pm25Band.High),
    Pm25BandRange(251, Pm25Band.VeryHigh),
)

fun pm25Band(ugM3: Double): Pm25Band =
    (pm25Bands.lastOrNull { Math.round(ugM3) >= it.low } ?: pm25Bands.first()).band

enum class UvBand { Low, Moderate, High, VeryHigh, Extreme }

fun uvBand(uv: Double): UvBand = when {
    uv < 3 -> UvBand.Low
    uv < 6 -> UvBand.Moderate
    uv < 8 -> UvBand.High
    uv < 11 -> UvBand.VeryHigh
    else -> UvBand.Extreme
}

fun PlaceWeather.active(kind: String, now: Long): Boolean =
    readings.firstOrNull { it.kind == kind }?.let { it.freshness(now) != Freshness.Stale } == true

fun PlaceWeather.futureHours(now: Long) = hours.filter { it.timeMs > now }.take(24)

fun DayPoint.isToday(now: Long, zone: String?): Boolean {
    val local = zone?.let { java.time.ZoneId.of(it) } ?: java.time.ZoneOffset.ofTotalSeconds(offsetS)
    return java.time.Instant.ofEpochMilli(dayStartMs).atZone(local).toLocalDate() ==
        java.time.Instant.ofEpochMilli(now).atZone(local).toLocalDate()
}

fun PlaceWeather.hasFreshNowcast(now: Long) =
    neaTiming && now < nowcastEnd && neaUpdatedMs > 0 && now - neaUpdatedMs <= 30 * 60_000L

// The 24-hour regional feed has its own validity intervals, independent of the 2-hour nowcast.
fun PlaceWeather.regionalPeriods(now: Long) = outlook.filter { it.endMs > now }.take(4)
