package uk.sume.brolly.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import uk.sume.brolly.MainActivity
import uk.sume.brolly.R
import uk.sume.brolly.data.*
import uk.sume.brolly.ui.*
import uk.sume.brolly.ui.scene.*
import java.time.*
import java.time.format.DateTimeFormatter

internal fun forecastCount(width: Int, fontScale: Float): Int =
    (width / (44 * fontScale.coerceAtLeast(1f))).toInt().coerceIn(1, 7)

internal class WidgetView(
    private val c: Context, private val id: Int, private val kind: Kind,
    widthDp: Int, heightDp: Int,
    private val now: Long = System.currentTimeMillis(),
) {
    private val width = widthDp.coerceIn(90, 640)
    private val height = heightDp.coerceIn(50, 480)
    private val scale = c.resources.configuration.fontScale
    private val view = RemoteViews(c.packageName,
        if (kind == Kind.Outlook) R.layout.widget_outlook else R.layout.weather_widget)

    private fun bitmap(w: Int, h: Int, paint: DrawScope.() -> Unit): Bitmap {
        val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image.asImageBitmap()),
            Size(w.toFloat(), h.toFloat()), paint)
        return image
    }

    private fun background(p: Place?, weather: PlaceWeather?): Bitmap {
        val illustrated = kind == Kind.Now || kind == Kind.Outlook
        val factor = minOf(2f, 640f / width, 420f / height)
        return bitmap((width * factor).toInt(), (height * factor).toInt()) {
            val day = weather?.isDay == true
            val colors = palette(weather?.sky ?: Sky.Clear, day)
            val horizon = size.height * if (kind == Kind.Now) .84f else .43f // Match the two weighted Outlook tap regions.
            clipPath(Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(23f * factor))) }) {
                drawRect(Brush.verticalGradient(listOf(colors.top, colors.mid, colors.bottom), endY = horizon))
                if (illustrated && p != null) {
                    if (!day) {
                        // Cool reflected light behind the silhouette, even on overcast nights.
                        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x884E6894)),
                            startY = horizon * .18f, endY = horizon))
                    }
                    val cityWidth = minOf(size.width, horizon * 1.84f)
                    translate(size.width - cityWidth, 0f) {
                        Skylines.forPlace(p).draw(this, Frame(cityWidth / 390f, horizon, 0f, 0f,
                            colors.ground, colors.ground2, !day))
                    }
                    if (cityWidth < size.width) {
                        drawRect(Brush.horizontalGradient(listOf(colors.top, colors.top, Color.Transparent),
                            endX = size.width - cityWidth * .66f))
                    }
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, colors.ground2, Ink),
                        startY = horizon - 14 * factor, endY = horizon + 14 * factor))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF05060F).copy(alpha = 0.88f)), startY = horizon))
                    drawRect(Brush.horizontalGradient(listOf(Color(0xFF05060F).copy(alpha = 0.68f), Color(0xFF05060F).copy(alpha = 0.08f))))
                    if (kind == Kind.Outlook) {
                        drawRect(Brush.verticalGradient(listOf(Color(0xFF05060F).copy(alpha = 0.60f), Color.Transparent), endY = horizon * .66f))
                    }
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF05060F).copy(alpha = 0.68f)), startY = horizon * .76f))
                } else {
                    drawRect(Ink)
                    if (p != null) {
                        val skyTop = lerp(Ink, colors.top, if (kind == Kind.Air || kind == Kind.Brolly) .46f else .38f)
                        val skyMid = lerp(Ink, colors.mid, if (kind == Kind.Air || kind == Kind.Brolly) .32f else .22f)
                        val skyEnd = when (kind) {
                            Kind.Brolly -> size.height
                            Kind.Air -> size.height * .66f
                            else -> size.height * .48f
                        }
                        drawRect(Brush.verticalGradient(listOf(skyTop, skyMid, Ink), endY = skyEnd))
                        if (kind == Kind.Air) {
                            val haze = hazeFromAir(weather?.air?.value)
                            if (haze > 0.02f) {
                                drawRect(Brush.verticalGradient(
                                    listOf(Color(0xFFD9B77A).copy(alpha = (haze * 0.34f).coerceAtMost(0.42f)), Color.Transparent),
                                    endY = size.height * .72f,
                                ))
                            }
                        }
                        when (kind) {
                            Kind.Hourly -> if (weather != null) drawHourlyCurve(weather, factor)
                            Kind.Daily -> if (weather != null) drawDailyEnvelope(weather, factor)
                            else -> {
                                // Faint, unlit skyline watermark so Brolly, Air, and Regional share the app's world.
                                val watermarkHorizon = size.height * if (kind == Kind.Brolly) .94f else .88f
                                val cityWidth = minOf(size.width, watermarkHorizon * if (kind == Kind.Brolly) 2.2f else 2.5f)
                                val farTone = lerp(Ink, OnScene, 0.09f)
                                val nearTone = lerp(Ink, OnScene, 0.055f)
                                translate(size.width - cityWidth, 0f) {
                                    Skylines.forPlace(p).draw(this, Frame(cityWidth / 390f, watermarkHorizon, 0f, 0f,
                                        farTone, nearTone, lit = false))
                                }
                            }
                        }
                        if (kind == Kind.Brolly) {
                            drawRect(Brush.horizontalGradient(
                                listOf(Ink.copy(alpha = 0.88f), Ink.copy(alpha = 0.62f), Color.Transparent),
                                endX = size.width * .88f,
                            ))
                        } else if (kind != Kind.Hourly && kind != Kind.Daily) {
                            drawRect(Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xFF05060F).copy(alpha = 0.34f)),
                                startY = size.height * .28f,
                            ))
                        }
                    }
                    drawRect(Color(0xFF05060F).copy(alpha = 0.14f))
                }
            }
        }
    }

    private fun DrawScope.drawHourlyCurve(weather: PlaceWeather, factor: Float) {
        val count = forecastCount(width - 32, scale)
        val hours = weather.futureHours(now).take(count)
        if (hours.isEmpty()) return
        val padX = 16f * factor
        val innerW = (size.width - padX * 2).coerceAtLeast(1f)
        val bottomY = size.height * 0.90f
        val topY = size.height * 0.44f
        val spanY = bottomY - topY
        val hasChance = hours.any { (it.rainChance ?: 0) > 0 }
        if (!hasChance) {
            drawLine(Soft.copy(alpha = 0.14f), Offset(padX, bottomY), Offset(size.width - padX, bottomY),
                1.2f * factor, StrokeCap.Round)
            return
        }
        val pts = hours.mapIndexed { i, h ->
            val x = if (hours.size == 1) size.width / 2f else padX + innerW * (i + 0.5f) / hours.size
            val frac = ((h.rainChance ?: 0) / 100f).coerceIn(0f, 1f)
            Offset(x, bottomY - spanY * frac)
        }
        val line = Path().apply {
            moveTo(0f, pts.first().y)
            lineTo(pts.first().x, pts.first().y)
            for (i in 0 until pts.lastIndex) {
                val p0 = pts[i]; val p1 = pts[i + 1]
                val midX = (p0.x + p1.x) / 2f
                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            }
            lineTo(size.width, pts.last().y)
        }
        val area = Path().apply {
            addPath(line)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(area, Brush.verticalGradient(
            listOf(Coral.copy(alpha = 0.22f), Coral.copy(alpha = 0.02f)),
            startY = topY, endY = size.height,
        ))
        drawPath(line, Coral.copy(alpha = 0.38f), style = Stroke(1.6f * factor, cap = StrokeCap.Round))
    }

    private fun DrawScope.drawDailyEnvelope(weather: PlaceWeather, factor: Float) {
        val count = forecastCount(width - 32, scale)
        val days = weather.days.filter { day ->
            val off = ZoneOffset.ofTotalSeconds(day.offsetS)
            Instant.ofEpochMilli(day.dayStartMs).atOffset(off).toLocalDate() >
                Instant.ofEpochMilli(now).atOffset(off).toLocalDate()
        }.take(count)
        if (days.size < 2) return
        val minT = days.minOf { it.lowC }
        val maxT = days.maxOf { it.highC }
        val spanT = (maxT - minT).coerceAtLeast(1.0)
        val padX = 16f * factor
        val innerW = (size.width - padX * 2).coerceAtLeast(1f)
        val topY = size.height * 0.44f
        val bottomY = size.height * 0.88f
        val spanY = bottomY - topY
        fun yFor(t: Double) = bottomY - spanY * ((t - minT) / spanT).toFloat().coerceIn(0f, 1f)
        val highs = days.mapIndexed { i, d -> Offset(padX + innerW * (i + 0.5f) / days.size, yFor(d.highC)) }
        val lows = days.mapIndexed { i, d -> Offset(padX + innerW * (i + 0.5f) / days.size, yFor(d.lowC)) }
        val highPath = Path().apply {
            moveTo(0f, highs.first().y)
            lineTo(highs.first().x, highs.first().y)
            for (i in 0 until highs.lastIndex) {
                val p0 = highs[i]; val p1 = highs[i + 1]
                val midX = (p0.x + p1.x) / 2f
                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            }
            lineTo(size.width, highs.last().y)
        }
        val lowRev = Path().apply {
            moveTo(size.width, lows.last().y)
            lineTo(lows.last().x, lows.last().y)
            for (i in lows.lastIndex downTo 1) {
                val p0 = lows[i]; val p1 = lows[i - 1]
                val midX = (p0.x + p1.x) / 2f
                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            }
            lineTo(0f, lows.first().y)
        }
        val band = Path().apply {
            addPath(highPath)
            lineTo(size.width, lows.last().y)
            lineTo(lows.last().x, lows.last().y)
            for (i in lows.lastIndex downTo 1) {
                val p0 = lows[i]; val p1 = lows[i - 1]
                val midX = (p0.x + p1.x) / 2f
                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            }
            lineTo(0f, lows.first().y)
            close()
        }
        drawPath(band, Brush.verticalGradient(
            listOf(Coral.copy(alpha = 0.20f), Coral.copy(alpha = 0.05f)),
            startY = topY, endY = bottomY,
        ))
        drawPath(highPath, Coral.copy(alpha = 0.36f), style = Stroke(1.5f * factor, cap = StrokeCap.Round))
        drawPath(lowRev, Soft.copy(alpha = 0.24f), style = Stroke(1.2f * factor, cap = StrokeCap.Round))
    }

    private fun airScale(air: AirQuality): Bitmap = bitmap((width - 32) * 2, 24) {
        val factor = 2f
        val bands = airBands(air.scale)
        val gap = 4f * factor
        val step = (size.width - gap * (bands.size - 1)) / bands.size
        val y = size.height / 2
        val radius = 2f * factor
        bands.forEachIndexed { index, band ->
            val left = index * (step + gap)
            val active = band.band == air.band()
            val tone = airBandTone(air.scale, band.band)
            drawLine(if (active) tone else Soft.copy(alpha = .2f),
                Offset(left + radius, y), Offset(left + step - radius, y),
                radius * 2, StrokeCap.Round)
            if (active) {
                val center = Offset(left + step / 2, y)
                drawCircle(Ink, 6 * factor, center)
                drawCircle(tone, 4 * factor, center)
            }
        }
    }

    private fun click(place: Place?, section: Kind): PendingIntent {
        val intent = if (place == null) Intent(c, WidgetSetup::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        else Intent(c, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("widgetPlace", place.id).putExtra("widgetSection", section.name)
        intent.data = Uri.parse("brolly://widget/$id/$section")
        return PendingIntent.getActivity(c, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun RemoteViews.label(key: Int, value: CharSequence?, sp: Int? = null) {
        setViewVisibility(key, if (value.isNullOrBlank()) View.GONE else View.VISIBLE)
        setTextViewText(key, value)
        if (sp != null) setTextViewTextSize(key, TypedValue.COMPLEX_UNIT_SP, sp.toFloat())
    }

    fun render(p: Place?, w: PlaceWeather?): RemoteViews = view.apply {
        setImageViewBitmap(R.id.scene, background(p, w))
        val main = click(p, if (kind == Kind.Outlook) Kind.Now else kind)
        if (kind == Kind.Outlook) {
            setOnClickPendingIntent(R.id.current_target, main)
            setOnClickPendingIntent(R.id.daily_target, click(p, Kind.Daily))
        } else if (kind == Kind.Brolly) {
            // Let the launcher centre the measured block, including when advice has no detail.
            val density = c.resources.displayMetrics.density
            fun dp(value: Int) = (value * density + .5f).toInt()
            setOnClickPendingIntent(R.id.widget_content, main)
            setViewVisibility(R.id.forecast, View.GONE)
            setViewPadding(R.id.widget_content, dp(16), 0, dp(16), 0)
            setViewPadding(R.id.reading, 0, dp(8), 0, 0)
            setViewPadding(R.id.advice_detail, 0, dp(4), 0, 0)
        } else {
            setOnClickPendingIntent(R.id.summary, main)
            setOnClickPendingIntent(R.id.forecast, main)
            setOnClickPendingIntent(R.id.stamp, main)
        }
        removeAllViews(R.id.forecast)
        label(R.id.locality, p?.name ?: c.getString(R.string.app_name))
        label(R.id.top_stamp, null)
        label(R.id.condition, null)
        label(R.id.advice_detail, null)
        label(R.id.stamp, null)
        setViewVisibility(R.id.symbol, View.GONE)
        setViewVisibility(R.id.large_symbol, View.GONE)
        setViewVisibility(R.id.compact_symbol, View.GONE)
        setViewVisibility(R.id.air_scale, View.GONE)
        if (w == null || p == null) {
            label(R.id.primary, if (p == null) c.getString(R.string.choose_place) else c.getString(R.string.open_app), 14)
            return@apply
        }
        val zone = w.zone?.let { ZoneId.of(it) } ?: ZoneId.systemDefault()
        fun format(ms: Long, pattern: String) =
            DateTimeFormatter.ofPattern(pattern).format(Instant.ofEpochMilli(ms).atZone(zone))
        val room = height / scale
        val density = c.resources.displayMetrics.density
        fun fits(text: String, sp: Int, available: Int): Boolean {
            val paint = android.text.TextPaint().apply {
                textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp.toFloat(), c.resources.displayMetrics)
            }
            return paint.measureText(text) <= available * density
        }
        fun stamp(source: String, time: Long, top: Boolean = false) {
            val pattern = if (format(time, "yyyyDDD") == format(now, "yyyyDDD")) "HH:mm" else "d MMM HH:mm"
            val clock = format(time, pattern)
            val short = source.removeSuffix(" Meteorological Station").removeSuffix(" via data.gov.sg")
            val available = width - if (top) 100 else 32
            val text = listOf(short, if (source == w.tempSource && !w.tempModelled) c.getString(R.string.station_short) else "")
                .filter { it.isNotBlank() }.map { "$clock · $it" }
                .firstOrNull { fits(it, 10, available) } ?: clock
            val forecastHeader = (kind == Kind.Hourly || kind == Kind.Daily) &&
                fits(p.name + "     " + text, 12, width - 32)
            val key = if (top || forecastHeader) R.id.top_stamp else R.id.stamp
            label(key, text)
            setContentDescription(key, "$clock · $source")
        }
        fun symbol(image: Bitmap) {
            val key = when {
                kind == Kind.Brolly && height / scale < 94 -> R.id.compact_symbol
                kind == Kind.Now && width / scale >= 136 -> R.id.large_symbol
                else -> R.id.symbol
            }
            setViewVisibility(key, View.VISIBLE)
            setImageViewBitmap(key, image)
        }
        val count = forecastCount(width - 32, scale)
        val spacious = when (kind) {
            Kind.Outlook -> room >= 218
            Kind.Hourly -> room >= 138
            else -> room >= 154
        }
        fun column(title: String, sky: Sky, day: Boolean, high: Double,
                   low: Double? = null, chance: Int? = null, range: Bitmap? = null) {
            val cell = RemoteViews(c.packageName, R.layout.widget_day)
            cell.label(R.id.day_label, title, if (spacious) 13 else 11)
            val inset = if (spacious) ((if (room >= 160) 5 else 2) * density).toInt() else 0
            cell.setViewPadding(R.id.high, 0, inset, 0, 0)
            cell.setViewPadding(R.id.day_label, 0, 0, 0, inset)
            cell.setImageViewBitmap(R.id.day_icon, bitmap(64, 64) { drawSkyGlyph(sky, day) })
            cell.setContentDescription(R.id.day_icon, c.getString(skyWordRes(sky)))
            cell.label(R.id.high, Fmt.tempInt(high), if (spacious) 18 else 15)
            if (range != null) {
                cell.setImageViewBitmap(R.id.range_bar, range)
                cell.setViewVisibility(R.id.range_bar, View.VISIBLE)
            }
            if (kind == Kind.Hourly && room >= 118) {
                // Reserve the same baseline for hours with unknown probability.
                cell.label(R.id.low, chance?.let { "$it%" } ?: " ", 12)
                if (chance == null) cell.setViewVisibility(R.id.low, View.INVISIBLE)
                cell.setTextColor(R.id.low, Coral.toArgb())
                cell.setContentDescription(R.id.low, chance?.let { c.getString(R.string.precip_chance, it) })
            } else cell.label(R.id.low, low?.let { Fmt.tempInt(it) }, if (spacious) 14 else 12)
            addView(R.id.forecast, cell)
        }
        label(R.id.primary, null)
        when (kind) {
            Kind.Now, Kind.Outlook -> {
                val condition = c.getString(skyWordRes(w.sky))
                val temp = Fmt.tempInt(w.tempC)
                val outlook = kind == Kind.Outlook
                val stacked = outlook && room >= 212
                val showIcon = width / scale >= 124
                val available = width - 29 - if (!showIcon) 0 else if (!outlook && width / scale >= 136) 41 else 36
                val inline = "$temp  $condition"
                val separate = stacked || !outlook || !fits(inline, 19, available)
                val size = if (separate && room >= 124) 36 else 21
                label(R.id.primary, if (separate) temp else inline,
                    if (separate && !fits(temp, size, available)) 25 else size)
                if (separate && room >= 96) label(R.id.condition, condition, if (stacked) 15 else 13)
                if (showIcon) symbol(bitmap(96, 96) { drawSkyGlyph(w.sky, w.isDay) })
                stamp(if (w.tempModelled) c.getString(R.string.model_name) else w.tempSource, w.tempObservedAtMs, top = outlook)
                if (outlook) {
                    val provider = if (w.neaDays) "NEA" else "Open-Meteo"
                    label(R.id.stamp, c.getString(R.string.forecast_stamp, provider, format(w.fetchedAtMs, "HH:mm")))
                }
            }
            Kind.Brolly -> {
                val tip = advice(c, w, now, w.regionalPeriods(now), w.homeHours(now).take(6))
                val title = tip?.first ?: c.getString(R.string.check_forecast)
                val showIcon = width / scale >= 186 && room >= 74
                val available = width - 32 - if (showIcon) (if (room < 94) 24 else 36) else 0
                val titleSize = if (room >= 76 && fits(title, 18, available)) 18 else 14
                label(R.id.primary, title, titleSize)
                if (room >= 76 && tip != null) {
                    val detail = tip.second.removeSuffix(".")
                    val timing = if (w.hasFreshNowcast(now) && w.nowcastText?.let { Singapore.isWet(it) } == true)
                        c.getString(R.string.rain_until, format(w.nowcastEnd, "HH:mm")) else null
                    val line = listOfNotNull(detail, timing).firstOrNull { fits(it, 12, available) }
                    label(R.id.advice_detail, line, if (room < 82) 11 else 12)
                }
                if (showIcon) symbol(bitmap(72, 72) {
                    if (w.sky == Sky.Snow || w.snowNext) drawSkyGlyph(Sky.Snow, w.isDay)
                    else drawWidgetUmbrella(urgent = title == c.getString(R.string.take_brolly))
                })
                val rain = w.readings.firstOrNull { it.kind == "rain" }
                val measured = w.active("rain", now) && w.rainMmH >= .1 && rain?.modelled == false
                val source = when {
                    measured -> rain?.source ?: c.getString(R.string.sky_word_rain)
                    w.hasFreshNowcast(now) -> "NEA"
                    else -> "Open-Meteo"
                }
                stamp(source,
                    if (measured && rain != null) rain.observedAtMs else w.fetchedAtMs, top = true)
            }
            Kind.Air -> {
                val air = w.air
                if (air == null) label(R.id.primary, c.getString(R.string.air_missing), 14)
                else {
                    val psi = air.scale == "PSI"
                    val unit = if (psi) c.getString(R.string.psi_short) else air.scale
                    val value = android.text.SpannableString("${air.value} $unit")
                    value.setSpan(android.text.style.RelativeSizeSpan(if (psi) .36f else .52f),
                        air.value.toString().length + 1, value.length, 0)
                    val sp = when {
                        room < 120 || width / scale < 122 -> 20
                        air.value >= 100 -> 26
                        psi -> 33
                        else -> 38
                    }
                    label(R.id.primary, value, sp)
                    if (room >= 131) {
                        setImageViewBitmap(R.id.air_scale, airScale(air))
                        setViewVisibility(R.id.air_scale, View.VISIBLE)
                    }
                    label(R.id.condition, airLabel(c, air.band()).replaceFirstChar { it.uppercase() })
                    setInt(R.id.condition, "setMaxLines", 2)
                    val region = w.readings.firstOrNull {
                        it.kind == "air" && it.unit == "PSI" && it.observedAtMs == air.observedAtMs
                    }?.station
                    if (psi && room >= 145 && region != null && fits(region, 11, width - 30)) {
                        label(R.id.advice_detail, region, 11)
                    }
                    stamp(air.source, air.observedAtMs)
                }
            }
            Kind.Regional -> {
                val periods = w.regionalPeriods(now).take(3)
                if (periods.isEmpty()) {
                    label(R.id.primary, c.getString(R.string.regional_unavailable), 14)
                    setInt(R.id.primary, "setMaxLines", 2)
                } else {
                    val gap = if (room >= 146) (8 * density).toInt() else (4 * density).toInt()
                    setViewPadding(R.id.forecast, 0, gap, 0, 0)
                    val sg = ZoneId.of("Asia/Singapore")
                    val today = Instant.ofEpochMilli(now).atZone(sg).toLocalDate()
                    val spansDays = Instant.ofEpochMilli(periods.last().startMs).atZone(sg).toLocalDate() > today
                    periods.forEach { period ->
                        addView(R.id.forecast, regionalCell(period, (width - 32) / periods.size, room, spansDays))
                    }
                }
                stamp(c.getString(R.string.nea_forecast), w.fetchedAtMs, top = true)
            }
            Kind.Hourly -> {
                val hours = w.futureHours(now).take(count)
                hours.forEach { column(format(it.timeMs, "HH:mm"), it.sky, it.isDay, it.tempC, chance = it.rainChance) }
                if (hours.isEmpty()) label(R.id.primary, c.getString(R.string.forecast_missing), 14)
                stamp("Open-Meteo", w.fetchedAtMs)
            }
            Kind.Daily -> stamp(if (w.neaDays) "NEA" else "Open-Meteo", w.fetchedAtMs)
        }
        if (kind == Kind.Daily || kind == Kind.Outlook) {
            val days = w.days.filter { day ->
                val off = ZoneOffset.ofTotalSeconds(day.offsetS)
                Instant.ofEpochMilli(day.dayStartMs).atOffset(off).toLocalDate() >
                    Instant.ofEpochMilli(now).atOffset(off).toLocalDate()
            }.take(count)
            val min = days.minOfOrNull { it.lowC } ?: 0.0
            val max = days.maxOfOrNull { it.highC } ?: 0.0
            val showRanges = when (kind) {
                Kind.Outlook -> room >= 228
                else -> room >= 136
            }
            days.forEach {
                val title = DateTimeFormatter.ofPattern("EEE").format(
                    Instant.ofEpochMilli(it.dayStartMs).atOffset(ZoneOffset.ofTotalSeconds(it.offsetS)))
                val range = if (showRanges) {
                    val trackWidth = ((width - 32) / days.size - 8).coerceAtLeast(12)
                    bitmap(trackWidth * 3, 12) { drawTemperatureTrack(it, min, max) }
                } else null
                column(title, it.sky, true, it.highC, it.lowC, range = range)
            }
            if (days.isEmpty()) label(R.id.condition, c.getString(R.string.forecast_missing))
        }
    }

    private fun regionalCell(period: OutlookPeriod, cellWidth: Int, room: Float, spansDays: Boolean): RemoteViews {
        val zone = ZoneId.of("Asia/Singapore")
        val start = Instant.ofEpochMilli(period.startMs).atZone(zone)
        val end = Instant.ofEpochMilli(period.endMs).atZone(zone)
        val active = now in period.startMs until period.endMs
        val clock = DateTimeFormatter.ofPattern("HH:mm")
        val timing = clock.format(start) + "–" + clock.format(end)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val tomorrow = start.toLocalDate() > today
        val name = c.getString(uk.sume.brolly.ui.shortPeriod(period.label(now)))
        val title = when {
            tomorrow -> DateTimeFormatter.ofPattern("EEE").format(start) + " " + name.lowercase()
            start.toLocalDate() < today -> c.getString(R.string.outlook_overnight)
            else -> name.replaceFirstChar { it.uppercase() }
        }
        val condition = period.text.substringBefore(" (").lowercase().replaceFirstChar { it.uppercase() }
        val compact = cellWidth / scale < 83 || room < 134
        val density = c.resources.displayMetrics.density
        val space = ((if (room >= 146) 3 else 1) * density).toInt()
        val titleSize = when {
            compact && spansDays -> 10
            compact -> 11
            spansDays -> 12
            else -> 13
        }
        return RemoteViews(c.packageName, R.layout.widget_period).apply {
            label(R.id.period_name, title, titleSize)
            label(R.id.period_time, timing, if (compact) 9 else 10)
            setViewPadding(R.id.period_time, 0, space, 0, space)
            setViewPadding(R.id.period_weather, 0, space / 2, 0, 0)
            label(R.id.period_weather, condition, if (compact) 11 else 12)
            setTextColor(R.id.period_weather, (if (active) OnScene else Soft).toArgb())
            if (active) setInt(R.id.period, "setBackgroundResource", R.drawable.regional_active)
            Singapore.skyFromForecast(period.text)?.let { sky ->
                setImageViewBitmap(R.id.period_icon, bitmap(80, 80) { drawSkyGlyph(sky, period.daylight(now)) })
            }
            setContentDescription(R.id.period, c.getString(
                if (active) R.string.current_period_description else R.string.period_description, title, timing, condition))
        }
    }

    private fun DrawScope.drawWidgetUmbrella(urgent: Boolean) {
        val tint = if (urgent) Coral else OnScene
        val stroke = Stroke(5f, cap = StrokeCap.Round)
        drawArc(tint, 180f, 180f, false, Offset(6f, 12f), Size(60f, 52f), style = stroke)
        drawLine(tint, Offset(6f, 38f), Offset(66f, 38f), 5f, StrokeCap.Round)
        drawLine(tint, Offset(36f, 38f), Offset(36f, 58f), 5f)
        drawArc(tint, 0f, 180f, false, Offset(20f, 50f), Size(16f, 16f), style = stroke)
    }
}
