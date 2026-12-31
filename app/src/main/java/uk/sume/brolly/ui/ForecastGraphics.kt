package uk.sume.brolly.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import uk.sume.brolly.R
import uk.sume.brolly.data.PlaceWeather
import uk.sume.brolly.data.SunTimes
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max

private val DaylightAccent = Coral
private val NightCurve = Color(0xFFAABEEB)
private val NightSunStroke = Color(0xFF9EB0DE)

internal data class SolarWindow(
    val dayStartMs: Long,
    val dayEndMs: Long,
    val riseFraction: Double,
    val setFraction: Double,
    val nowFraction: Double,
    val daytime: Boolean,
)

internal fun solarWindow(sun: SunTimes, zoneId: ZoneId, nowMs: Long): SolarWindow? {
    val rise = sun.riseMs ?: return null
    val set = sun.setMs ?: return null
    if (rise >= set) return null
    val day = runCatching { LocalDate.parse(sun.date) }.getOrNull() ?: return null
    val dayStart = day.atStartOfDay(zoneId).toInstant().toEpochMilli()
    val dayEnd = day.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
    val span = (dayEnd - dayStart).toDouble()
    if (span <= 0.0) return null
    return SolarWindow(
        dayStartMs = dayStart,
        dayEndMs = dayEnd,
        riseFraction = ((rise - dayStart) / span).coerceIn(0.0, 1.0),
        setFraction = ((set - dayStart) / span).coerceIn(0.0, 1.0),
        nowFraction = ((nowMs - dayStart) / span).coerceIn(0.0, 1.0),
        daytime = nowMs in rise until set,
    )
}

/**
 * Smooth cosine elevation curve in [-1, 1] that crosses zero at [riseFraction] and [setFraction]
 * and stays positive strictly during daylight for any latitude and day length.
 */
internal fun solarElevation(t: Double, riseFraction: Double, setFraction: Double): Double {
    val daySpan = (setFraction - riseFraction).coerceIn(0.0, 1.0)
    val noon = (riseFraction + setFraction) / 2.0
    val c = cos(PI * daySpan)
    val raw = cos(2.0 * PI * (t - noon)) - c
    val norm = max(1.0 - c, 1.0 + c).coerceAtLeast(0.001)
    return (raw / norm).coerceIn(-1.0, 1.0)
}

internal fun nextSolarEventMs(weather: PlaceWeather, sun: SunTimes, nowMs: Long): Long? {
    val rise = sun.riseMs ?: return null
    val set = sun.setMs ?: return null
    if (rise >= set) return null
    return when {
        nowMs in rise until set -> set
        nowMs < rise -> rise
        else -> {
            val tomorrow = runCatching { LocalDate.parse(sun.date).plusDays(1).toString() }.getOrNull() ?: return null
            weather.sunTimes.firstOrNull { it.date == tomorrow }?.riseMs
        }
    }
}

@Composable
internal fun Daylight(weather: PlaceWeather, sun: SunTimes, now: Long, showSource: Boolean = false) {
    val rise = sun.riseMs
    val set = sun.setMs
    val regular = rise != null && set != null && rise < set
    val zoneId = runCatching { weather.zone?.let { ZoneId.of(it) } }.getOrNull()
    val window = if (regular && zoneId != null) solarWindow(sun, zoneId, now) else null
    val daytime = window?.daytime ?: (regular && now in rise until set)
    val next = if (regular) nextSolarEventMs(weather, sun, now) else null
    val ctx = LocalContext.current
    val largeFont = LocalDensity.current.fontScale > 1.25f

    val totalLabel = if (regular) {
        val totalMin = ((set - rise + 30_000L) / 60_000L).toInt().coerceAtLeast(0)
        if (totalMin < 60) stringResource(R.string.interval_min, totalMin)
        else stringResource(R.string.daylight_duration, totalMin / 60, totalMin % 60)
    } else null
    val sourceLabel = if (showSource) stringResource(R.string.about_openmeteo_name) else null
    val meta = when {
        totalLabel != null && sourceLabel != null -> stringResource(R.string.daylight_meta_with_source, totalLabel, sourceLabel)
        sourceLabel != null -> sourceLabel
        else -> totalLabel
    }

    val countdown = if (next != null && next > now) {
        val minutes = ((next - now + 59_999L) / 60_000L).toInt()
        val duration = if (minutes < 60) stringResource(R.string.interval_min, minutes)
            else stringResource(R.string.daylight_duration, minutes / 60, minutes % 60)
        stringResource(if (daytime) R.string.daylight_left else R.string.until_sunrise, duration)
    } else null

    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 32.dp)) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            maxItemsInEachRow = if (largeFont) 1 else 2,
        ) {
            Text(
                stringResource(R.string.daylight_title),
                Modifier.padding(end = 12.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                color = OnScene,
            )
            if (meta != null) {
                Text(meta, Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.labelMedium, color = Soft)
            }
        }
        if (window != null) {
            val sunDesc = stringResource(if (daytime) R.string.daylight_sun_above else R.string.daylight_sun_below)
            Box(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                SunHorizonWave(window, sunDesc)
                if (!largeFont) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 0.dp).padding(top = 30.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("00:00", style = MaterialTheme.typography.labelMedium, color = Soft.copy(alpha = 0.62f))
                        Text("24:00", style = MaterialTheme.typography.labelMedium, color = Soft.copy(alpha = 0.62f))
                    }
                }
            }
        }
        if (countdown != null) {
            Text(
                countdown,
                Modifier.fillMaxWidth().padding(top = 6.dp),
                style = MaterialTheme.typography.labelMedium,
                color = Soft,
                textAlign = TextAlign.Center,
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            if (rise != null) {
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.Start) {
                    Text(stringResource(R.string.sunrise), style = MaterialTheme.typography.labelMedium, color = Soft)
                    Text(clock(ctx, weather.zone, rise), style = MaterialTheme.typography.titleLarge, color = OnScene)
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (set != null) {
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.End) {
                    Text(stringResource(R.string.sunset), style = MaterialTheme.typography.labelMedium, color = Soft)
                    Text(clock(ctx, weather.zone, set), style = MaterialTheme.typography.titleLarge, color = OnScene)
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SunHorizonWave(window: SolarWindow, description: String) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(98.dp)
            .semantics { contentDescription = description }
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                // Follow the time labels and event columns in reading order.
                scaleX = if (rtl) -1f else 1f
            },
    ) {
        val edge = 10.dp.toPx()
        val w = size.width - 2f * edge
        val horizonY = size.height * 0.52f
        val amp = horizonY - 14.dp.toPx()
        val steps = 96

        fun xOf(t: Double) = edge + (t * w).toFloat()
        fun yOf(t: Double) = horizonY - (solarElevation(t, window.riseFraction, window.setFraction) * amp).toFloat()

        val curve = Path().apply {
            for (i in 0..steps) {
                val t = i.toDouble() / steps
                val x = xOf(t)
                val y = yOf(t)
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        val fillPath = Path().apply {
            addPath(curve)
            lineTo(xOf(1.0), horizonY)
            lineTo(xOf(0.0), horizonY)
            close()
        }

        // Subtle shaded dome above the horizon so day vs night is immediately clear.
        clipRect(top = 0f, bottom = horizonY) {
            drawPath(
                fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        DaylightAccent.copy(alpha = if (window.daytime) 0.26f else 0.11f),
                        DaylightAccent.copy(alpha = 0.01f),
                    ),
                    startY = horizonY - amp,
                    endY = horizonY,
                ),
            )
        }

        // Horizon baseline.
        drawLine(
            color = OnScene.copy(alpha = 0.22f),
            start = Offset(edge - 4.dp.toPx(), horizonY),
            end = Offset(size.width - edge + 4.dp.toPx(), horizonY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())),
        )

        // Below-horizon night curve.
        clipRect(top = horizonY, bottom = size.height) {
            drawPath(curve, NightCurve.copy(alpha = 0.30f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }

        // Above-horizon daylight curve (muted when passed or at night).
        clipRect(top = 0f, bottom = horizonY) {
            drawPath(
                curve,
                color = if (window.daytime) OnScene.copy(alpha = 0.24f) else DaylightAccent.copy(alpha = 0.35f),
                style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round),
            )
            if (window.daytime) {
                clipRect(left = xOf(window.nowFraction), right = size.width) {
                    drawPath(curve, DaylightAccent, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                }
            }
        }

        // Sunrise / sunset horizon crossing rings.
        val crossOuter = 4.dp.toPx()
        val crossStroke = 1.8.dp.toPx()
        for (f in listOf(window.riseFraction, window.setFraction)) {
            val p = Offset(xOf(f), horizonY)
            drawCircle(Color.Transparent, crossOuter + 1.dp.toPx(), p, blendMode = BlendMode.Clear)
            drawCircle(DaylightAccent, crossOuter, p, style = Stroke(crossStroke))
        }

        // Current sun marker drop guide to horizon.
        val sunPos = Offset(xOf(window.nowFraction), yOf(window.nowFraction))
        drawLine(
            color = if (window.daytime) DaylightAccent.copy(alpha = 0.45f) else NightSunStroke.copy(alpha = 0.40f),
            start = sunPos,
            end = Offset(sunPos.x, horizonY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 2.dp.toPx())),
        )

        // Sun marker: solid glowing coral sun above the horizon, muted hollow sun below at night.
        val r = 6.dp.toPx()
        if (window.daytime) {
            drawCircle(Color.Transparent, r + 3.dp.toPx(), sunPos, blendMode = BlendMode.Clear)
            drawCircle(DaylightAccent.copy(alpha = 0.16f), r + 7.dp.toPx(), sunPos)
            drawCircle(DaylightAccent, r, sunPos)
            repeat(8) {
                rotate(it * 45f, sunPos) {
                    drawLine(
                        DaylightAccent,
                        sunPos - Offset(0f, r + 2.4.dp.toPx()),
                        sunPos - Offset(0f, r + 5.dp.toPx()),
                        1.7.dp.toPx(),
                        StrokeCap.Round,
                    )
                }
            }
        } else {
            drawCircle(Color.Transparent, r + 2.5.dp.toPx(), sunPos, blendMode = BlendMode.Clear)
            drawCircle(NightSunStroke.copy(alpha = 0.16f), r + 2.dp.toPx(), sunPos)
            drawCircle(NightSunStroke, r - 0.5.dp.toPx(), sunPos, style = Stroke(1.8.dp.toPx()))
            drawCircle(NightSunStroke.copy(alpha = 0.85f), 2.dp.toPx(), sunPos)
        }
    }
}

@Composable
internal fun WindCompass(from: Int) {
    Canvas(Modifier.size(20.dp)) {
        val tint = Soft
        val u = size.width / 24f
        drawCircle(tint, 10.8f * u, style = Stroke(1.5f * u))
        repeat(4) { i ->
            rotate(i * 90f) {
                drawLine(tint, Offset(12*u, 1.2f*u), Offset(12*u, 3.1f*u), 1.5f*u, StrokeCap.Round)
            }
        }
        // The needle follows the airflow. The text names its origin.
        rotate(from.toFloat()) {
            drawPath(Path().apply {
                moveTo(12*u, 19*u)
                lineTo(7.6f*u, 6.5f*u)
                lineTo(12*u, 9*u)
                lineTo(16.4f*u, 6.5f*u)
                close()
            }, tint)
        }
    }
}
