package uk.sume.brolly.ui

import org.junit.Assert.*
import org.junit.Test
import uk.sume.brolly.data.PlaceWeather
import uk.sume.brolly.data.Sky
import uk.sume.brolly.data.SunTimes
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class SolarGeometryTest {
    private val sg = ZoneId.of("Asia/Singapore")
    private val london = ZoneId.of("Europe/London")

    private fun ms(date: String, time: String, zone: ZoneId): Long =
        LocalDate.parse(date).atTime(LocalTime.parse(time)).atZone(zone).toInstant().toEpochMilli()

    private fun weatherWith(zone: String, sunTimes: List<SunTimes>) = PlaceWeather(
        placeId = "test",
        zone = zone,
        fetchedAtMs = 0L,
        tempC = 28.0,
        tempSource = "test",
        tempObservedAtMs = 0L,
        tempModelled = false,
        sky = Sky.Clear,
        isDay = false,
        rainMmH = 0.0,
        humidity = null,
        windKmh = null,
        windFromDeg = null,
        uv = null,
        air = null,
        minutesToRain = null,
        hours = emptyList(),
        readings = emptyList(),
        sunTimes = sunTimes,
    )

    @Test fun elevationCrossesZeroAtRiseAndSetAcrossLatitudes() {
        val cases = listOf(
            "Singapore" to (7.1 / 24.0 to 19.1333 / 24.0),
            "London winter" to (8.1 / 24.0 to 15.8667 / 24.0),
            "London summer" to (4.7167 / 24.0 to 21.35 / 24.0),
        )
        for ((label, pair) in cases) {
            val (r, s) = pair
            val noon = (r + s) / 2.0
            assertEquals("$label rise", 0.0, solarElevation(r, r, s), 1e-6)
            assertEquals("$label set", 0.0, solarElevation(s, r, s), 1e-6)
            assertTrue("$label noon > 0", solarElevation(noon, r, s) > 0.0)
            assertTrue("$label pre-dawn < 0", solarElevation((r - 0.05).coerceAtLeast(0.0), r, s) < 0.0)
            assertTrue("$label post-sunset < 0", solarElevation((s + 0.05).coerceAtMost(1.0), r, s) < 0.0)
            assertTrue("$label midnight < 0", solarElevation(0.0, r, s) < 0.0)
            assertTrue("$label day > night", solarElevation(r + 0.01, r, s) > 0.0)
            assertTrue("$label after set < 0", solarElevation(s + 0.01, r, s) < 0.0)
        }
    }

    @Test fun solarWindowReflectsDayAndNightAndDst() {
        val date = "2026-12-31"
        val rise = ms(date, "07:06", sg)
        val set = ms(date, "19:08", sg)
        val sun = SunTimes(date, rise, set)

        val night = solarWindow(sun, sg, ms(date, "21:12", sg))!!
        assertFalse(night.daytime)
        assertTrue(night.nowFraction > night.setFraction)

        val day = solarWindow(sun, sg, ms(date, "13:07", sg))!!
        assertTrue(day.daytime)
        assertTrue(day.nowFraction in day.riseFraction..day.setFraction)

        // DST spring-forward day (23 h) in London: 06:44 BST is 5 h 44 min after midnight, 19:28 BST is 18 h 28 min.
        val dstDate = "2026-03-29"
        val dstRise = ms(dstDate, "06:44", london)
        val dstSet = ms(dstDate, "19:28", london)
        val dstWindow = solarWindow(SunTimes(dstDate, dstRise, dstSet), london, ms(dstDate, "12:00", london))!!
        assertTrue(dstWindow.daytime)
        assertEquals((5 * 60 + 44) / (23.0 * 60.0), dstWindow.riseFraction, 1e-6)
        assertEquals((18 * 60 + 28) / (23.0 * 60.0), dstWindow.setFraction, 1e-6)
    }

    @Test fun nextSolarEventUsesTomorrowSunriseAfterSunset() {
        val today = SunTimes("2026-12-31", ms("2026-12-31", "07:06", sg), ms("2026-12-31", "19:08", sg))
        val tomorrow = SunTimes("2027-01-01", ms("2027-01-01", "07:06", sg), ms("2027-01-01", "19:09", sg))
        val w = weatherWith("Asia/Singapore", listOf(today, tomorrow))

        assertEquals(today.riseMs, nextSolarEventMs(w, today, ms("2026-12-31", "05:30", sg)))
        assertEquals(today.setMs, nextSolarEventMs(w, today, ms("2026-12-31", "10:00", sg)))
        assertEquals(tomorrow.riseMs, nextSolarEventMs(w, today, ms("2026-12-31", "21:12", sg)))
    }

    @Test fun irregularSunTimesReturnNullWindow() {
        assertNull(solarWindow(SunTimes("2026-12-31", null, 1000L), sg, 500L))
        assertNull(solarWindow(SunTimes("2026-12-31", 2000L, 1000L), sg, 1500L))
        assertNull(solarWindow(SunTimes("bad-date", 1000L, 2000L), sg, 1500L))
    }
}
