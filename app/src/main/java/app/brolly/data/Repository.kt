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

    suspend fun loadPlaces(): List<Place> = withContext(Dispatchers.IO) {
        val f = File(dir, "places.json")
        runCatching { json.decodeFromString(ListSerializer(Place.serializer()), f.readText()) }
            .getOrNull()?.takeIf { it.isNotEmpty() } ?: SEED.also { savePlacesBlocking(it) }
    }

    suspend fun savePlaces(places: List<Place>) = withContext(Dispatchers.IO) { savePlacesBlocking(places) }

    private fun savePlacesBlocking(places: List<Place>) {
        File(dir, "places.json").writeText(json.encodeToString(ListSerializer(Place.serializer()), places))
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

        val readings = ArrayList<Reading>()
        sg?.readings?.let { readings += it }

        val temp = sg?.temp
        val tempC = temp?.value ?: om.tempC
        if (temp == null) readings += Reading("temp", om.tempC, "°C", "Weather model", "Open-Meteo", om.observedAtMs, 60, modelled = true)

        val rainRead = sg?.rain
        val rainMmH = rainRead?.value ?: om.rainMmH
        if (rainRead == null) readings += Reading("rain", om.rainMmH, "mm", "Weather model", "Open-Meteo", om.observedAtMs, 60, modelled = true)

        val hum = sg?.humidity?.value?.toInt() ?: om.humidity
        if (sg?.humidity == null && om.humidity != null) readings += Reading("humidity", om.humidity.toDouble(), "%", "Weather model", "Open-Meteo", om.observedAtMs, 60, modelled = true)

        val wind = sg?.wind?.value ?: om.windKmh
        if (sg?.wind == null && om.windKmh != null) readings += Reading("wind", om.windKmh, "km/h", "Weather model", "Open-Meteo", om.observedAtMs, 60, modelled = true)

        om.uv?.let { readings += Reading("uv", it, "", "Weather model", "Open-Meteo", om.observedAtMs, 60, modelled = true) }
        if (sg?.air == null && air != null) readings += Reading("air", air.value.toDouble(), air.scale, "Air quality model", air.source, air.observedAtMs, 60, modelled = true)

        // Measured rain beats the model: if a nearby gauge is wet, the sky is wet.
        val sky = when {
            rainRead != null && rainRead.value >= 0.5 && om.sky !in listOf(Sky.Rain, Sky.Thunder, Sky.Drizzle) -> sg?.sky?.takeIf { it == Sky.Rain || it == Sky.Thunder } ?: Sky.Rain
            else -> sg?.sky ?: om.sky
        }

        val w = PlaceWeather(
            placeId = p.id,
            fetchedAtMs = now,
            tempC = tempC,
            tempSource = temp?.station ?: "Weather model",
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
            minutesToRain = if (rainMmH >= 0.1) 0 else om.minutesToRain,
            hours = om.hours,
            readings = readings,
        )
        withContext(Dispatchers.IO) { cacheFile(p.id).writeText(json.encodeToString(PlaceWeather.serializer(), w)) }
        return w
    }

    companion object {
        /** Starter places so the first launch shows something real. Users replace them. */
        val SEED = listOf(
            Place("seed-bishan", "Bishan", "Central Region", "Singapore", "SG", 1.3508, 103.8485),
            Place("seed-orchard", "Orchard", "Central Region", "Singapore", "SG", 1.3048, 103.8318),
            Place("seed-jurong", "Jurong East", "West Region", "Singapore", "SG", 1.3329, 103.7436),
        )
    }
}

