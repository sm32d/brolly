package uk.sume.brolly.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.OffsetDateTime
import kotlin.math.cos
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Country adapter for Singapore (NEA via data.gov.sg open real-time APIs).
 * Adds station-level readings, PSI and the 2-hour area forecast on top of the global baseline.
 */
object Singapore {
    private const val BASE = "https://api-open.data.gov.sg/v2/real-time/api"
    internal const val SOURCE = "NEA via data.gov.sg"
    internal const val RAIN_LIVE_MS = 10 * 60_000L
    private val json = Json { ignoreUnknownKeys = true }

    // National feeds are the same for every place, so share one snapshot for a few minutes.
    // This also keeps us well inside the open API's rate limit.
    private data class Snapshot(val fetched: Long, val recheck: Long, val body: String)
    private val snapshots = HashMap<String, Snapshot>()
    private const val TTL_MS = 4 * 60_000L

    // A late batch must not get another four minutes in cache. Share a short window
    // across places and the prefetch/parse passes, even when NEA is behind.
    internal fun rainRecheckAt(fetched: Long, observed: Long): Long =
        (observed + RAIN_LIVE_MS).coerceIn(fetched + 20_000L, fetched + TTL_MS)

    private fun snapshot(path: String, body: String): Snapshot {
        val fetched = System.currentTimeMillis()
        val recheck = if (path == "rainfall") {
            val observed = runCatching {
                val data = json.parseToJsonElement(body).jsonObject["data"]!!.jsonObject
                val stamp = data["readings"]!!.jsonArray.first().jsonObject["timestamp"]!!.jsonPrimitive.content
                OffsetDateTime.parse(stamp).toInstant().toEpochMilli()
            }.getOrDefault(0L)
            rainRecheckAt(fetched, observed)
        } else fetched + ttl(path)
        return Snapshot(fetched, recheck, body)
    }

    // The day's forecast changes a few times a day, so it is fetched far less often than the live readings.
    private fun ttl(path: String) = if (path == "twenty-four-hr-forecast" || path == "four-day-outlook") 30 * 60_000L else TTL_MS
    // A forecast that is a few hours old still beats showing nothing when the open API is busy.
    private const val STALE_OK_MS = 6 * 3_600_000L

    private val requests = java.util.concurrent.ConcurrentHashMap<String, Mutex>()
    private val failed = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val pacing = Mutex()
    private val resumeAt = java.util.concurrent.atomic.AtomicLong()

    // All endpoints share the same budget, including retries. Recheck after sleeping
    // because a response in flight can extend the cooldown while a caller waits.
    private suspend fun awaitTurn() = pacing.withLock {
        delay(450)
        while (true) {
            val remaining = resumeAt.get() - android.os.SystemClock.elapsedRealtime()
            if (remaining <= 0) break
            delay(remaining)
        }
    }

    // Retry deadlines measure elapsed time, even when the device clock is corrected.
    internal fun retryDelayMs(lastFailure: Long?, elapsed: Long): Long =
        if (lastFailure == null) 0L else (15_000L - (elapsed - lastFailure)).coerceIn(0L, 15_000L)

    internal fun remainingCooldownMs(): Long {
        val elapsed = android.os.SystemClock.elapsedRealtime()
        return failed.values.maxOfOrNull { retryDelayMs(it, elapsed) } ?: 0L
    }

    private suspend fun getShared(path: String): String =
        requests.computeIfAbsent(path) { Mutex() }.withLock {
            val waitMs = retryDelayMs(failed[path], android.os.SystemClock.elapsedRealtime())
            if (path == "pm25" && waitMs > 0) pm25Log { "feed cooldown remainingMs=$waitMs" }
            check(waitMs == 0L)
            try {
                download(path)
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                failed[path] = android.os.SystemClock.elapsedRealtime()
                throw e
            }
        }

    private suspend fun download(path: String): String {
        val now = System.currentTimeMillis()
        synchronized(snapshots) { snapshots[path]?.takeIf { now in it.fetched until it.recheck } }?.let {
            if (path == "pm25") pm25Log { "snapshot hit ageSec=${(now - it.fetched) / 1000}" }
            return it.body
        }
        var failure: Throwable? = null
        for (attempt in 0..1) {
            awaitTurn()
            val got = runCatching { Http.get("$BASE/$path") }
            got.getOrNull()?.let { body ->
                val fresh = snapshot(path, body)
                synchronized(snapshots) { snapshots[path] = fresh }
                if (path == "pm25") pm25Log { "feed success attempt=${attempt + 1}" }
                return body
            }
            failure = got.exceptionOrNull()
            currentCoroutineContext().ensureActive()
            if (path == "pm25") pm25Log { "feed failure attempt=${attempt + 1} cause=${got.exceptionOrNull()?.pm25Failure()}" }
            if ((failure as? HttpException)?.code != 429) break
            resumeAt.set(android.os.SystemClock.elapsedRealtime() + 1500L)
        }
        if (path == "two-hr-forecast" || path == "twenty-four-hr-forecast") {
            throw failure ?: IllegalStateException("Forecast unavailable")
        }
        // still failing: an older snapshot, if we have one, rather than nothing
        synchronized(snapshots) { snapshots[path]?.takeIf { now - it.fetched in 0L until STALE_OK_MS } }?.let {
            if (path == "pm25") pm25Log { "snapshot fallback ageSec=${(now - it.fetched) / 1000}" }
            return it.body
        }
        throw failure ?: IllegalStateException("no data for $path")
    }

    /**
     * "Yishun" for a point in Yishun: the nearest NEA forecast area, for naming a spot the phone's geocoder can only
     * call "Singapore". Uses the shared 2-hour snapshot, so it is usually no extra request. Null when offline or
     * when no area is within 3 km.
     */
    suspend fun areaName(lat: Double, lon: Double): String? = runCatching {
        val root = json.parseToJsonElement(getShared("two-hr-forecast")).jsonObject["data"]!!.jsonObject
        forecastAreas(root).nearest(lat, lon)?.takeIf { dist(lat, lon, it.lat, it.lon) <= 3.0 }?.name
    }.getOrNull()

    internal data class ForecastArea(val name: String, val lat: Double, val lon: Double)

    private fun forecastAreas(root: JsonObject) = root["area_metadata"]!!.jsonArray.map {
        val o = it.jsonObject
        val location = o["label_location"]!!.jsonObject
        ForecastArea(o["name"]!!.jsonPrimitive.content, location["latitude"]!!.jsonPrimitive.content.toDouble(),
            location["longitude"]!!.jsonPrimitive.content.toDouble())
    }

    internal fun List<ForecastArea>.nearest(lat: Double, lon: Double) =
        minByOrNull { dist(lat, lon, it.lat, it.lon) }

    internal suspend fun alertAreas(): List<ForecastArea> = try {
        forecastAreas(json.parseToJsonElement(getShared("two-hr-forecast")).jsonObject["data"]!!.jsonObject)
    } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        emptyList()
    }

    fun covers(lat: Double, lon: Double): Boolean = lat in 1.15..1.50 && lon in 103.55..104.10
    fun covers(p: Place): Boolean = p.lat in 1.15..1.50 && p.lon in 103.55..104.10

    class Result(
        val readings: List<Reading>,
        val temp: Reading?,
        val rain: Reading?,
        val humidity: Reading?,
        val wind: Reading?,
        val air: AirQuality?,
        val sky: Sky?,
        val outlook: String?,
        val validUntil: Long,
        val periods: List<OutlookPeriod> = emptyList(),
        val days: List<DayPoint> = emptyList(),
        val updatedMs: Long = 0,
    )

    private class Station(val id: String, val name: String, val lat: Double, val lon: Double)

    private suspend fun station(p: Place, path: String, kind: String, unit: String, cadence: Int, scale: Double = 1.0): List<Reading> {
        val root = runCatching { json.parseToJsonElement(getShared(path)).jsonObject["data"]!!.jsonObject }.getOrNull() ?: return emptyList()
        val stations = root["stations"]!!.jsonArray.map {
            val o = it.jsonObject
            val loc = o["location"]!!.jsonObject
            Station(
                o["id"]!!.jsonPrimitive.content,
                o["name"]!!.jsonPrimitive.content,
                loc["latitude"]!!.jsonPrimitive.content.toDouble(),
                loc["longitude"]!!.jsonPrimitive.content.toDouble(),
            )
        }.associateBy { it.id }
        val latest = root["readings"]!!.jsonArray.firstOrNull()?.jsonObject ?: return emptyList()
        val at = OffsetDateTime.parse(latest["timestamp"]!!.jsonPrimitive.content).toInstant().toEpochMilli()
        return latest["data"]!!.jsonArray.mapNotNull {
            val o = it.jsonObject
            val st = stations[o["stationId"]!!.jsonPrimitive.content] ?: return@mapNotNull null
            val v = o["value"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            st to Reading(kind, v * scale, unit, st.name, SOURCE, at, cadence, distanceKm = dist(p.lat, p.lon, st.lat, st.lon))
        }.sortedBy { dist(p.lat, p.lon, it.first.lat, it.first.lon) }
            .map { it.second }.filterIndexed { index, r -> index < 3 || r.station == p.pinned[kind] }
    }

    internal data class AreaForecast(val text: String, val end: Long, val updated: Long)

    internal suspend fun areaForecast(p: Place): AreaForecast? {
        return runCatching {
            val root = json.parseToJsonElement(getShared("two-hr-forecast")).jsonObject["data"]!!.jsonObject
            val near = forecastAreas(root).nearest(p.lat, p.lon) ?: return null
            val item = root["items"]!!.jsonArray.last().jsonObject
            val stamp = item["update_timestamp"] ?: item["updateTimestamp"] ?: item["timestamp"]!!
            val updatedMs = OffsetDateTime.parse(stamp.jsonPrimitive.content).toInstant().toEpochMilli()
            val text = item["forecasts"]!!.jsonArray
                .map { it.jsonObject }
                .firstOrNull { it["area"]!!.jsonPrimitive.content == near.name }
                ?.get("forecast")?.jsonPrimitive?.contentOrNull
            val end = (item["valid_period"] ?: item["validPeriod"])?.jsonObject?.get("end")?.jsonPrimitive?.content
            val validUntil = if (end != null) OffsetDateTime.parse(end).toInstant().toEpochMilli()
                else OffsetDateTime.parse(item["timestamp"]!!.jsonPrimitive.content).plusHours(2).toInstant().toEpochMilli()
            val now = System.currentTimeMillis()
            if (!text.isNullOrBlank() && validUntil > now && now - updatedMs in 0..30 * 60_000L)
                AreaForecast(text, validUntil, updatedMs) else null
        }.getOrNull()
    }

    internal suspend fun alertGauge(p: Place): Reading? {
        val gauges = station(p, "rainfall", "rain", "mm/h", 5, scale = 12.0)
        return gauges.firstOrNull { it.station == p.pinned["rain"] } ?: gauges.firstOrNull()
    }

    suspend fun fetch(p: Place): Result {
        val readings = ArrayList<Reading>()
        var temp: Reading? = null
        var rain: Reading? = null
        var humidity: Reading? = null
        var wind: Reading? = null

        // Fetch independent feeds concurrently, with spaced starts and one download per path.
        coroutineScope {
            listOf("air-temperature", "rainfall", "two-hr-forecast", "psi", "twenty-four-hr-forecast",
                "four-day-outlook", "relative-humidity", "wind-speed", "pm25").map { path ->
                async { runCatching { getShared(path) } }
            }.awaitAll()
        }
        station(p, "air-temperature", "temp", "°C", 5).also { temp = it.firstOrNull(); readings += it }
        // The feed is "5 Minute Total Rainfall" in mm. x12 turns it into the hourly rate every other source uses (mm/h).
        station(p, "rainfall", "rain", "mm/h", 5, scale = 12.0).also { rain = it.firstOrNull(); readings += it }
        station(p, "relative-humidity", "humidity", "%", 5).also { humidity = it.firstOrNull(); readings += it }
        station(p, "wind-speed", "wind", "km/h", 5, scale = 1.852).also { wind = it.firstOrNull(); readings += it }

        var air: AirQuality? = null
        runCatching { getShared("pm25") }
            .onFailure { pm25Log { "feed unavailable cause=${it.pm25Failure()}" } }
            .getOrNull()?.let { body ->
                runCatching { parseHourlyPm25(p, body) }
                    .onSuccess { reading ->
                        if (reading == null) pm25Log { "parse missing or invalid regional sample" }
                        else readings += reading
                    }
                    .onFailure { pm25Log { "parse failure cause=${it.pm25Failure()}" } }
            }
        runCatching { parsePsi(p, getShared("psi")) }.getOrNull()?.let { (aq, reading) ->
            air = aq
            readings += reading
        }

        val area = areaForecast(p)
        val outlook = area?.text
        val sky = outlook?.let(::skyFromForecast)
        val validUntil = area?.end ?: 0L
        val updatedMs = area?.updated ?: 0L

        // NEA's 24-hour forecast: a period each for morning, afternoon and night, per part of the island.
        var periods: List<OutlookPeriod> = emptyList()
        runCatching {
            val region = REGIONS.minByOrNull { dist(p.lat, p.lon, it.second, it.third) }!!.first
            val now = System.currentTimeMillis()
            val records = json.parseToJsonElement(getShared("twenty-four-hr-forecast")).jsonObject["data"]!!.jsonObject["records"]!!.jsonArray
            periods = records.flatMap { rec ->
                rec.jsonObject["periods"]!!.jsonArray.mapNotNull { per ->
                    val o = per.jsonObject
                    val tp = o["timePeriod"]!!.jsonObject
                    val start = OffsetDateTime.parse(tp["start"]!!.jsonPrimitive.content).toInstant().toEpochMilli()
                    val end = OffsetDateTime.parse(tp["end"]!!.jsonPrimitive.content).toInstant().toEpochMilli()
                    val text = o["regions"]!!.jsonObject[region]!!.jsonObject["text"]!!.jsonPrimitive.content
                    if (end <= now) null else OutlookPeriod(start, end, text, isWet(text))
                }
            }.distinctBy { it.startMs }.sortedBy { it.startMs }.take(4)
        }

        // NEA's 4-day outlook: the next few days, each with NEA's own summary line.
        var days: List<DayPoint> = emptyList()
        runCatching {
            val records = json.parseToJsonElement(getShared("four-day-outlook")).jsonObject["data"]!!.jsonObject["records"]!!.jsonArray
            days = records.first().jsonObject["forecasts"]!!.jsonArray.map { f ->
                val o = f.jsonObject
                val ts = OffsetDateTime.parse(o["timestamp"]!!.jsonPrimitive.content)
                val fc = o["forecast"]!!.jsonObject
                val t = o["temperature"]!!.jsonObject
                DayPoint(
                    dayStartMs = ts.toInstant().toEpochMilli(), offsetS = ts.offset.totalSeconds,
                    highC = t["high"]!!.jsonPrimitive.content.toDouble(), lowC = t["low"]!!.jsonPrimitive.content.toDouble(),
                    sky = skyFromForecast(fc["text"]!!.jsonPrimitive.content) ?: Sky.Overcast,
                    summary = fc["summary"]?.jsonPrimitive?.content,
                )
            }
        }

        return Result(readings, temp, rain, humidity, wind, air, sky, outlook, validUntil, periods, days, updatedMs)
    }

    private data class RegionSample(val near: Station, val at: Long, val readings: JsonObject)

    private fun regionSample(p: Place, body: String): RegionSample? {
        val root = json.parseToJsonElement(body).jsonObject["data"]?.jsonObject ?: return null
        val regions = root["regionMetadata"]?.jsonArray?.mapNotNull {
            val o = it.jsonObject
            val name = o["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val l = o["labelLocation"]?.jsonObject ?: return@mapNotNull null
            val lat = l["latitude"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            val lon = l["longitude"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            Station(name, name, lat, lon)
        }.orEmpty()
        val near = regions.minByOrNull { dist(p.lat, p.lon, it.lat, it.lon) } ?: return null
        val item = root["items"]?.jsonArray?.lastOrNull()?.jsonObject ?: return null
        val stamp = item["timestamp"]?.jsonPrimitive?.contentOrNull ?: return null
        val at = OffsetDateTime.parse(stamp).toInstant().toEpochMilli()
        val all = item["readings"]?.jsonObject ?: return null
        return RegionSample(near, at, all)
    }

    internal fun parseHourlyPm25(p: Place, body: String): Reading? {
        val (near, at, all) = regionSample(p, body) ?: return null
        val value = all["pm25_one_hourly"]?.jsonObject?.get(near.id)?.jsonPrimitive?.doubleOrNull
            ?.takeIf { it.isFinite() && it >= 0 } ?: return null
        return Reading("pm25", value, "µg/m³", "${near.name.replaceFirstChar { it.uppercase() }} region",
            SOURCE, at, 60, distanceKm = dist(p.lat, p.lon, near.lat, near.lon))
    }

    internal fun parsePsi(p: Place, body: String): Pair<AirQuality, Reading>? {
        val (near, at, all) = regionSample(p, body) ?: return null
        val psi = all["psi_twenty_four_hourly"]?.jsonObject?.get(near.id)?.jsonPrimitive?.doubleOrNull?.toInt() ?: return null

        fun regionalValue(key: String): Double? {
            val regions = all[key] as? JsonObject ?: return null
            return (regions[near.id] as? JsonPrimitive)?.doubleOrNull
                ?.takeIf { it.isFinite() && it >= 0.0 }
        }

        fun readingOf(
            pollutant: Pollutant,
            valueKey: String,
            unit: String,
            window: PollutantWindow,
            subIndexKey: String? = null,
        ): PollutantReading? {
            val value = regionalValue(valueKey) ?: return null
            val sub = subIndexKey?.let(::regionalValue)?.toInt()
            return PollutantReading(pollutant, value, unit, window, sub)
        }

        val pollutants = listOfNotNull(
            readingOf(Pollutant.PM25, "pm25_twenty_four_hourly", "µg/m³", PollutantWindow.Hour24, "pm25_sub_index"),
            readingOf(Pollutant.PM10, "pm10_twenty_four_hourly", "µg/m³", PollutantWindow.Hour24, "pm10_sub_index"),
            readingOf(Pollutant.NO2, "no2_one_hour_max", "µg/m³", PollutantWindow.Hour1Max, "no2_sub_index"),
            readingOf(Pollutant.O3, "o3_eight_hour_max", "µg/m³", PollutantWindow.Hour8Max, "o3_sub_index"),
            readingOf(Pollutant.SO2, "so2_twenty_four_hourly", "µg/m³", PollutantWindow.Hour24, "so2_sub_index"),
            readingOf(Pollutant.CO, "co_eight_hour_max", "mg/m³", PollutantWindow.Hour8Max, "co_sub_index"),
        )
        val aq = AirQuality(psi, "PSI", SOURCE, at, pollutants)
        val reading = Reading(
            "air", psi.toDouble(), "PSI",
            "${near.name.replaceFirstChar { it.uppercase() }} region",
            SOURCE, at, 60, distanceKm = dist(p.lat, p.lon, near.lat, near.lon),
        )
        return aq to reading
    }

    // Rough centres of NEA's five forecast regions.
    private val REGIONS = listOf(
        Triple("central", 1.350, 103.820), Triple("east", 1.350, 103.940), Triple("north", 1.430, 103.820),
        Triple("south", 1.280, 103.830), Triple("west", 1.350, 103.700),
    )

    fun isWet(text: String): Boolean = text.lowercase().let { "shower" in it || "rain" in it || "thunder" in it }

    internal fun skyFromForecast(text: String): Sky? {
        val t = text.lowercase()
        return when {
            "thunder" in t -> Sky.Thunder
            "heavy" in t && ("rain" in t || "shower" in t) -> Sky.Rain
            "shower" in t || "rain" in t -> Sky.Rain
            "haz" in t -> Sky.Haze
            "cloudy" in t && "partly" in t -> Sky.PartlyCloudy
            "cloudy" in t || "overcast" in t -> Sky.Overcast
            "fair" in t || "sunny" in t -> Sky.Clear
            else -> null
        }
    }

    private fun dist(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dx = (lon2 - lon1) * cos(Math.toRadians((lat1 + lat2) / 2))
        val dy = lat2 - lat1
        return sqrt(dx * dx + dy * dy) * 111.0
    }
}
