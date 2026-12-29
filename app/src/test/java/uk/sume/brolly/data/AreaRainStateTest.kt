package uk.sume.brolly.data

import org.junit.Assert.*
import org.junit.Test

class AreaRainStateTest {
    private val now = 100 * QUARTER
    private fun forecast(text: String, at: Long) = Singapore.AreaForecast(text, at + 8 * QUARTER, at)
    private fun gauge(value: Double, at: Long, station: String = "North") =
        Reading("rain", value, "mm/h", station, Singapore.SOURCE, at, 5)

    @Test fun wetOutlookOnlyAlertsOnceUntilFreshDryOutlook() {
        val wet = forecast("Thundery Showers", now)
        val (state, event) = AreaRainState().check(wet, null, now)
        assertEquals(RainChange.Start, event)
        assertEquals(state, state.check(null, null, now).first)
        assertNull(state.check(forecast("Rain", now + 1), null, now + 1).second)
        assertEquals(state, state.check(forecast("Unknown", now + 1), null, now + 1).first)
        val dry = state.check(forecast("Cloudy", now + 2), null, now + 2).first
        assertNull(dry.check(wet, null, now + 3).second)
        assertEquals(RainChange.Start, dry.check(forecast("Rain", now + 3), null, now + 3).second)
        assertNull(AreaRainState().check(wet, null, now + 3 * QUARTER).second)
    }

    @Test fun endRequiresRainAndTwoDistinctFreshDrySamplesFromSameStation() {
        val wet = AreaRainState().check(null, gauge(1.2, now), now).first
        val first = gauge(0.0, now + QUARTER)
        val (waiting, event) = wet.check(null, first, first.observedAtMs)
        assertNull(event)
        assertNull(waiting.check(null, first, first.observedAtMs).second)
        val later = now + 2 * QUARTER
        assertNull(waiting.check(null, gauge(0.0, later, "South"), later).second)
        assertNull(waiting.check(null, gauge(0.0, later), later + QUARTER).second)
        assertNull(waiting.check(null, null, later).second)
        val (done, end) = waiting.check(null, gauge(0.0, later), later)
        assertEquals(RainChange.End, end)
        assertNull(done.check(null, gauge(0.0, later + QUARTER), later + QUARTER).second)
    }
}
