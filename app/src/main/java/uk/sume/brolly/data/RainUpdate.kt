package uk.sume.brolly.data

internal fun resolveSky(forecast: Sky, gauge: Reading?, modelThunder: Boolean = false): Sky = when {
    gauge == null -> forecast
    gauge.value >= 0.3 -> when {
        modelThunder || forecast == Sky.Thunder -> Sky.Thunder
        gauge.value >= 2.5 -> Sky.Rain
        else -> Sky.Drizzle
    }
    forecast == Sky.Rain || forecast == Sky.Thunder || forecast == Sky.Drizzle -> Sky.Overcast
    else -> forecast
}

// A rain check never advances fetchedAtMs. That clock controls refreshes of the whole report.
internal fun PlaceWeather.withRainUpdate(
    area: Singapore.AreaForecast?, gauges: List<Reading>, window: RainWindow?, started: Long, now: Long,
): PlaceWeather {
    if (window != null) return if (started >= fetchedAtMs) window.applyTo(this, now) else this
    val forecast = area?.takeIf {
        it.updated > neaUpdatedMs && it.end > now && now - it.updated in 0..30 * 60_000L &&
            Singapore.skyFromForecast(it.text) != null
    }
    val prior = readings.firstOrNull { it.kind == "rain" && !it.modelled }
    val usable = gauges.filter {
        !it.modelled && it.value.isFinite() && it.value >= 0 && it.observedAtMs <= now &&
            it.freshness(now) != Freshness.Stale
    }
    val incoming = usable.firstOrNull()?.takeIf { prior == null || it.observedAtMs > prior.observedAtMs }
    if (forecast == null && incoming == null) return this
    val gauge = incoming ?: prior?.takeUnless { it.freshness(now) == Freshness.Stale }
    val text = forecast?.text ?: nowcastText?.takeIf { hasFreshNowcast(now) }
    return copy(
        nowcastText = forecast?.text ?: nowcastText,
        nowcastEnd = forecast?.end ?: nowcastEnd,
        neaUpdatedMs = forecast?.updated ?: neaUpdatedMs,
        neaTiming = forecast != null || neaTiming,
        sky = resolveSky(text?.let(Singapore::skyFromForecast) ?: sky, gauge),
        readings = if (incoming == null) readings else readings.filterNot { it.kind == "rain" } + usable,
        rainMmH = incoming?.value ?: rainMmH,
        rainSource = incoming?.station ?: rainSource,
        minutesToRain = when {
            incoming == null -> minutesToRain
            incoming.value >= 0.1 -> 0
            else -> minutesToRain?.takeIf { it > 0 }
        },
    )
}
