package uk.sume.brolly.data

import org.junit.Assert.*
import org.junit.Test

class RainWindowTest {
    private val now = 100 * QUARTER
    private fun window(vararg values: Double) = RainWindow("UTC",
        values.mapIndexed { i, mm -> now + i * QUARTER to mm }.toMap())

    @Test fun quarterIsStampedAtItsEnd() {
        assertEquals(RainEvent(RainChange.Start, now), window(0.0, 0.1).transition(now + 1))
        assertEquals(RainEvent(RainChange.Start, now + 2 * QUARTER),
            window(0.0, 0.0, 0.0, 0.2).transition(now))
        assertNull(window(0.0, 0.0, 0.0, 0.0, 1.0).transition(now))
    }

    @Test fun endRequiresTwoConfirmedDryIntervals() {
        assertEquals(RainEvent(RainChange.End, now + QUARTER),
            window(0.3, 0.1, 0.0, 0.0).transition(now))
        assertNull(window(0.3, 0.0, 0.1).transition(now))
        assertNull(window(0.3, 0.0).transition(now))
        assertNull(window(0.3, 0.01, 0.01).transition(now))
    }

    @Test fun unknownAndFrozenIntervalsBlockPredictions() {
        fun parse(totals: String, codes: String) = RainWindow.parse(
            """{"timezone":"Asia/Singapore","minutely_15":{"time":[90000,90900,91800],
              "precipitation":[$totals],"weather_code":[$codes]}}""")
        assertNull(parse("0,null,1", "1,1,80").transition(now))
        assertNull(parse("1,null,0", "80,0,0").transition(now))
        assertNull(parse("0,1,1", "0,73,80").transition(now))
        assertNull(parse("0,1,1", "0,null,80").transition(now))
        assertNull(parse("0,1,1", "0,80,80").transition(now + 4 * QUARTER))
        assertEquals(RainChange.Start, parse("0,1,1", "0,80,80").transition(now)?.change)
    }
}
