package uk.sume.brolly

import androidx.test.platform.app.InstrumentationRegistry
import uk.sume.brolly.data.*
import uk.sume.brolly.ui.headline
import uk.sume.brolly.ui.windSector
import uk.sume.brolly.ui.todaySunTimes
import uk.sume.brolly.ui.airLabel
import uk.sume.brolly.ui.airBandTone
import uk.sume.brolly.ui.homeHours
import uk.sume.brolly.ui.advice
import uk.sume.brolly.ui.ageLabel
import uk.sume.brolly.ui.freshSample
import uk.sume.brolly.ui.scene.Skylines
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlinx.coroutines.runBlocking

class WeatherTest {
    @Test fun widgetsJoinForegroundRefreshOnlyForTheSamePlace() = runBlocking {
        val first = Place("city-one", "London", lat = 51.5, lon = -0.1)
        val second = first.copy(id = "city-two", name = "Paris", lat = 48.8, lon = 2.3)
        val gate = CompletableDeferred<Unit>()
        val calls = mutableListOf<String>()
        val access = WeatherAccess(Repository(context, File(context.cacheDir, "widget-refresh"),
            forecast = { p, time ->
                calls.add(p.id)
                if (p == first) gate.await()
                sample("").copy(observedAtMs = time)
            }, airQuality = { null }))
        kotlinx.coroutines.withTimeout(15000) {
            val foreground = async { access.refresh(first) { true } }
            val widget = async { access.refresh(first) { true } }
            assertNotNull(access.refresh(second) { true })
            gate.complete(Unit)
            assertSame(foreground.await(), widget.await())
            assertEquals(1, calls.count { it == first.id })
            assertNull(access.refresh(first) { false })
        }
    }

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val now = 3600000L

    private fun sample(interval: String) = OpenMeteo.parse(
        """{"timezone":"Asia/Kolkata",
            "current": {"time":3600,"temperature_2m":2,"weather_code":73,"precipitation":1$interval},
            "hourly":{"time":[0,3600,7200,10800],"temperature_2m":[0,1,2,3]},
            "minutely_15":{"time":[2700,3600,4500],"precipitation":[1,1,0]}}""", now)

    @Test fun solarEventsStayOnThePlacesLocalDayWithoutTemperatureRows() {
        val forecast = OpenMeteo.parse(
            """{"timezone":"Asia/Singapore","current":{"temperature_2m":28},
                "hourly":{"time":[]},"daily":{"time":[1704038400,1704124800],
                "sunrise":[1704063600,null],"sunset":[1704106800,0]}}""", now)
        val day = SunTimes("2024-01-01", 1704063600000L, 1704106800000L)
        assertEquals(day, forecast.sunTimes.first())
        val local = weather.copy(zone = forecast.zone, sunTimes = forecast.sunTimes)
        assertNull(local.todaySunTimes(1704038399999L))
        assertEquals(day, local.todaySunTimes(1704038400000L))
        assertNull(local.todaySunTimes(1704124800000L))
        assertNull(forecast.sunTimes.last().riseMs)
        assertNull(forecast.sunTimes.last().setMs)
        assertTrue(sample("").sunTimes.isEmpty())
    }

    @Test fun windUsesEightCompassSectorsAndWrapsAtNorth() {
        assertEquals((0..7).toList(), (0 until 360 step 45).map(::windSector))
        assertEquals(0, windSector(22))
        assertEquals(1, windSector(23))
        assertEquals(7, windSector(337))
        assertEquals(0, windSector(338))
        assertEquals(0, windSector(360))
    }

    @Test fun ratesAndSnow() {
        assertEquals(4.0, sample(",\"interval\":900").rainMmH, 0.001)
        assertEquals(1.0, sample(",\"interval\":3600").rainMmH, 0.001)
        assertEquals(4.0, sample("").rainMmH, 0.001)
        assertEquals(Sky.Snow, sample("").sky)
    }

    @Test fun chanceBelongsToPrecedingHourAndMissingIsUnknown() {
        val parsed = OpenMeteo.parse(
            """{"current":{"temperature_2m":21,"apparent_temperature":23.5},
                "hourly":{"time":[3600,7200,10800,14400],"precipitation_probability":[99,0,75,null]}}""", now)
        assertEquals(23.5, parsed.feelsLikeC!!, .001)
        val w = weather.copy(hours = parsed.hours, currentChance = parsed.currentChance)
        assertEquals(listOf(0, 75, null, null), w.homeHours(now).map { it.rainChance })
        assertEquals(75, w.homeHours(now + 3600000).first().rainChance)
    }

    @Test fun regionalAdviceExpiresEvenWhileHomeIsOpen() {
        val period = OutlookPeriod(now, now + 7200000, "Thundery Showers", true)
        val w = weather.copy(neaTiming = true, neaUpdatedMs = now, nowcastEnd = period.endMs,
            rainMmH = 0.0, outlook = listOf(period), hours = sample("").hours, currentChance = 85)
        val boundary = now + 1800000
        assertEquals(listOf(period), w.regionalPeriods(boundary))
        assertTrue(advice(context, w, boundary, w.regionalPeriods(boundary), emptyList())!!.second.contains("Thundery"))
        val later = boundary + 1
        assertEquals(listOf(period), w.regionalPeriods(later))
        assertTrue(advice(context, w, later, w.regionalPeriods(later), w.homeHours(later))!!.second.contains("this hour"))
        assertTrue(w.regionalPeriods(period.endMs).isEmpty())
    }

    @Test fun regionalAndHourlyRemainAvailableWithoutTwoHourFeed() {
        val period = OutlookPeriod(now, now + 7200000, "Cloudy", false)
        val w = weather.copy(neaTiming = false, neaUpdatedMs = 0, nowcastEnd = 0,
            outlook = listOf(period.copy(endMs = now), period), hours = sample("").hours)
        assertEquals(listOf(period), w.regionalPeriods(now))
        assertTrue(w.homeHours(now).isNotEmpty())
    }

    @Test fun forecastFailureKeepsIndependentStationChoices() = runBlocking {
        val time = System.currentTimeMillis()
        val t = rain.copy(kind = "temp", value = 28.0, observedAtMs = time)
        val r = rain.copy(observedAtMs = time)
        val local = Singapore.Result(listOf(t, r, t.copy(station = "A"), r.copy(station = "B")),
            t, r, null, null, null, null, null, 0)
        val repo = Repository(context, context.cacheDir, forecast = { _, _ -> sample("") },
            singapore = { local }, airQuality = { null })
        val result = repo.refresh(here.copy(pinned = mapOf("temp" to "A", "rain" to "B")))
        assertEquals("A", result.tempSource)
        assertEquals("B", result.rainSource)
        assertTrue(result.regionalPeriods(time).isEmpty())
        assertTrue(result.hours.isNotEmpty())
    }

    @Test fun homeShowsCurrentHourAndNext23WithRollover() {
        val hours = (1..30).map { HourPoint(now + it * 3600000L, 25.0, 0.0, Sky.Clear, true, rainChance = it) }
        val w = weather.copy(hours = hours, currentChance = 0)
        assertEquals((0..23).toList(), w.homeHours(now).map { it.rainChance })
        assertEquals((1..24).toList(), w.homeHours(now + 3600000L).map { it.rainChance })
    }

    @Test fun savedForecastAvoidsLiveAdviceAndExpiredHours() {
        val old = weather.copy(fetchedAtMs = now, hours = (1..3).map {
            HourPoint(now + it * 3600000L, 25.0, 0.0, Sky.Clear, true)
        })
        val later = now + 3600000L
        val upcoming = old.futureHours(later)
        assertEquals(listOf(now + 7200000L, now + 10800000L), upcoming.map { it.timeMs })
        assertNull(advice(context, old, later, emptyList(), upcoming))
        assertNull(advice(context, old, now + 10800000L, emptyList(), emptyList()))
    }

    @Test fun snowAdviceDoesNotSayBrolly() {
        // Falling now, and forecast later: neither is umbrella weather.
        assertEquals("Snowing now", advice(context, weather, now, emptyList(), emptyList())!!.first)
        val later = weather.copy(sky = Sky.Clear, rainMmH = 0.0)
        val hours = listOf(HourPoint(now + 3600000L, 0.0, 1.0, Sky.Snow, true, rainChance = 80))
        assertEquals("Snow on the way", advice(context, later, now, emptyList(), hours)!!.first)
    }

    @Test fun futureOnly() {
        val result = sample("")
        assertEquals("Asia/Kolkata", result.zone)
        assertEquals(listOf(7200000L, 10800000L), result.hours.map { it.timeMs })
        assertNull(result.minutesToUpcomingRain)
    }

    private val rain = Reading("rain", 1.0, "mm/h", "Test", "Test", now, 5)
    private val weather = PlaceWeather(
        placeId = "fixture", fetchedAtMs = now, tempC = 0.0, tempSource = "Test",
        tempObservedAtMs = now, tempModelled = false, sky = Sky.Snow, isDay = true,
        rainMmH = 1.0, humidity = null, windKmh = null, windFromDeg = null, uv = null,
        air = null, minutesToRain = 0, hours = emptyList(), readings = listOf(rain))

    @Test fun staleClaimsAndSnow() {
        assertEquals(context.getString(R.string.sky_snow), headline(context, weather, now))
        assertEquals(Freshness.Stale, rain.copy(modelled = true).freshness(now + 660000))
        assertFalse(headline(context, weather, now + 660000).contains("Snowing"))
        assertFalse(headline(context, weather, now + 7200000).contains("Raining"))
    }

    @Test fun countdownExpires() {
        val dry = weather.copy(sky = Sky.Clear, rainMmH = 0.0, minutesToRain = 30,
            readings = listOf(rain.copy(value = 0.0, cadenceMin = 60)))
        assertTrue(headline(context, dry, now + 900000).contains("15"))
        assertFalse(headline(context, dry, now + 1800000).contains("15"))
    }

    private val here = Place("here", "A", lat = 1.33, lon = 103.80)

    @Test fun previewRequiresFreshReading() {
        val sample = weather.copy(readings = listOf(rain.copy(kind = "wind")))
        assertNotNull(sample.freshSample("wind", now))
        assertNull(sample.freshSample("temp", now))
        assertNull(sample.freshSample("wind", now + 660000))
        assertNull(sample.freshSample("wind", now - 1))
    }

    @Test fun keyboardSubmitReusesRequest() = runBlocking {
        var calls = 0
        val response = CompletableDeferred<List<Place>>()
        val search = PlaceSearch(this) { calls++; response.await() }
        search.edit("a")
        assertEquals(listOf(here), search.state.value.savedMatches(listOf(here)))
        assertEquals(SearchPhase.Idle, search.state.value.phase)
        search.edit("am")
        assertEquals(SearchPhase.Waiting, search.state.value.phase)
        search.submit()
        yield()
        assertEquals(SearchPhase.Loading, search.state.value.phase)
        search.submit()
        response.complete(emptyList())
        yield()
        assertEquals(1, calls)
        assertEquals(SearchPhase.Complete, search.state.value.phase)
    }

    @Test fun searchResetDropsLateResponse() = runBlocking {
        val response = CompletableDeferred<List<Place>>()
        val search = PlaceSearch(this) { response.await() }
        search.edit("delhi")
        search.submit()
        yield()
        search.edit("")
        response.complete(listOf(here))
        yield()
        assertEquals(SearchState(), search.state.value)
    }

    @Test fun localMatchesSurviveOfflineAndRetry() = runBlocking {
        val city = here.copy(name = "Amritsar")
        var offline = true
        val search = PlaceSearch(this) { if (offline) error("Offline") else listOf(city) }
        search.edit("am")
        search.submit()
        yield()
        assertEquals(SearchPhase.Failed, search.state.value.phase)
        assertEquals(listOf(city), search.state.value.savedMatches(listOf(city)))
        offline = false
        search.submit()
        yield()
        assertEquals(listOf(city), search.state.value.results)
    }

    @Test fun locationIsolationAndRecovery() = runBlocking {
        val dir = kotlin.io.path.createTempDirectory(context.cacheDir.toPath(), "places").toFile()
        val repo = Repository(context, dir)
        repo.store(weather.copy(placeId = "here", latitude = here.lat, longitude = here.lon))
        assertNotNull(repo.cached(here))
        assertNull(repo.cached(here.copy(lat = 1.40)))
        repo.saveHere(null)
        assertNull(repo.cached(here))
        val saved = here.copy(id = "saved")
        repo.savePlaces(listOf(here, saved))
        File(dir, "places.json").writeText("{")
        assertEquals(listOf(saved), repo.loadPlaces())
        dir.listFiles()?.forEach { it.delete() }
        dir.delete()
        Unit
    }

    @Test fun localForecastSurvivesOutage() = runBlocking {
        val instant = System.currentTimeMillis()
        val t = rain.copy(kind = "temp", unit = "°C", value = 29.0, observedAtMs = instant)
        val pinned = t.copy(station = "Far", value = 26.0)
        val local = Singapore.Result(listOf(t, pinned, rain), t, rain, null, null,
            null, Sky.Thunder, "Thundery showers", instant + 3600000, updatedMs = instant)
        val repo = Repository(context, context.cacheDir, forecast = { _, _ -> error("Offline") },
            singapore = { local }, airQuality = { null })
        val result = repo.refresh(here.copy(pinned = mapOf("temp" to "Far")))
        assertEquals(26.0, result.tempC, 0.001)
        assertFalse(result.active("rain", instant))
        assertTrue(headline(context, result, instant).contains("Thundery"))
        assertFalse(headline(context, result, instant + 3600001).contains("Thundery"))
    }

    @Test fun singaporeTownArt() {
        fun checkArt(lat: Double, lon: Double, id: String) {
            val scene = Skylines.forLocation(lat, lon)
            assertEquals("singapore-$id", scene.id)
            assertSame(scene, Skylines.byId(scene.id))
        }
        checkArt(1.283, 103.86, "bay")
        val city = Place("sg", "Singapore", lat = 1.3521, lon = 103.8198)
        assertEquals("singapore-bay", Skylines.forPlace(city).id)
        assertEquals("singapore-heartland", Skylines.forPlace(city.copy(id = Locator.HERE_ID)).id)
        checkArt(1.436, 103.786, "heartland")
        checkArt(1.31, 103.873, "kallang")
        checkArt(1.35, 103.848, "bishan")
        checkArt(1.333, 103.847, "toa-payoh")
        checkArt(1.34, 103.735, "jurong")
        checkArt(1.405, 103.902, "punggol")
        checkArt(1.355, 103.99, "changi")
        checkArt(1.254, 103.821, "sentosa")
    }

    @Test fun neaRainAgeLimits() {
        val gauge = rain.copy(source = Singapore.SOURCE)
        assertEquals(Freshness.Live, gauge.freshness(now + 600_000))
        assertEquals(Freshness.Delayed, gauge.freshness(now + 600_001))
        assertEquals(Freshness.Delayed, gauge.freshness(now + 1_800_000))
        assertEquals(Freshness.Stale, gauge.freshness(now + 1_800_001))
        assertEquals(Freshness.Stale, gauge.copy(kind = "temp").freshness(now + 660_000))
        assertEquals(Freshness.Model, rain.copy(modelled = true, cadenceMin = 60).freshness(now + 1_860_000))
        val delayed = weather.copy(sky = Sky.Rain, readings = listOf(gauge))
        assertTrue(gauge.ageLabel(context, now + 900_000).contains("Delayed"))
        assertTrue(headline(context, delayed, now + 900_000).contains("Rain recorded"))
        assertFalse(delayed.active("rain", now + 1_800_001))
    }

    @Test fun neaRetryUsesElapsedTime() {
        assertEquals(0L, Singapore.retryDelayMs(null, 1000L))
        assertEquals(15_000L, Singapore.retryDelayMs(1000L, 1000L))
        assertEquals(1L, Singapore.retryDelayMs(1000L, 15_999L))
        assertEquals(0L, Singapore.retryDelayMs(1000L, 16_000L))
    }

    @Test fun rainfallCacheTracksObservationTime() {
        assertEquals(now + 240_000, Singapore.rainRecheckAt(now, now - 60_000))
        assertEquals(now + 60_000, Singapore.rainRecheckAt(now, now - 540_000))
        assertEquals(now + 20_000, Singapore.rainRecheckAt(now, now - 660_000))
        assertEquals(now + 20_000, Singapore.rainRecheckAt(now, now - 1_790_000))
    }

    @Test fun delayedGaugeBeatsModelUntilExpiry() = runBlocking {
        val instant = System.currentTimeMillis()
        var gauge = rain.copy(source = Singapore.SOURCE, value = 0.0, observedAtMs = instant - 1_740_000)
        val repo = Repository(context, File(context.cacheDir, "rain-expiry"),
            forecast = { _, time -> sample("").copy(observedAtMs = time, sky = Sky.Rain) },
            singapore = { Singapore.Result(listOf(gauge), null, gauge, null, null, null, null, null, 0) },
            airQuality = { null })
        val delayed = repo.refresh(here)
        assertEquals(0.0, delayed.rainMmH, 0.001)
        assertEquals(gauge.station, delayed.rainSource)
        gauge = gauge.copy(observedAtMs = instant - 1_860_000)
        assertTrue(repo.refresh(here).readings.single { it.kind == "rain" }.modelled)
    }

    @Test fun partialRefreshPreservesOnlyLiveGauge() = runBlocking {
        val instant = System.currentTimeMillis()
        val gauge = rain.copy(observedAtMs = instant - 120000)
        val temp = gauge.copy(kind = "temp", value = 29.0, observedAtMs = instant)
        val local = Singapore.Result(listOf(temp), temp, null, null, null, null, null, null, 0)
        val dir = File(context.cacheDir, "partial-refresh").apply { mkdirs() }
        val repo = Repository(context, dir, forecast = { _, time -> sample("").copy(observedAtMs = time) },
            singapore = { local }, airQuality = { null })
        val saved = weather.copy(placeId = here.id, latitude = here.lat, longitude = here.lon, readings = listOf(gauge))
        repo.store(saved)
        val result = repo.refresh(here)
        assertEquals(29.0, result.tempC, 0.001)
        assertEquals(gauge, result.readings.single { it.kind == "rain" })
        val delayed = gauge.copy(source = Singapore.SOURCE, observedAtMs = instant - 1_200_000)
        repo.store(saved.copy(readings = listOf(delayed)))
        assertEquals(delayed, repo.refresh(here).readings.single { it.kind == "rain" })
        repo.store(saved.copy(readings = listOf(rain)))
        assertTrue(repo.refresh(here).readings.single { it.kind == "rain" }.modelled)
    }

    @Test fun staleGaugeDoesNotOverrideModel() = runBlocking {
        val local = Singapore.Result(listOf(rain.copy(value = 0.0)), null, rain, null, null,
            null, null, null, 0)
        val repo = Repository(context, context.cacheDir,
            forecast = { _, time -> sample("").copy(observedAtMs = time, sky = Sky.Rain) },
            singapore = { local }, airQuality = { null })
        val result = repo.refresh(here)
        assertTrue(result.readings.first { it.kind == "rain" }.modelled)
        assertEquals(4.0, result.rainMmH, 0.001)
        assertEquals(context.getString(R.string.rain_now), headline(context, result))
    }

    @Test fun usAqiAndPsiHaveSeparateBoundaryLabels() {
        val values = listOf(0, 50, 51, 100, 101, 150, 151, 200, 201, 300, 301, 500)
        val usAqi = listOf(
            AirBand.Good, AirBand.Good, AirBand.Moderate, AirBand.Moderate,
            AirBand.UnhealthyForSensitiveGroups, AirBand.UnhealthyForSensitiveGroups,
            AirBand.Unhealthy, AirBand.Unhealthy, AirBand.VeryUnhealthy, AirBand.VeryUnhealthy,
            AirBand.Hazardous, AirBand.Hazardous,
        )
        val psi = listOf(
            AirBand.Good, AirBand.Good, AirBand.Moderate, AirBand.Moderate,
            AirBand.Unhealthy, AirBand.Unhealthy, AirBand.Unhealthy, AirBand.Unhealthy,
            AirBand.VeryUnhealthy, AirBand.VeryUnhealthy, AirBand.Hazardous, AirBand.Hazardous,
        )
        assertEquals(usAqi, values.map { AirQuality(it, "AQI", "Model", now).band() })
        assertEquals(psi, values.map { AirQuality(it, "PSI", "NEA", now).band() })
        assertEquals("unhealthy for sensitive groups", airLabel(context, AirBand.UnhealthyForSensitiveGroups))
    }

    @Test fun airScaleLegendUsesCorrectRangesAndDistinctTones() {
        val aqi = airBands("AQI")
        val psi = airBands("PSI")
        assertEquals(listOf(0, 51, 101, 151, 201, 301), aqi.map { it.low })
        assertEquals(listOf(0, 51, 101, 201, 301), psi.map { it.low })
        assertEquals(AirBand.entries.toList(), aqi.map { it.band })
        assertEquals(AirBand.entries.filterNot { it == AirBand.UnhealthyForSensitiveGroups }, psi.map { it.band })
        assertEquals(6, aqi.map { airBandTone("AQI", it.band) }.distinct().size)
        assertEquals(5, psi.map { airBandTone("PSI", it.band) }.distinct().size)
    }

    @Test fun headlineUsesScaleSpecificAirLabelWhileFresh() {
        fun reading(scale: String, value: Int) = weather.copy(
            air = AirQuality(value, scale, "Test", now),
            readings = listOf(rain, rain.copy(kind = "air", unit = scale, value = value.toDouble())),
        )
        val sensitive = context.getString(R.string.air_is, context.getString(R.string.air_unhealthy_sensitive_groups))
        val unhealthy = context.getString(R.string.air_is, context.getString(R.string.air_unhealthy))
        assertTrue(headline(context, reading("AQI", 101), now).startsWith(sensitive))
        assertTrue(headline(context, reading("AQI", 150), now).startsWith(sensitive))
        assertTrue(headline(context, reading("AQI", 151), now).startsWith(unhealthy))
        assertTrue(headline(context, reading("PSI", 101), now).startsWith(unhealthy))
        assertFalse(headline(context, reading("AQI", 150), now + 660000).contains(sensitive))
    }

    @Test fun singaporeFallbackKeepsUsAqiBand() = runBlocking {
        val dir = kotlin.io.path.createTempDirectory(context.cacheDir.toPath(), "air").toFile()
        try {
            val local = Singapore.Result(emptyList(), null, null, null, null, null, null, null, 0)
            val repo = Repository(context, dir,
                forecast = { _, time -> sample("").copy(observedAtMs = time) },
                singapore = { local },
                airQuality = { AirQuality(125, "AQI", "Open-Meteo", System.currentTimeMillis()) })
            val result = repo.refresh(here)
            assertEquals(AirBand.UnhealthyForSensitiveGroups, result.air!!.band())
            val row = result.readings.first { it.kind == "air" }
            assertEquals("AQI", row.unit)
            assertTrue(row.modelled)
            assertEquals(AirBand.UnhealthyForSensitiveGroups,
                AirQuality(row.value.toInt(), row.unit, row.source, row.observedAtMs).band())
            val warning = context.getString(R.string.air_is, context.getString(R.string.air_unhealthy_sensitive_groups))
            assertTrue(headline(context, result, result.fetchedAtMs).startsWith(warning))
        } finally {
            dir.deleteRecursively()
        }
        Unit
    }

    @Test fun expiredAirAndUv() {
        val stale = weather.copy(
            air = AirQuality(20, "PSI", "Test", 0), uv = 10.0,
            readings = listOf(rain, rain.copy(kind = "air", observedAtMs = 0),
                rain.copy(kind = "uv", observedAtMs = 0, modelled = true)))
        assertEquals(headline(context, weather, now), headline(context, stale, now))
    }

    @Test fun hazardousAirLeadsWhileCurrent() {
        val local = weather.copy(air = AirQuality(360, "AQI", "Model", now),
            readings = listOf(rain, rain.copy(kind = "air", value = 360.0)))
        val warning = context.getString(R.string.air_is, context.getString(R.string.air_hazardous))
        assertTrue(headline(context, local, now).startsWith(warning))
        assertFalse(headline(context, local, now + 660000).contains(warning))
    }

    @Test fun missingHourlyPrecipitationIsNotDry() {
        assertFalse(sample("").hours.first().rainKnown)
        val parsed = OpenMeteo.parse(
            """{"current":{"temperature_2m":21},"hourly":{"time":[7200,10800,14400],
                "precipitation":[0,0,null]}}""", now)
        assertTrue(parsed.hours[0].rainKnown)
        assertFalse(parsed.hours[1].rainKnown)
    }

    @Test fun localDayBoundary() {
        val start = java.time.Instant.parse("2026-12-23T18:30:00Z").toEpochMilli()
        val day = DayPoint(start, 19800, 22.0, 10.0, Sky.Clear)
        assertTrue(day.isToday(start + 23 * 3600000, "Asia/Kolkata"))
        assertFalse(day.isToday(start + 24 * 3600000, "Asia/Kolkata"))
    }

    @Test fun rollingWindow() {
        val points = (0..48).map { HourPoint(it * 3600000L, 20.0, 0.0, Sky.Clear, true) }
        for (minute in listOf(0, 29, 31, 59)) {
            val future = weather.copy(hours = points).futureHours(now + minute * 60000)
            assertEquals(24, future.size)
            assertEquals(7200000L, future.first().timeMs)
        }
    }
}
