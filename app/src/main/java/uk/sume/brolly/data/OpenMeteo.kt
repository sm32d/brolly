package uk.sume.brolly.data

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
        val zone: String,
        val snowNext: Boolean = false,
        val precipitationKnown: Boolean = true,
        /** Next rain that has not started yet; unlike minutesToRain it never reports 0 for rain the model says is falling now. */
        val minutesToUpcomingRain: Int? = null,
        val days: List<DayPoint> = emptyList(),
        val feelsLikeC: Double? = null,
        val currentChance: Int? = null,
        val sunTimes: List<SunTimes> = emptyList(),
    )

    suspend fun forecast(p: Place, nowMs: Long): Forecast {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=${p.lat}&longitude=${p.lon}" +
            "&current=temperature_2m,apparent_temperature,relative_humidity_2m,precipitation,weather_code,wind_speed_10m,wind_direction_10m,is_day,uv_index" +
            "&hourly=temperature_2m,precipitation_probability,precipitation,weather_code,is_day" +
            "&minutely_15=precipitation,weather_code&forecast_minutely_15=8" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset" +
            "&forecast_days=7&timezone=auto&timeformat=unixtime"
        return parse(Http.get(url), nowMs)
    }

    // Keep the model's solar events independent of NEA's shorter daily outlook.
    private fun parseSunTimes(daily: JsonObject?, zone: String?): List<SunTimes> {
        val times = daily?.get("time") as? JsonArray ?: return emptyList()
        val local = runCatching { java.time.ZoneId.of(zone) }.getOrNull() ?: return emptyList()
        fun date(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(local).toLocalDate().toString()
        return times.mapIndexedNotNull { i, time ->
            val day = date((time.jsonPrimitive.longOrNull ?: return@mapIndexedNotNull null) * 1000)
            fun event(key: String) = (daily[key] as? JsonArray)?.getOrNull(i)
                ?.jsonPrimitive?.longOrNull?.times(1000)?.takeIf { date(it) == day }
            SunTimes(day, event("sunrise"), event("sunset"))
        }
    }

    internal fun parse(body: String, nowMs: Long): Forecast {
        val root = json.parseToJsonElement(body).jsonObject
        val cur = root["current"]!!.jsonObject
        val code = cur["weather_code"]?.jsonPrimitive?.intOrNull ?: 0
        val isDay = (cur["is_day"]?.jsonPrimitive?.intOrNull ?: 1) == 1
        val observed = (cur["time"]?.jsonPrimitive?.longOrNull ?: (nowMs / 1000)) * 1000

        val h = root["hourly"]!!.jsonObject
        val times = h.longs("time")
        val temps = h.doubles("temperature_2m")
        val chances = h["precipitation_probability"] as? JsonArray
        fun chance(i: Int) = chances?.getOrNull(i)?.jsonPrimitive?.intOrNull?.takeIf { it in 0..100 }
        val rain = h["precipitation"] as? JsonArray
        val codes = h.doubles("weather_code")
        val days = h.doubles("is_day")
        val hours = ArrayList<HourPoint>()
        for (i in times.indices) {
            val ms = times[i] * 1000
            if (ms <= nowMs) continue
            if (hours.size >= 48) break
            // Open-Meteo's hourly precipitation is the sum of the PRECEDING hour, so the rain that falls
            // during the hour starting at this time is the next entry.
            val ahead = rain?.getOrNull(i + 1)?.jsonPrimitive?.doubleOrNull
            hours += HourPoint(ms, temps.getOrElse(i) { 0.0 }, ahead ?: 0.0, skyFromWmo(codes.getOrElse(i) { 0.0 }.toInt()), days.getOrElse(i) { 1.0 } > 0.5,
                rainKnown = ahead != null, rainChance = chance(i + 1))
        }

        val interval = cur["interval"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 } ?: 900
        val rainNow = (cur["precipitation"]?.jsonPrimitive?.doubleOrNull ?: 0.0) * 3600 / interval
        val m = root["minutely_15"]?.jsonObject
        val event = m?.let {
            val amounts = it.doubles("precipitation")
            val weather = it.doubles("weather_code")
            it.longs("time").mapIndexedNotNull { i, time ->
                if (time * 1000 <= nowMs || amounts.getOrElse(i) { 0.0 } < 0.1) null
                else time * 1000 to skyFromWmo(weather.getOrNull(i)?.toInt() ?: code)
            }.firstOrNull()
        } ?: hours.take(24).firstOrNull { it.rainMm >= 0.2 }?.let { it.timeMs to it.sky }

        val offset = root["utc_offset_seconds"]?.jsonPrimitive?.intOrNull ?: 0
        val daily = runCatching {
            val d = root["daily"]!!.jsonObject
            val dt = d.longs("time")
            val hi = d["temperature_2m_max"]!!.jsonArray
            val lo = d["temperature_2m_min"]!!.jsonArray
            val dc = d.doubles("weather_code")
            val pp = d["precipitation_probability_max"] as? JsonArray
            dt.indices.mapNotNull { i ->
                DayPoint(
                    dayStartMs = dt[i] * 1000, offsetS = offset,
                    highC = hi.getOrNull(i)?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null,
                    lowC = lo.getOrNull(i)?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null,
                    sky = skyFromWmo(dc.getOrElse(i) { 0.0 }.toInt()),
                    rainChance = pp?.getOrNull(i)?.jsonPrimitive?.intOrNull,
                )
            }
        }.getOrDefault(emptyList())

        return Forecast(
            days = daily,
            sunTimes = parseSunTimes(root["daily"] as? JsonObject, root["timezone"]?.jsonPrimitive?.content),
            feelsLikeC = cur["apparent_temperature"]?.jsonPrimitive?.doubleOrNull,
            currentChance = chance(times.indexOfFirst { it * 1000 > nowMs }),
            tempC = cur["temperature_2m"]?.jsonPrimitive?.doubleOrNull ?: error("Missing temperature"),
            humidity = cur["relative_humidity_2m"]?.jsonPrimitive?.intOrNull,
            rainMmH = rainNow,
            windKmh = cur["wind_speed_10m"]?.jsonPrimitive?.doubleOrNull,
            windFromDeg = cur["wind_direction_10m"]?.jsonPrimitive?.intOrNull,
            uv = cur["uv_index"]?.jsonPrimitive?.doubleOrNull,
            sky = skyFromWmo(code),
            isDay = isDay,
            observedAtMs = observed,
            hours = hours,
            zone = root["timezone"]?.jsonPrimitive?.content ?: java.time.ZoneOffset.ofTotalSeconds(offset).id,
            snowNext = event?.second == Sky.Snow,
            precipitationKnown = cur["precipitation"]?.jsonPrimitive?.doubleOrNull != null,
            minutesToUpcomingRain = event?.let { ((it.first - nowMs + 59999) / 60000).toInt() },
        )
    }

    suspend fun usAqi(p: Place): AirQuality? = runCatching {
        val url = "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${p.lat}&longitude=${p.lon}" +
            "&current=us_aqi,pm2_5,pm10,nitrogen_dioxide,sulphur_dioxide,ozone,carbon_monoxide&timeformat=unixtime"
        parseAirQuality(Http.get(url))
    }.getOrNull()

    internal fun parseAirQuality(body: String): AirQuality? {
        val root = json.parseToJsonElement(body).jsonObject
        val cur = root["current"]?.jsonObject ?: return null
        val units = root["current_units"]?.jsonObject
        val v = cur["us_aqi"]?.jsonPrimitive?.intOrNull ?: return null
        val t = (cur["time"]?.jsonPrimitive?.longOrNull ?: 0L) * 1000

        fun pollutant(pollutant: Pollutant, key: String, toMg: Boolean = false): PollutantReading? {
            val raw = cur[key]?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() && it >= 0.0 } ?: return null
            if (toMg) {
                val u = units?.get(key)?.jsonPrimitive?.content.orEmpty()
                val isMicro = u.isEmpty() || u.startsWith("μ") || u.startsWith("µ") || u.startsWith("ug")
                val mg = if (isMicro) raw / 1000.0 else raw
                return PollutantReading(pollutant, mg, "mg/m³", PollutantWindow.Current)
            }
            return PollutantReading(pollutant, raw, "µg/m³", PollutantWindow.Current)
        }

        val pollutants = listOfNotNull(
            pollutant(Pollutant.PM25, "pm2_5"),
            pollutant(Pollutant.PM10, "pm10"),
            pollutant(Pollutant.NO2, "nitrogen_dioxide"),
            pollutant(Pollutant.O3, "ozone"),
            pollutant(Pollutant.SO2, "sulphur_dioxide"),
            pollutant(Pollutant.CO, "carbon_monoxide", toMg = true),
        )
        return AirQuality(v, "AQI", "Open-Meteo", t, pollutants)
    }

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
