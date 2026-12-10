package app.brolly.data

import android.content.Context
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Merges the global baseline with a country adapter and keeps everything on device.
 * Cached weather is always readable, so the app opens even with no network.
 */
class Repository(context: Context) {
    private val dir = File(context.filesDir, "brolly").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // ---- places -----------------------------------------------------------

    /** Empty on a first launch: the app never picks a place for anyone. The welcome screen asks. */
    suspend fun loadPlaces(): List<Place> = withContext(Dispatchers.IO) {
        val f = File(dir, "places.json")
        runCatching { json.decodeFromString(ListSerializer(Place.serializer()), f.readText()) }.getOrNull().orEmpty()
    }

    suspend fun savePlaces(places: List<Place>) = withContext(Dispatchers.IO) { savePlacesBlocking(places) }

    private fun savePlacesBlocking(places: List<Place>) {
        File(dir, "places.json").writeText(json.encodeToString(ListSerializer(Place.serializer()), places.filter { it.id != Locator.HERE_ID }))
    }

    // ---- current location -------------------------------------------------
    // "Here" is not a saved place: it is never written to places.json, and it follows the phone.
    // Only the on/off choice and the last fix are kept, so the page can show at once on the next launch.

    private val herePrefs = context.applicationContext.getSharedPreferences("here", Context.MODE_PRIVATE)

    var hereEnabled: Boolean
        get() = herePrefs.getBoolean("on", false)
        set(v) { herePrefs.edit().putBoolean("on", v).apply() }

    suspend fun loadHere(): Place? = withContext(Dispatchers.IO) {
        runCatching { json.decodeFromString(Place.serializer(), File(dir, "here.json").readText()) }.getOrNull()
    }

    suspend fun saveHere(p: Place?) = withContext(Dispatchers.IO) {
        val f = File(dir, "here.json")
        if (p == null) { f.delete(); cacheFile(Locator.HERE_ID).delete() } else f.writeText(json.encodeToString(Place.serializer(), p))
    }

    // ---- weather cache ----------------------------------------------------

    suspend fun cached(placeId: String): PlaceWeather? = withContext(Dispatchers.IO) {
        runCatching { json.decodeFromString(PlaceWeather.serializer(), cacheFile(placeId).readText()) }.getOrNull()
    }

    private fun cacheFile(id: String) = File(dir, "w-${id.filter { it.isLetterOrDigit() || it == '-' }}.json")

    suspend fun refresh(p: Place): PlaceWeather {
        val now = System.currentTimeMillis()
        val om = OpenMeteo.forecast(p, now)
        val sg = if (Singapore.covers(p)) runCatching { Singapore.fetch(p) }.getOrNull() else null
        val air = sg?.air ?: OpenMeteo.usAqi(p)

        // A station the user pinned for a kind moves to the front of that kind; the front reading drives the hero.
        // If the pinned station is not among the nearest right now, the nearest one is used.
        fun chosen(kind: String, nearest: Reading?): Reading? =
            sg?.readings?.firstOrNull { it.kind == kind && it.station == p.pinned[kind] } ?: nearest

        val readings = ArrayList<Reading>()
        sg?.readings?.let { all ->
            readings += all.sortedBy { r -> if (r.station == p.pinned[r.kind]) 0 else 1 }
        }

        val temp = chosen("temp", sg?.temp)
        val tempC = temp?.value ?: om.tempC
        if (temp == null) readings += Reading("temp", om.tempC, "°C", "Forecast model", "Open-Meteo", om.observedAtMs, 60, modelled = true)

        val rainRead = chosen("rain", sg?.rain)
        val rainMmH = rainRead?.value ?: om.rainMmH
        if (rainRead == null) readings += Reading("rain", om.rainMmH, "mm/h", "Forecast model", "Open-Meteo", om.observedAtMs, 60, modelled = true)

        val humRead = chosen("humidity", sg?.humidity)
        val hum = humRead?.value?.toInt() ?: om.humidity
        if (sg?.humidity == null && om.humidity != null) readings += Reading("humidity", om.humidity.toDouble(), "%", "Forecast model", "Open-Meteo", om.observedAtMs, 60, modelled = true)

        val wind = chosen("wind", sg?.wind)?.value ?: om.windKmh
        if (sg?.wind == null && om.windKmh != null) readings += Reading("wind", om.windKmh, "km/h", "Forecast model", "Open-Meteo", om.observedAtMs, 60, modelled = true)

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

        // In Singapore, NEA's own forecasts decide "will it rain": the 2-hour forecast for the next hours, the 24-hour
        // forecast for the rest of the day. The global model's rain timing is only used where NEA has nothing.
        // If the 24-hour forecast could not be fetched this time, keep the last one we had that is still current.
        val outlook = sg?.periods?.takeIf { it.isNotEmpty() }
            ?: cached(p.id)?.outlook?.filter { it.endMs > now }.orEmpty()
        val nea = sg != null && (sg.sky != null || outlook.isNotEmpty())
        val nowcastWet = nea && rainMmH < 0.1 && (sg?.sky == Sky.Rain || sg?.sky == Sky.Thunder)

        val w = PlaceWeather(
            placeId = p.id,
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
            uv = om.uv,
            air = air,
            // a dry gauge outranks the model's "raining now": only a later forecast can still promise rain
            minutesToRain = if (rainMmH >= 0.1) 0 else if (nea) null else if (rainRead != null) om.minutesToUpcomingRain else om.minutesToRain,
            hours = om.hours,
            readings = readings,
            rainSource = rainRead?.station,
            nowcastWet = nowcastWet,
            outlook = if (sg != null) outlook else emptyList(),
            neaTiming = nea,
            days = (sg?.days?.takeIf { it.isNotEmpty() } ?: om.days.takeIf { it.isNotEmpty() }
                ?: cached(p.id)?.days?.filter { it.dayStartMs + 86_400_000L > now }.orEmpty()),
        )
        withContext(Dispatchers.IO) { cacheFile(p.id).writeText(json.encodeToString(PlaceWeather.serializer(), w)) }
        return w
    }
}

