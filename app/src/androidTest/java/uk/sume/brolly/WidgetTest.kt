package uk.sume.brolly

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import uk.sume.brolly.data.*
import uk.sume.brolly.widgets.*
import java.io.File

class WidgetTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val place = Place("sg", "Singapore", lat = 1.29, lon = 103.85)
    private val now = java.time.Instant.parse("2026-12-28T01:30:00Z").toEpochMilli()
    private val weather = PlaceWeather(
        placeId = place.id, zone = "Asia/Singapore", fetchedAtMs = now,
        tempC = 28.0, tempSource = "NEA", tempObservedAtMs = now, tempModelled = false,
        sky = Sky.PartlyCloudy, isDay = true, rainMmH = 0.0, humidity = 80, windKmh = 4.0,
        windFromDeg = null, uv = null, air = AirQuality(42, "PSI", "NEA", now),
        minutesToRain = null, readings = listOf(
            Reading("air", 42.0, "PSI", "Central region", "NEA", now, 60)
        ),
        hours = (1..9).map {
            HourPoint(now / 3600000L * 3600000L + it * 3600000L, 29.0 - it / 2, 0.0,
                if (it <= 3) Sky.Rain else Sky.PartlyCloudy, true, rainChance = listOf(80, 65, 40, 10, 5, 5, 0, 0, 0)[it - 1])
        },
        days = (1..4).map { DayPoint(now + it * 86400000L, 28800, 31.0 + it % 2, 24.0 + it % 3,
            if (it == 2) Sky.Rain else Sky.PartlyCloudy) },
        neaDays = true,
    )

    @Test fun resizeAndFontScale() {
        assertTrue(forecastCount(320, 1f) > forecastCount(160, 1f))
        assertTrue(forecastCount(320, 2f) < forecastCount(320, 1f))
    }

    @Test fun compactSourcesAndNighttimeAdviceFit() {
        val night = weather.copy(
            isDay = false, sky = Sky.Overcast, tempSource = "Sembawang Meteorological Station",
            air = AirQuality(32, "PSI", "NEA via data.gov.sg", now),
            neaTiming = true, neaUpdatedMs = now, nowcastEnd = now + 5400000L,
            nowcastText = "Thundery showers",
            outlook = listOf(OutlookPeriod(now, now + 7200000L, "Thundery showers", true)),
        )
        instrumentation.runOnMainSync {
            val density = context.resources.displayMetrics.density
            fun exact(dp: Int) = View.MeasureSpec.makeMeasureSpec((dp * density).toInt(), View.MeasureSpec.EXACTLY)
            fun check(kind: Kind, width: Int, height: Int, key: Int, expected: String) {
                val views = WidgetView(context, 200 + kind.ordinal, kind, width, height, now)
                val root = views.render(place.copy(name = "Yishun"), night).apply(context, FrameLayout(context))
                root.measure(exact(width), exact(height))
                root.layout(0, 0, root.measuredWidth, root.measuredHeight)
                val text = root.findViewById<android.widget.TextView>(key)
                assertTrue("$kind shows ${text.text}", text.text.contains(expected))
                assertEquals(0, text.layout.getEllipsisCount(0))
                assertTrue(text.height > 0)
            }
            check(Kind.Now, 142, 162, R.id.stamp, "Sembawang")
            check(Kind.Air, 142, 162, R.id.stamp, "NEA")
            check(Kind.Air, 142, 162, R.id.primary, "24h PSI")
            check(Kind.Air, 142, 162, R.id.advice_detail, "Central region")
            check(Kind.Brolly, 214, 98, R.id.advice_detail, "until")
            check(Kind.Outlook, 296, 268, R.id.stamp, "NEA forecast")
        }
    }

    @Test fun regionalForecastRollsForward() {
        val hour = 3600000L
        val morning = now - 7 * hour / 2 // 06:00 in Singapore
        val forecast = weather.copy(outlook = listOf(
            OutlookPeriod(morning, morning + 6 * hour, "Partly Cloudy (Day)", false),
            OutlookPeriod(morning + 6 * hour, morning + 12 * hour, "Thundery Showers", true),
            OutlookPeriod(morning + 12 * hour, morning + 24 * hour, "Light Rain", true),
            OutlookPeriod(morning + 24 * hour, morning + 30 * hour, "Fair (Day)", false),
        ))
        instrumentation.runOnMainSync {
            val density = context.resources.displayMetrics.density
            fun at(time: Long, width: Int = 324): View {
                val root = WidgetView(context, 307, Kind.Regional, width, 152, time)
                    .render(place, forecast).apply(context, FrameLayout(context))
                fun exact(dp: Int) = View.MeasureSpec.makeMeasureSpec((dp * density).toInt(), View.MeasureSpec.EXACTLY)
                root.measure(exact(width), exact(152))
                root.layout(0, 0, root.measuredWidth, root.measuredHeight)
                return root
            }
            fun View.cells() = findViewById<LinearLayout>(R.id.forecast)
            fun View.text(key: Int) = findViewById<android.widget.TextView>(key).text.toString()
            val first = at(now)
            assertEquals(3, first.cells().childCount)
            assertEquals("Morning", first.text(R.id.period_name))
            assertEquals("06:00–12:00", first.text(R.id.period_time))
            assertTrue(first.text(R.id.top_stamp).contains("NEA forecast"))
            assertNotNull(first.cells().getChildAt(0).background)
            assertNull(first.cells().getChildAt(1).background)
            val captions = (0..2).map { first.cells().getChildAt(it).findViewById<android.widget.TextView>(R.id.period_weather) }
            assertEquals(1, captions.map { it.top + it.baseline }.distinct().size)
            assertEquals("Thundery showers", first.cells().getChildAt(1).text(R.id.period_weather))
            val noon = at(morning + 6 * hour, 250)
            assertEquals("Afternoon", noon.text(R.id.period_name))
            assertEquals("06:00–12:00", noon.cells().getChildAt(2).text(R.id.period_time))
            assertTrue(noon.cells().getChildAt(2).text(R.id.period_name).endsWith("morning"))
            val evening = at(morning + 15 * hour, 296)
            assertEquals("Tonight", evening.text(R.id.period_name))
            assertEquals("18:00–06:00", evening.text(R.id.period_time))
            assertEquals("Overnight", at(morning + 19 * hour).text(R.id.period_name))
            assertEquals(1, at(morning + 24 * hour).cells().childCount)
            val expired = at(morning + 30 * hour)
            assertEquals(0, expired.cells().childCount)
            assertEquals(context.getString(R.string.regional_unavailable), expired.text(R.id.primary))
            val image = Bitmap.createBitmap(first.width, first.height, Bitmap.Config.ARGB_8888)
            first.draw(Canvas(image))
            File(context.cacheDir, "preview_regional.png").outputStream().use {
                image.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }

    @Test fun renderAllWidgets() {
        instrumentation.runOnMainSync {
            val density = context.resources.displayMetrics.density
            fun px(dp: Int) = (dp * density).toInt()
            val output = Bitmap.createBitmap(px(360), px(772), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            canvas.drawColor(0xff141414.toInt())
            fun render(kind: Kind, x: Int, y: Int, w: Int, h: Int) {
                val parent = FrameLayout(context)
                val views = WidgetView(context, 100 + kind.ordinal, kind, w, h, now)
                val root = views.render(place, weather).apply(context, parent)
                fun exact(dp: Int) = View.MeasureSpec.makeMeasureSpec(px(dp), View.MeasureSpec.EXACTLY)
                root.measure(exact(w), exact(h))
                root.layout(0, 0, px(w), px(h))
                if (kind == Kind.Outlook) {
                    val top = root.findViewById<View>(R.id.current_target)
                    val bottom = root.findViewById<View>(R.id.daily_target)
                    assertTrue(top.hasOnClickListeners() && bottom.hasOnClickListeners())
                    assertEquals(root.height * .43f, top.bottom.toFloat(), 1f)
                    assertEquals(top.bottom, bottom.top)
                } else if (kind == Kind.Brolly) {
                    val summary = root.findViewById<View>(R.id.summary)
                    val detail = root.findViewById<android.widget.TextView>(R.id.advice_detail)
                    assertTrue(root.findViewById<View>(R.id.widget_content).hasOnClickListeners())
                    assertEquals(summary.top.toFloat(), (root.height - summary.bottom).toFloat(), 1f)
                    assertEquals(6 * density, root.findViewById<View>(R.id.reading).paddingTop.toFloat(), .5f)
                    assertEquals(4 * density, detail.paddingTop.toFloat(), .5f)
                    assertTrue(detail.height >= detail.layout.height + detail.paddingTop)
                } else assertTrue(root.findViewById<View>(R.id.summary).hasOnClickListeners())
                val forecast = root.findViewById<LinearLayout>(R.id.forecast)
                if (kind in listOf(Kind.Daily, Kind.Hourly, Kind.Outlook)) {
                    assertTrue(forecast.childCount >= 3)
                    if (kind != Kind.Outlook) assertTrue(forecast.hasOnClickListeners())
                    if (kind == Kind.Hourly) {
                        val chance = forecast.getChildAt(0).findViewById<android.widget.TextView>(R.id.low)
                        assertEquals("80%", chance.text.toString())
                        assertTrue(chance.height > 0)
                    }
                    if (kind == Kind.Daily) {
                        assertEquals(View.VISIBLE, forecast.getChildAt(0).findViewById<View>(R.id.range_bar).visibility)
                    }
                }
                canvas.save()
                canvas.translate(px(x).toFloat(), px(y).toFloat())
                root.draw(canvas)
                canvas.restore()
                val preview = Bitmap.createBitmap(px(w), px(h), Bitmap.Config.ARGB_8888)
                root.draw(Canvas(preview))
                File(context.cacheDir, "preview_${kind.name.lowercase()}.png").outputStream().use {
                    preview.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                WidgetView(context, 1, kind, w, h).render(null, null).apply(context, parent)
            }
            render(Kind.Now, 8, 8, 168, 140)
            render(Kind.Air, 184, 8, 168, 146)
            render(Kind.Brolly, 8, 156, 344, 76)
            render(Kind.Hourly, 8, 240, 344, 124)
            render(Kind.Daily, 8, 372, 344, 140)
            render(Kind.Outlook, 8, 520, 344, 244)
            File(context.cacheDir, "widgets.png").outputStream().use {
                output.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }
}
