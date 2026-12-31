package uk.sume.brolly.data

import kotlinx.serialization.json.Json
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
import uk.sume.brolly.R
import uk.sume.brolly.ui.Fmt
import uk.sume.brolly.ui.airAdviceRes
import uk.sume.brolly.ui.readingRows

class AirQualityTest {
    private val eastPlace = Place("sg-east", "Tampines", lat = 1.357, lon = 103.94)

    private val sgPayload = """
        {
          "code": 0,
          "data": {
            "regionMetadata": [
              {"name": "north", "labelLocation": {"latitude": 1.41803, "longitude": 103.82}},
              {"name": "east", "labelLocation": {"latitude": 1.35735, "longitude": 103.94}},
              {"name": "west", "labelLocation": {"latitude": 1.35735, "longitude": 103.7}}
            ],
            "items": [{
              "timestamp": "2026-12-31T18:00:00+08:00",
              "readings": {
                "psi_twenty_four_hourly": {"north": 31, "east": 42, "west": 31},
                "pm25_twenty_four_hourly": {"north": 7, "east": 10, "west": 7},
                "pm10_twenty_four_hourly": {"north": 16, "east": 23, "west": 26},
                "no2_one_hour_max": {"north": 17, "east": 20, "west": 26},
                "o3_eight_hour_max": {"north": 35, "east": 19, "west": 14},
                "so2_twenty_four_hourly": {"north": 6, "east": 3, "west": 4},
                "co_eight_hour_max": {"north": 0, "east": 0, "west": 0.45},
                "pm25_sub_index": {"north": 31, "east": 42, "west": 31},
                "pm10_sub_index": {"north": 16, "east": 23, "west": 26},
                "o3_sub_index": {"north": 15, "east": 8, "west": 6},
                "so2_sub_index": {"north": 4, "east": 2, "west": 2},
                "co_sub_index": {"north": 3, "east": 4, "west": 5}
              }
            }]
          }
        }
    """.trimIndent()

    @Test fun singaporeParsesSixPollutantsAndSubIndices() {
        val (aq, reading) = Singapore.parsePsi(eastPlace, sgPayload)!!
        assertEquals(42, aq.value)
        assertEquals("PSI", aq.scale)
        assertEquals("East region", reading.station)
        assertEquals(
            listOf(Pollutant.PM25, Pollutant.PM10, Pollutant.NO2, Pollutant.O3, Pollutant.SO2, Pollutant.CO),
            aq.pollutants.map { it.pollutant },
        )
        val byKind = aq.pollutants.associateBy { it.pollutant }
        assertEquals(10.0, byKind.getValue(Pollutant.PM25).value, 0.001)
        assertEquals(PollutantWindow.Hour24, byKind.getValue(Pollutant.PM25).window)
        assertEquals(42, byKind.getValue(Pollutant.PM25).subIndex)
        assertEquals(PollutantWindow.Hour1Max, byKind.getValue(Pollutant.NO2).window)
        assertNull(byKind.getValue(Pollutant.NO2).subIndex)
        assertEquals(PollutantWindow.Hour8Max, byKind.getValue(Pollutant.O3).window)
        assertEquals(PollutantWindow.Hour8Max, byKind.getValue(Pollutant.CO).window)
        assertEquals("mg/m³", byKind.getValue(Pollutant.CO).unit)
        assertEquals(0.0, byKind.getValue(Pollutant.CO).value, 0.001)
        assertEquals(4, byKind.getValue(Pollutant.CO).subIndex)

        val westPlace = Place("sg-west", "Jurong", lat = 1.357, lon = 103.70)
        val westCo = Singapore.parsePsi(westPlace, sgPayload)!!.first.pollutants.first { it.pollutant == Pollutant.CO }
        assertEquals(0.45, westCo.value, 0.001)
    }

    private val hourlyPayload = """
        {"data":{"regionMetadata":[
          {"name":"west","labelLocation":{"latitude":1.357,"longitude":103.7}},
          {"name":"east","labelLocation":{"latitude":1.357,"longitude":103.94}}
        ],"items":[{
          "timestamp":"2026-12-31T17:00:00+08:00",
          "readings":{"pm25_one_hourly":{"north":5,"east":18,"west":7}}
        }]}}
    """.trimIndent()

    @Test fun hourlyPm25WorksWithoutPsiAndSurvivesSerialization() {
        val hourly = Singapore.parseHourlyPm25(eastPlace, hourlyPayload)!!
        assertEquals("East region", hourly.station)
        assertEquals(18.0, hourly.value, 0.001)
        assertEquals("µg/m³", hourly.unit)
        assertFalse(hourly.modelled)
        val cached = Json.decodeFromString(Reading.serializer(), Json.encodeToString(Reading.serializer(), hourly))
        assertEquals(hourly, listOf(cached).hourlyPm25(hourly.observedAtMs))
        assertEquals(listOf(listOf("pm25", "uv")), readingRows(listOf("pm25", "uv"), 2, true))
        assertNull(listOf(cached).hourlyPm25(hourly.observedAtMs - 1))
    }

    @Test fun previousCacheSeparatesHourlyReadingOnceAndKeepsThePsiBreakdown() {
        val (aq, index) = Singapore.parsePsi(eastPlace, sgPayload)!!
        val hourly = Singapore.parseHourlyPm25(eastPlace, hourlyPayload)!!
        val nested = PollutantReading(Pollutant.PM25, hourly.value, hourly.unit, PollutantWindow.Hour1,
            observedAtMs = hourly.observedAtMs)
        val old = PlaceWeather(
            placeId = eastPlace.id, fetchedAtMs = index.observedAtMs, tempC = 28.0,
            tempSource = "Test", tempObservedAtMs = index.observedAtMs, tempModelled = false,
            sky = Sky.Clear, isDay = true, rainMmH = 0.0, humidity = null, windKmh = null,
            windFromDeg = null, uv = null, minutesToRain = null, hours = emptyList(),
            air = aq.copy(pollutants = listOf(nested) + aq.pollutants), readings = listOf(index),
        )
        val migrated = old.restoreHourlyPm25()
        assertEquals(aq, migrated.air)
        assertEquals(hourly.observedAtMs, migrated.readings.hourlyPm25(index.observedAtMs)?.observedAtMs)
        assertEquals(migrated, migrated.restoreHourlyPm25())
    }

    @Test fun diagnosticsDistinguishRateLimitsAndFreshnessWithoutLoggingPayloads() {
        val hourly = Singapore.parseHourlyPm25(eastPlace, hourlyPayload)!!
        val readings = listOf(hourly)
        val at = hourly.observedAtMs
        assertEquals("missing", emptyList<Reading>().pm25Status(at))
        assertEquals("future ageMin=-1", readings.pm25Status(at - 60_000))
        assertEquals("fresh ageMin=120", readings.pm25Status(at + 120 * 60_000))
        assertEquals("stale ageMin=121", readings.pm25Status(at + 121 * 60_000))
        assertEquals("HTTP 429", HttpException(429).pm25Failure())
        assertEquals("IllegalArgumentException", IllegalArgumentException(hourlyPayload).pm25Failure())
    }

    @Test fun hourlyPm25RejectsMissingOrInvalidRegionalValues() {
        for (value in listOf("null", "-1", "\"NaN\"")) {
            assertNull(Singapore.parseHourlyPm25(eastPlace, hourlyPayload.replace(":18", ":$value")))
        }
        assertNull(Singapore.parseHourlyPm25(eastPlace, hourlyPayload.replace("\"east\":18", "\"south\":18")))
    }

    @Test fun malformedOptionalFieldsPreserveObservedPsiAndOtherPollutants() {
        val partial = """
            {"data":{
              "regionMetadata":[{"name":"east","labelLocation":{"latitude":1.357,"longitude":103.94}}],
              "items":[{"timestamp":"2026-12-31T18:00:00+08:00","readings":{
                "psi_twenty_four_hourly":{"east":42},
                "no2_one_hour_max":null,
                "o3_eight_hour_max":{"east":[]},
                "pm25_twenty_four_hourly":{"east":10},
                "pm25_sub_index":null,
                "pm10_twenty_four_hourly":{"east":23},
                "pm10_sub_index":{"east":23}
              }}]
            }}
        """.trimIndent()
        val (aq, reading) = Singapore.parsePsi(eastPlace, partial)!!
        assertEquals(42, aq.value)
        assertFalse(reading.modelled)
        val rows = aq.pollutants.associateBy { it.pollutant }
        assertEquals(2, rows.size)
        assertNull(rows[Pollutant.NO2])
        assertNull(rows[Pollutant.O3])
        assertNull(rows.getValue(Pollutant.PM25).subIndex)
        assertEquals(23, rows.getValue(Pollutant.PM10).subIndex)
    }

    @Test fun adviceUsesActualScaleAndPrioritisesStaleReadings() {
        assertEquals(R.string.air_advice_psi, airAdviceRes("PSI", AirBand.Good, false))
        assertEquals(R.string.air_advice_psi_moderate, airAdviceRes("PSI", AirBand.Moderate, false))
        assertEquals(R.string.air_advice_unhealthy, airAdviceRes("PSI", AirBand.Unhealthy, false))
        assertEquals(R.string.air_advice_very_unhealthy, airAdviceRes("PSI", AirBand.VeryUnhealthy, false))
        assertEquals(R.string.air_advice_hazardous, airAdviceRes("PSI", AirBand.Hazardous, false))
        assertEquals(R.string.air_advice_good, airAdviceRes("AQI", AirBand.Good, false))
        assertEquals(R.string.air_advice_stale, airAdviceRes("PSI", AirBand.Unhealthy, true))
    }

    @Test fun pm25BandsMatchNeaHourlyThresholds() {
        assertEquals(Pm25Band.Normal, pm25Band(0.0))
        assertEquals(Pm25Band.Normal, pm25Band(55.4))
        assertEquals(Pm25Band.Elevated, pm25Band(55.5))
        assertEquals(Pm25Band.Elevated, pm25Band(56.0))
        assertEquals(Pm25Band.Elevated, pm25Band(150.0))
        assertEquals(Pm25Band.High, pm25Band(151.0))
        assertEquals(Pm25Band.High, pm25Band(250.0))
        assertEquals(Pm25Band.VeryHigh, pm25Band(251.0))
        assertEquals(Pm25Band.VeryHigh, pm25Band(400.0))
    }

    @Test fun readingRowsPairHourlyPm25WithPsiAndDropItWhenStale() {
        val kinds = listOf("rain", "wind", "temp", "humidity", "air", "uv")
        assertEquals(
            listOf(listOf("rain", "wind"), listOf("temp", "humidity"), listOf("pm25", "air"), listOf("uv")),
            readingRows(kinds, columns = 2, hasHourlyPm25 = true),
        )
        assertEquals(
            listOf(listOf("rain", "wind"), listOf("temp", "humidity"), listOf("air", "uv")),
            readingRows(kinds, columns = 2, hasHourlyPm25 = false),
        )
        assertEquals(
            listOf(listOf("rain"), listOf("wind"), listOf("temp"), listOf("humidity"), listOf("pm25"), listOf("air"), listOf("uv")),
            readingRows(kinds, columns = 1, hasHourlyPm25 = true),
        )
        val hourly = Singapore.parseHourlyPm25(eastPlace, hourlyPayload)!!
        assertNotNull(listOf(hourly).hourlyPm25(hourly.observedAtMs + 120 * 60_000L))
        assertNull(listOf(hourly).hourlyPm25(hourly.observedAtMs + 121 * 60_000L))
    }

    @Test fun openMeteoParsesPollutantsAndConvertsCoToMg() {
        val body = """
            {
              "current_units": {
                "us_aqi": "USAQI",
                "pm2_5": "μg/m³",
                "carbon_monoxide": "μg/m³"
              },
              "current": {
                "time": 1798711200,
                "us_aqi": 27,
                "pm2_5": 4.3,
                "pm10": 10.2,
                "nitrogen_dioxide": 26.2,
                "ozone": 42.0,
                "sulphur_dioxide": 1.7,
                "carbon_monoxide": 184.0
              }
            }
        """.trimIndent()
        val aq = OpenMeteo.parseAirQuality(body)!!
        assertEquals(27, aq.value)
        assertEquals("AQI", aq.scale)
        assertEquals(6, aq.pollutants.size)
        assertTrue(aq.pollutants.all { it.window == PollutantWindow.Current && it.subIndex == null })
        val byKind = aq.pollutants.associateBy { it.pollutant }
        assertEquals(4.3, byKind.getValue(Pollutant.PM25).value, 0.001)
        assertEquals("µg/m³", byKind.getValue(Pollutant.PM25).unit)
        assertEquals(0.184, byKind.getValue(Pollutant.CO).value, 0.0001)
        assertEquals("mg/m³", byKind.getValue(Pollutant.CO).unit)
    }

    @Test fun openMeteoSkipsNullAndNegativeValuesAndRequiresAqi() {
        val missingAqi = """{"current":{"time":100,"pm2_5":4.0}}"""
        assertNull(OpenMeteo.parseAirQuality(missingAqi))

        val partial = """{"current_units":{"carbon_monoxide":"mg/m³"},"current":{"time":100,"us_aqi":55,"pm2_5":null,"pm10":-1,"carbon_monoxide":0.32}}"""
        val aq = OpenMeteo.parseAirQuality(partial)!!
        assertEquals(listOf(Pollutant.CO), aq.pollutants.map { it.pollutant })
        assertEquals(0.32, aq.pollutants.single().value, 0.001)
    }

    @Test fun formatsPollutantsWithoutFakePrecision() {
        fun format(p: PollutantReading) = Fmt.pollutantNumber(p, Locale.US)
        assertEquals("< 1", format(PollutantReading(Pollutant.CO, 0.0, "mg/m³", PollutantWindow.Hour8Max, subIndex = 4)))
        assertEquals("0", format(PollutantReading(Pollutant.CO, 0.0, "mg/m³", PollutantWindow.Current)))
        assertEquals("0.18", format(PollutantReading(Pollutant.CO, 0.184, "mg/m³", PollutantWindow.Current)))
        assertEquals("1.5", format(PollutantReading(Pollutant.CO, 1.5, "mg/m³", PollutantWindow.Hour8Max)))
        assertEquals("12", format(PollutantReading(Pollutant.CO, 12.2, "mg/m³", PollutantWindow.Hour8Max)))
        assertEquals("10", format(PollutantReading(Pollutant.PM25, 10.0, "µg/m³", PollutantWindow.Hour24)))
        assertEquals("4.3", format(PollutantReading(Pollutant.PM25, 4.3, "µg/m³", PollutantWindow.Current)))
        assertEquals("125", format(PollutantReading(Pollutant.O3, 125.4, "µg/m³", PollutantWindow.Current)))

        val co = PollutantReading(Pollutant.CO, 0.184, "mg/m³")
        assertEquals("0,18", Fmt.pollutantNumber(co, Locale.GERMANY))
    }

    @Test fun legacyAirQualityJsonDefaultsToEmptyPollutants() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val legacy = json.decodeFromString(
            AirQuality.serializer(),
            """{"value":42,"scale":"PSI","source":"NEA via data.gov.sg","observedAtMs":1000}""",
        )
        assertTrue(legacy.pollutants.isEmpty())

        val (aq, _) = Singapore.parsePsi(eastPlace, sgPayload)!!
        val roundTrip = json.decodeFromString(AirQuality.serializer(), json.encodeToString(AirQuality.serializer(), aq))
        assertEquals(aq, roundTrip)
    }
}
