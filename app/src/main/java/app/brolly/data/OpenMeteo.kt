package app.brolly.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Global baseline: modelled weather, UV, hourly outlook, geocoding and US AQI. Free for non-commercial use. */
object OpenMeteo {
    private val json = Json { ignoreUnknownKeys = true }

    data class Forecast(
        val tempC: Double,
        val humidity: Int?,
        val rainMmH: Double,
        val windKmh: Double?,
        val windFromDeg: Int?,
        val uv: Double?,
        val sky: Sky,
        val isDay: Boolean,
        val observedAtMs: Long,
        val hours: List<HourPoint>,
        val minutesToRain: Int?,
        /** Next rain that has not started yet; unlike minutesToRain it never reports 0 for rain the model says is falling now. */
        val minutesToUpcomingRain: Int? = null,
        val days: List<DayPoint> = emptyList(),
    )

    suspend fun forecast(p: Place, nowMs: Long): Forecast {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=${p.lat}&longitude=${p.lon}" +
            "&current=temperature_2m,relative_humidity_2m,precipitation,weather_code,wind_speed_10m,wind_direction_10m,is_day,uv_index" +
            "&hourly=temperature_2m,precipitation,weather_code,is_day" +
            "&minutely_15=precipitation&forecast_minutely_15=8" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
            "&forecast_days=7&timezone=auto&timeformat=unixtime"
        val root = json.parseToJsonElement(Http.get(url)).jsonObject
        val cur = root["current"]!!.jsonObject
        val code = cur["weather_code"]?.jsonPrimitive?.intOrNull ?: 0
        val isDay = (cur["is_day"]?.jsonPrimitive?.intOrNull ?: 1) == 1
        val observed = (cur["time"]?.jsonPrimitive?.longOrNull ?: (nowMs / 1000)) * 1000

        val h = root["hourly"]!!.jsonObject
        val times = h.longs("time")
        val temps = h.doubles("temperature_2m")
        val rain = h.doubles("precipitation")
        val codes = h.doubles("weather_code")
        val days = h.doubles("is_day")
        val hours = ArrayList<HourPoint>()
        for (i in times.indices) {
            val ms = times[i] * 1000
            if (ms < nowMs - 30 * 60_000L) continue
            if (hours.size >= 24) break
            // Open-Meteo's hourly precipitation is the sum of the PRECEDING hour, so the rain that falls
            // during the hour starting at this time is the next entry.
            val ahead = rain.getOrElse(i + 1) { rain.getOrElse(i) { 0.0 } }
            hours += HourPoint(ms, temps.getOrElse(i) { 0.0 }, ahead, skyFromWmo(codes.getOrElse(i) { 0.0 }.toInt()), days.getOrElse(i) { 1.0 } > 0.5)
        }

        val rainNow = cur["precipitation"]?.jsonPrimitive?.doubleOrNull ?: 0.0
        val m = root["minutely_15"]?.jsonObject
        var minutes: Int? = null
        if (rainNow >= 0.1) minutes = 0
        if (minutes == null && m != null) {
            val mt = m.longs("time")
            val mp = m.doubles("precipitation")
            for (i in mt.indices) {
                if (mp.getOrElse(i) { 0.0 } >= 0.1) {
                    minutes = (((mt[i] * 1000 - nowMs) / 60_000L).toInt()).coerceAtLeast(1); break
                }
            }
        }
        if (minutes == null) {
            val first = hours.firstOrNull { it.rainMm >= 0.2 }
            if (first != null) minutes = (((first.timeMs - nowMs) / 60_000L).toInt()).coerceAtLeast(1)
        }

        // The next rain that has NOT started yet, ignoring what the model says is falling right now. When a
        // gauge says it is dry, this is the honest "rain in N min".
        var upcoming: Int? = null
        if (m != null) {
            val mt = m.longs("time")
            val mp = m.doubles("precipitation")
            for (i in mt.indices) {
                if (mt[i] * 1000 > nowMs && mp.getOrElse(i) { 0.0 } >= 0.1) {
                    upcoming = ((mt[i] * 1000 - nowMs) / 60_000L).toInt().coerceAtLeast(1); break
                }
            }
        }
        if (upcoming == null) {
            val first = hours.firstOrNull { it.timeMs > nowMs && it.rainMm >= 0.2 }
            if (first != null) upcoming = ((first.timeMs - nowMs) / 60_000L).toInt().coerceAtLeast(1)
        }

        val offset = root["utc_offset_seconds"]?.jsonPrimitive?.intOrNull ?: 0
        val daily = runCatching {
            val d = root["daily"]!!.jsonObject
            val dt = d.longs("time")
            val hi = d.doubles("temperature_2m_max")
            val lo = d.doubles("temperature_2m_min")
            val dc = d.doubles("weather_code")
            val pp = d["precipitation_probability_max"] as? JsonArray
            dt.indices.map { i ->
                DayPoint(
                    dayStartMs = dt[i] * 1000, offsetS = offset, highC = hi.getOrElse(i) { 0.0 }, lowC = lo.getOrElse(i) { 0.0 },
                    sky = skyFromWmo(dc.getOrElse(i) { 0.0 }.toInt()),
                    rainChance = pp?.getOrNull(i)?.jsonPrimitive?.intOrNull,
                )
            }
        }.getOrDefault(emptyList())

        return Forecast(
            days = daily,
            tempC = cur["temperature_2m"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
            humidity = cur["relative_humidity_2m"]?.jsonPrimitive?.intOrNull,
            rainMmH = rainNow,
            windKmh = cur["wind_speed_10m"]?.jsonPrimitive?.doubleOrNull,
            windFromDeg = cur["wind_direction_10m"]?.jsonPrimitive?.intOrNull,
            uv = cur["uv_index"]?.jsonPrimitive?.doubleOrNull,
            sky = skyFromWmo(code),
            isDay = isDay,
            observedAtMs = observed,
            hours = hours,
            minutesToRain = minutes,
            minutesToUpcomingRain = upcoming,
        )
    }

    suspend fun usAqi(p: Place): AirQuality? = runCatching {
        val url = "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${p.lat}&longitude=${p.lon}&current=us_aqi&timeformat=unixtime"
        val cur = json.parseToJsonElement(Http.get(url)).jsonObject["current"]!!.jsonObject
        val v = cur["us_aqi"]?.jsonPrimitive?.intOrNull ?: return null
        val t = (cur["time"]?.jsonPrimitive?.longOrNull ?: 0L) * 1000
        AirQuality(v, "AQI", "Open-Meteo", t)
    }.getOrNull()

    suspend fun search(query: String): List<Place> {
        if (query.isBlank()) return emptyList()
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=${Http.enc(query.trim())}&count=8&language=en"
        val results = json.parseToJsonElement(Http.get(url)).jsonObject["results"] as? JsonArray ?: return emptyList()
        return results.mapNotNull {
            val o = it.jsonObject
            val id = o["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            Place(
                id = "om-$id",
                name = o["name"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                region = o["admin1"]?.jsonPrimitive?.content.orEmpty(),
                country = o["country"]?.jsonPrimitive?.content.orEmpty(),
                countryCode = o["country_code"]?.jsonPrimitive?.content.orEmpty(),
                lat = o["latitude"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null,
                lon = o["longitude"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null,
            )
        }
    }

    fun skyFromWmo(code: Int): Sky = when (code) {
        0, 1 -> Sky.Clear
        2 -> Sky.PartlyCloudy
        3 -> Sky.Overcast
        45, 48 -> Sky.Haze
        51, 53, 55, 56, 57 -> Sky.Drizzle
        61, 63, 65, 66, 67, 80, 81, 82 -> Sky.Rain
        71, 73, 75, 77, 85, 86 -> Sky.Snow
        95, 96, 99 -> Sky.Thunder
        else -> Sky.Overcast
    }

    private fun JsonObject.longs(key: String): List<Long> =
        this[key]?.jsonArray?.map { it.jsonPrimitive.longOrNull ?: 0L }.orEmpty()

    private fun JsonObject.doubles(key: String): List<Double> =
        this[key]?.jsonArray?.map { it.jsonPrimitive.doubleOrNull ?: 0.0 }.orEmpty()
}
