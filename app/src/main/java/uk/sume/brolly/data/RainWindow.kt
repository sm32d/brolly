package uk.sume.brolly.data

import kotlinx.serialization.json.*
import java.time.ZoneId

internal const val QUARTER = 15 * 60_000L
internal enum class RainChange { Start, End }
internal data class RainEvent(val change: RainChange, val time: Long)

internal class RainWindow(val zone: String, private val amounts: Map<Long, Double>,
                          private val skies: Map<Long, Sky> = emptyMap()) {
    fun applyTo(report: PlaceWeather, now: Long): PlaceWeather {
        val start = now - now % QUARTER
        val end = start + QUARTER
        val mm = amounts[end] ?: return report
        if (report.readings.any { it.kind == "rain" &&
                (it.observedAtMs > start || (!it.modelled && it.freshness(now) != Freshness.Stale)) }) return report
        val reading = Reading("rain", mm * 4, "mm/h", "Forecast model", "Open-Meteo", start, 15, modelled = true)
        // Only replace a later prediction within the contiguous, known part of this short forecast.
        var cursor = end
        while (amounts[cursor]?.let { it < 0.1 } == true) cursor += QUARTER
        val next = when {
            reading.value >= 0.1 -> 0
            amounts.containsKey(cursor) -> ((cursor - QUARTER - report.fetchedAtMs + 59_999) / 60_000).toInt()
            else -> report.minutesToRain?.takeIf { report.fetchedAtMs + it * 60_000L >= cursor - QUARTER }
        }
        return report.copy(
            rainMmH = reading.value, rainSource = null,
            readings = report.readings.filterNot { it.kind == "rain" } + reading,
            sky = skies[end] ?: report.sky,
            minutesToRain = next,
            snowNext = report.snowNext && next == report.minutesToRain && !amounts.containsKey(cursor),
        )
    }

    // Open-Meteo stamps totals at the END of each 15-minute interval.
    // Require an unbroken series starting with the most recently completed interval.
    fun transition(now: Long): RainEvent? {
        val boundary = now - now % QUARTER
        val previous = amounts[boundary] ?: return null
        val wet = previous >= 0.1
        for (step in 0..2) {
            val start = boundary + step * QUARTER
            val amount = amounts[start + QUARTER] ?: return null
            if (!wet && amount >= 0.1) return RainEvent(RainChange.Start, start)
            if (wet && amount == 0.0 && amounts[start + 2 * QUARTER] == 0.0)
                return RainEvent(RainChange.End, start)
        }
        return null
    }

    companion object {
        suspend fun fetch(p: Place): RainWindow {
            // A background check needs neither the full forecast nor the station and air feeds.
            val url = "https://api.open-meteo.com/v1/forecast?latitude=${p.lat}&longitude=${p.lon}" +
                "&minutely_15=precipitation,weather_code&forecast_minutely_15=6&past_minutely_15=1" +
                "&timezone=auto&timeformat=unixtime"
            return parse(Http.get(url))
        }

        fun parse(body: String): RainWindow {
            val root = Json.parseToJsonElement(body).jsonObject
            val zone = ZoneId.of(root.getValue("timezone").jsonPrimitive.content).id
            val series = root.getValue("minutely_15").jsonObject
            val times = series.getValue("time").jsonArray
            val totals = series.getValue("precipitation").jsonArray
            val codes = series.getValue("weather_code").jsonArray
            val skies = mutableMapOf<Long, Sky>()
            val amounts = buildMap {
                times.forEachIndexed { i, stamp ->
                    val ms = (stamp.jsonPrimitive.longOrNull ?: return@forEachIndexed) * 1000
                    val mm = totals.getOrNull(i)?.jsonPrimitive?.doubleOrNull ?: return@forEachIndexed
                    val code = codes.getOrNull(i)?.jsonPrimitive?.intOrNull ?: return@forEachIndexed
                    // Frozen precipitation cannot safely imply either rain or an all-clear.
                    if (mm.isFinite() && mm >= 0 && code in 0..99 && code !in 66..79 &&
                        code !in 85..86 && code !in 56..57) {
                        put(ms, mm)
                        skies[ms] = OpenMeteo.skyFromWmo(code)
                    }
                }
            }
            return RainWindow(zone, amounts, skies)
        }
    }
}
