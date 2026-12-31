package uk.sume.brolly.data

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import uk.sume.brolly.ui.Fmt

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
        assertEquals("< 1", Fmt.pollutantNumber(PollutantReading(Pollutant.CO, 0.0, "mg/m³", PollutantWindow.Hour8Max, subIndex = 4)))
        assertEquals("0", Fmt.pollutantNumber(PollutantReading(Pollutant.CO, 0.0, "mg/m³", PollutantWindow.Current)))
        assertEquals("0.18", Fmt.pollutantNumber(PollutantReading(Pollutant.CO, 0.184, "mg/m³", PollutantWindow.Current)))
        assertEquals("1.5", Fmt.pollutantNumber(PollutantReading(Pollutant.CO, 1.5, "mg/m³", PollutantWindow.Hour8Max)))
        assertEquals("12", Fmt.pollutantNumber(PollutantReading(Pollutant.CO, 12.2, "mg/m³", PollutantWindow.Hour8Max)))
        assertEquals("10", Fmt.pollutantNumber(PollutantReading(Pollutant.PM25, 10.0, "µg/m³", PollutantWindow.Hour24)))
        assertEquals("4.3", Fmt.pollutantNumber(PollutantReading(Pollutant.PM25, 4.3, "µg/m³", PollutantWindow.Current)))
        assertEquals("125", Fmt.pollutantNumber(PollutantReading(Pollutant.O3, 125.4, "µg/m³", PollutantWindow.Current)))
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
