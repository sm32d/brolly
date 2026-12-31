package uk.sume.brolly.data

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Merges the global baseline with a country adapter and keeps everything on device.
 * Cached weather is always readable, so the app opens even with no network.
 */
class Repository(
    context: Context,
    private val dir: File = File(context.filesDir, "brolly"),
    private val forecast: suspend (Place, Long) -> OpenMeteo.Forecast = OpenMeteo::forecast,
    private val singapore: suspend (Place) -> Singapore.Result = Singapore::fetch,
    private val airQuality: suspend (Place) -> AirQuality? = OpenMeteo::usAqi,
) {
    private val writes = Mutex()

    private fun atomicWrite(file: File, body: String) {
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try {
            stream.write(body.toByteArray())
            atomic.finishWrite(stream)
        } catch (ex: Exception) {
            atomic.failWrite(stream)
            throw ex
        }
    }

    init { dir.mkdirs() }
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // ---- places -----------------------------------------------------------

    /** Empty on a first launch: the app never picks a place for anyone. The welcome screen asks. */
    suspend fun loadPlaces(): List<Place> = withContext(Dispatchers.IO) {
        readPlaces("places.json") ?: readPlaces("places.backup") ?: emptyList()
    }

    private fun readPlaces(name: String): List<Place>? = runCatching {
        val bytes = AtomicFile(File(dir, name)).readFully()
        json.decodeFromString(ListSerializer(Place.serializer()), bytes.decodeToString())
    }.getOrNull()

    suspend fun savePlaces(places: List<Place>) = writes.withLock {
        withContext(Dispatchers.IO) {
            val saved = places.filter { it.id != Locator.HERE_ID }
            val body = json.encodeToString(ListSerializer(Place.serializer()), saved)
            atomicWrite(File(dir, "places.json"), body)
            atomicWrite(File(dir, "places.backup"), body)
        }
    }

    // ---- current location -------------------------------------------------
    // "Here" is not a saved place: it is never written to places.json, and it follows the phone.
    // Only the on/off choice and the last fix are kept, so the page can show at once on the next launch.

    private val herePrefs = context.applicationContext.getSharedPreferences("here", Context.MODE_PRIVATE)

    var hereEnabled: Boolean
        get() = herePrefs.getBoolean("on", false)
        set(v) { herePrefs.edit().putBoolean("on", v).apply() }

    suspend fun loadHere(): Place? = withContext(Dispatchers.IO) {
        runCatching { json.decodeFromString(Place.serializer(), AtomicFile(File(dir, "here.json")).readFully().decodeToString()) }.getOrNull()
    }

    suspend fun saveHere(p: Place?) = writes.withLock {
        withContext(Dispatchers.IO) {
            val file = File(dir, "here.json")
            if (p == null) {
                AtomicFile(file).delete()
                AtomicFile(cacheFile(Locator.HERE_ID)).delete()
            } else atomicWrite(file, json.encodeToString(Place.serializer(), p))
        }
    }

    // ---- weather cache ----------------------------------------------------

    suspend fun cached(p: Place): PlaceWeather? = withContext(Dispatchers.IO) {
        runCatching { json.decodeFromString(PlaceWeather.serializer(), AtomicFile(cacheFile(p.id)).readFully().decodeToString()) }.getOrNull()
            ?.takeIf { p.id != Locator.HERE_ID || (it.latitude == p.lat && it.longitude == p.lon) }
            ?.restoreHourlyPm25()
    }

    private fun cacheFile(id: String) = File(dir, "w-${id.filter { it.isLetterOrDigit() || it == '-' }}.json")

    suspend fun refresh(p: Place): PlaceWeather {
        val now = System.currentTimeMillis()
        val (model, sg) = coroutineScope {
            val global = async { runCatching { forecast(p, now) }.getOrNull() }
            val local = if (Singapore.covers(p)) runCatching { singapore(p) }
                .onFailure { pm25Log { "adapter failure cause=${it.pm25Failure()}" } }
                .getOrNull() else null
            global.await() to local
        }
        val om = model ?: run {
            val t = sg?.temp?.takeUnless { it.freshness(now) == Freshness.Stale } ?: error("No current temperature")
            val hour = java.time.ZonedDateTime.now(java.time.ZoneId.of("Asia/Singapore")).hour
            OpenMeteo.Forecast(t.value, null, 0.0, null, null, null, Sky.Overcast,
                hour in 7..18, t.observedAtMs, emptyList(), "Asia/Singapore")
        }
        val air = sg?.air ?: runCatching { airQuality(p) }.getOrNull()

        // A station the user pinned for a kind moves to the front of that kind; the front reading drives the hero.
        val readings = sg?.readings.orEmpty()
            .filter { it.freshness(now) != Freshness.Stale || it.kind == "air" }
            .sortedBy { if (it.station == p.pinned[it.kind]) 0 else 1 }
            .toMutableList()
        val previous = cached(p)
        // A partial refresh must not roll a gauge back or replace usable observations with estimates.
        if (Singapore.covers(p) && previous?.latitude == p.lat && previous.longitude == p.lon) {
            val priorPm25 = previous.readings.hourlyPm25(now)
            if (priorPm25 != null && priorPm25.observedAtMs > (readings.hourlyPm25(now)?.observedAtMs ?: 0L)) {
                readings.removeAll { it.kind == "pm25" }
                readings += priorPm25
            }
            val gauges = previous.readings.filter {
                it.kind == "rain" && !it.modelled && it.freshness(now) != Freshness.Stale
            }
            val incoming = readings.firstOrNull { it.kind == "rain" }
            if (gauges.isNotEmpty() && (incoming == null || gauges.first().observedAtMs > incoming.observedAtMs)) {
                readings.removeAll { it.kind == "rain" }
                readings += gauges.sortedBy { if (it.station == p.pinned["rain"]) 0 else 1 }
            }
        }
        if (Singapore.covers(p)) pm25Log {
            val cached = when {
                previous == null -> "none"
                previous.latitude != p.lat || previous.longitude != p.lon -> "location_changed"
                else -> previous.readings.pm25Status(now)
            }
            "merge incoming=${sg?.readings.orEmpty().pm25Status(now)} cached=$cached result=${readings.pm25Status(now)}"
        }
        fun chosen(kind: String) = readings.firstOrNull { it.kind == kind }

        val temp = chosen("temp")
        val tempC = temp?.value ?: om.tempC
        if (temp == null) readings += Reading("temp", om.tempC, "°C", "Forecast model", "Open-Meteo", om.observedAtMs, 60, modelled = true)

        val rainRead = chosen("rain")
        val rainMmH = rainRead?.value ?: om.rainMmH
        if (rainRead == null && model?.precipitationKnown == true) readings += Reading("rain", om.rainMmH, "mm/h", "Forecast model", "Open-Meteo", om.observedAtMs, 60, modelled = true)

        val humRead = chosen("humidity")
        val hum = humRead?.value?.toInt() ?: om.humidity
        if (humRead == null && om.humidity != null) readings += Reading("humidity", om.humidity.toDouble(), "%", "Forecast model", "Open-Meteo", om.observedAtMs, 60, modelled = true)

        val windRead = chosen("wind")
        val wind = windRead?.value ?: om.windKmh
        if (windRead == null && om.windKmh != null) readings += Reading("wind", om.windKmh, "km/h", "Forecast model", "Open-Meteo", om.observedAtMs, 60, modelled = true)

        om.uv?.let { readings += Reading("uv", it, "", "Forecast model", "Open-Meteo", om.observedAtMs, 60, modelled = true) }
        if (sg?.air == null && air != null) readings += Reading("air", air.value.toDouble(), air.scale, "Air quality model", air.source, air.observedAtMs, 60, modelled = true)

        // A nearby gauge beats any forecast, in both directions: wet gauge = wet sky, dry gauge = no "raining now"
        // even if the 2-hour forecast says showers. Without a gauge the model decides.
        val wetFamily = listOf(Sky.Rain, Sky.Thunder, Sky.Drizzle)
        val forecastSky = sg?.sky ?: om.sky
        val sky = when {
            rainRead != null && rainMmH >= 0.3 ->
                if (om.sky == Sky.Thunder || sg?.sky == Sky.Thunder) Sky.Thunder else if (rainMmH >= 2.5) Sky.Rain else Sky.Drizzle
            rainRead != null && forecastSky in wetFamily -> Sky.Overcast
            else -> forecastSky
        }

        val nea = sg?.sky != null

        val w = PlaceWeather(
            placeId = p.id,
            latitude = p.lat, longitude = p.lon, zone = om.zone,
            nowcastEnd = sg?.validUntil ?: 0L, nowcastText = sg?.outlook,
            snowNext = om.snowNext,
            fetchedAtMs = now,
            tempC = tempC,
            tempSource = temp?.station ?: "Forecast model",
            tempObservedAtMs = temp?.observedAtMs ?: om.observedAtMs,
            tempModelled = temp == null,
            sky = sky,
            isDay = om.isDay,
            rainMmH = rainMmH,
            humidity = hum,
            windKmh = wind,
            windFromDeg = om.windFromDeg,
            windDirectionTimeMs = om.windFromDeg?.let { om.observedAtMs },
            sunTimes = om.sunTimes.ifEmpty { previous?.takeIf {
                it.latitude == p.lat && it.longitude == p.lon
            }?.sunTimes.orEmpty() },
            uv = om.uv,
            air = air,
            // a dry gauge outranks the model's "raining now": only a later forecast can still promise rain
            minutesToRain = if (rainMmH >= 0.1) 0 else om.minutesToUpcomingRain,
            hours = om.hours,
            readings = readings,
            rainSource = rainRead?.station,
            outlook = sg?.periods.orEmpty(),
            neaUpdatedMs = sg?.updatedMs ?: 0,
            feelsLikeC = om.feelsLikeC,
            currentChance = om.currentChance,
            neaTiming = nea,
            todayRange = om.days.firstOrNull { it.isToday(now, om.zone) }
                ?: cached(p)?.todayRange?.takeIf { it.isToday(now, om.zone) },
            neaDays = !sg?.days.isNullOrEmpty(),
            days = (sg?.days?.takeIf { it.isNotEmpty() } ?: om.days.takeIf { it.isNotEmpty() }
                ?: previous?.days?.filter { it.dayStartMs + 86_400_000L > now }.orEmpty()),
        )
        return w
    }

    suspend fun store(w: PlaceWeather) = writes.withLock {
        withContext(Dispatchers.IO) {
            atomicWrite(cacheFile(w.placeId), json.encodeToString(PlaceWeather.serializer(), w))
        }
    }
}

