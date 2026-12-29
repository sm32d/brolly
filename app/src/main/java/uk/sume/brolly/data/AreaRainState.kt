package uk.sume.brolly.data

import kotlinx.serialization.Serializable

/** Forecast changes and gauge observations have independent clocks and meanings. */
@Serializable
internal data class AreaRainState(
    val wetOutlook: Boolean = false,
    val updated: Long = 0,
    val station: String? = null,
    val lastReading: Long = 0,
    val wetAt: Long = 0,
    val dryAt: Long = 0,
) {
    fun check(area: Singapore.AreaForecast?, gauge: Reading?, now: Long): Pair<AreaRainState, RainChange?> {
        var next = this
        var change: RainChange? = null
        if (area != null && area.updated > updated && area.end > now && now - area.updated in 0..30 * 60_000L &&
            Singapore.skyFromForecast(area.text) != null) {
            val wet = Singapore.isWet(area.text)
            if (wet && !wetOutlook) change = RainChange.Start
            next = copy(wetOutlook = wet, updated = area.updated)
        }
        if (gauge != null && gauge.observedAtMs > lastReading && !gauge.modelled &&
            gauge.value.isFinite() && gauge.value >= 0 && now - gauge.observedAtMs in 0..Singapore.RAIN_LIVE_MS) {
            val time = gauge.observedAtMs
            next = next.copy(station = gauge.station, lastReading = time)
            next = when {
                gauge.value > 0 -> next.copy(wetAt = time, dryAt = 0)
                station != gauge.station || wetAt == 0L || time - wetAt > 60 * 60_000L ->
                    next.copy(wetAt = 0, dryAt = 0)
                dryAt == 0L -> next.copy(dryAt = time)
                time - dryAt < 5 * 60_000L -> next
                else -> {
                    if (change == null) change = RainChange.End
                    next.copy(wetAt = 0, dryAt = 0)
                }
            }
        }
        return next to change
    }
}
