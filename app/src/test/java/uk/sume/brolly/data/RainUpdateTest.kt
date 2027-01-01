package uk.sume.brolly.data

import org.junit.Assert.*
import org.junit.Test

class RainUpdateTest {
    private val now = 100 * QUARTER
    private val gauge = Reading("rain", 3.6, "mm/h", "Pinned", Singapore.SOURCE, now, 5)
    private val report = PlaceWeather(
        placeId = "a", fetchedAtMs = now - 2 * QUARTER, tempC = 27.0,
        tempSource = "Station", tempObservedAtMs = now - 2 * QUARTER, tempModelled = false,
        sky = Sky.Clear, isDay = true, rainMmH = 0.0, humidity = null, windKmh = null,
        windFromDeg = null, uv = null, air = null, minutesToRain = 180,
        hours = emptyList(), readings = emptyList(),
    )

    @Test fun warmHomeAcceptsWidgetAndRainWritesWithoutRollingBack() {
        val state = WeatherState(report, failed = true)
        val partial = report.withRainUpdate(null, listOf(gauge), null, now, now)
        assertEquals(WeatherState(partial, failed = true), state.acceptCached(partial))
        val widget = partial.copy(fetchedAtMs = now, tempC = 28.0)
        val updated = state.acceptCached(widget)
        assertEquals(WeatherState(widget), updated)
        assertEquals(updated, updated.acceptCached(partial))
        assertTrue(state.copy(loading = true).acceptCached(widget).loading)
    }

    @Test fun outlookAndGaugeKeepTheirOwnClocks() {
        val area = Singapore.AreaForecast("Thundery showers", now + QUARTER, now)
        val gauges = listOf(gauge, gauge.copy(station = "Nearby", value = 0.0))
        val wet = report.withRainUpdate(area, gauges, null, now, now)
        assertEquals(report.fetchedAtMs, wet.fetchedAtMs)
        assertEquals(report.tempObservedAtMs, wet.tempObservedAtMs)
        assertTrue(wet.hasFreshNowcast(now))
        assertEquals(Sky.Thunder, wet.sky)
        assertEquals(gauges, wet.readings)
        assertEquals("Pinned", wet.rainSource)
        assertEquals(0, wet.minutesToRain)
        val dry = wet.withRainUpdate(null, listOf(gauge.copy(observedAtMs = now + 1, value = 0.0)), null, now, now + 1)
        assertEquals(Sky.Overcast, dry.sky)
        assertNull(dry.minutesToRain)
        assertEquals(dry, dry.withRainUpdate(area.copy(updated = now - 1), gauges, null, now, now + 1))
    }

    @Test fun staleOrFutureSamplesCannotReplaceWeather() {
        val area = Singapore.AreaForecast("Showers", now, now - QUARTER)
        val invalid = listOf(gauge.copy(observedAtMs = now - 3 * QUARTER), gauge.copy(observedAtMs = now + 1))
        assertEquals(report, report.withRainUpdate(area, invalid, null, now, now))
    }

    @Test fun shortForecastUsesIntervalStartAndOriginalCountdownClock() {
        val window = RainWindow("UTC", mapOf(now + QUARTER to 0.0, now + 2 * QUARTER to 0.5))
        val next = window.applyTo(report, now)
        assertEquals(45, next.minutesToRain)
        assertEquals(report.fetchedAtMs, next.fetchedAtMs)
        val wet = window.applyTo(next, now + QUARTER)
        assertEquals(2.0, wet.rainMmH, 0.0)
        assertTrue(wet.readings.single().modelled)
        assertEquals(0, wet.minutesToRain)
        val observed = report.copy(readings = listOf(gauge))
        assertEquals(observed, window.applyTo(observed, now))
        assertEquals(report, report.withRainUpdate(null, emptyList(), window, report.fetchedAtMs - 1, now))
    }

    @Test fun missingIntervalsCannotCancelLaterRain() {
        val window = RainWindow("UTC", mapOf(now + QUARTER to 0.0, now + 3 * QUARTER to 1.0))
        assertEquals(180, window.applyTo(report, now).minutesToRain)
        assertNull(window.applyTo(report.copy(minutesToRain = 35), now).minutesToRain)
    }
}
