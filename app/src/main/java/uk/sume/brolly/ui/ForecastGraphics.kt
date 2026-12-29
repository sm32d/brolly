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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import uk.sume.brolly.R
import uk.sume.brolly.data.PlaceWeather
import uk.sume.brolly.data.SunTimes
import java.time.LocalDate

private val DaylightAccent = Coral

@Composable
internal fun Daylight(weather: PlaceWeather, sun: SunTimes, now: Long, showSource: Boolean = false) {
    val rise = sun.riseMs
    val set = sun.setMs
    val regular = rise != null && set != null && rise < set
    val daytime = regular && now in rise until set
    val next = when {
        !regular -> null
        daytime -> set
        now < rise -> rise
        else -> {
            val tomorrow = LocalDate.parse(sun.date).plusDays(1).toString()
            weather.sunTimes.firstOrNull { it.date == tomorrow }?.riseMs
        }
    }
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 32.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.daylight_title), Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleLarge, color = OnScene)
            if (showSource) Text(stringResource(R.string.about_openmeteo_name), style = MaterialTheme.typography.labelMedium, color = Soft)
        }
        if (regular) {
            val fraction = ((now - rise).toFloat() / (set - rise)).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                SunPath(fraction, daytime)
                if (next != null && next > now) {
                    val minutes = ((next - now + 59999) / 60000).toInt()
                    val duration = if (minutes < 60) stringResource(R.string.interval_min, minutes)
                        else stringResource(R.string.daylight_duration, minutes / 60, minutes % 60)
                    Text(stringResource(if (daytime) R.string.daylight_left else R.string.until_sunrise, duration),
                        Modifier.align(Alignment.BottomCenter).padding(horizontal = 36.dp)
                            .padding(top = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.25f) 90.dp else 45.dp, bottom = 3.dp),
                        style = MaterialTheme.typography.labelMedium, color = Soft,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            listOf(rise, set).forEachIndexed { index, event ->
                if (event != null) Column(Modifier.weight(1f).semantics(mergeDescendants = true) {},
                    horizontalAlignment = if (index == 0) Alignment.Start else Alignment.End) {
                    Text(stringResource(if (index == 0) R.string.sunrise else R.string.sunset),
                        style = MaterialTheme.typography.labelMedium, color = Soft)
                    Text(clock(ctx, weather.zone, event), style = MaterialTheme.typography.titleLarge, color = OnScene)
                }
            }
        }
    }
}

@Composable
private fun SunPath(progress: Float, daytime: Boolean) {
    Canvas(Modifier.fillMaxWidth().height(88.dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val edge = 14.dp.toPx()
        val baseline = size.height - edge
        val w = size.width - 2 * edge
        val h = baseline - 16.dp.toPx()
        val path = Path().apply {
            moveTo(edge, baseline)
            quadraticTo(center.x, baseline - 2 * h, size.width - edge, baseline)
        }
        val stroke = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
        drawPath(path, OnScene.copy(alpha = .23f), style = stroke)
        val x = edge + progress * w
        if (daytime) clipRect(left = x) { drawPath(path, DaylightAccent, style = stroke) }
        for (i in 0..1) {
            val p = Offset(edge + i * w, baseline)
            val tint = Soft
            if (daytime && kotlin.math.abs(p.x - x) < edge * 2.6f) continue
            drawCircle(Color.Transparent, edge * .92f, p, blendMode = BlendMode.Clear)
            val r = 6.dp.toPx()
            drawArc(tint, 180f, 180f, true, p - Offset(r, r), androidx.compose.ui.geometry.Size(2*r, 2*r))
            drawLine(tint, p - Offset(1.6f*r, 0f), p + Offset(1.6f*r, 0f), 1.6.dp.toPx(), StrokeCap.Round)
            val tip = p - Offset(0f, if (i == 0) 2.25f*r else 1.35f*r)
            val dy = if (i == 0) 1f else -1f
            for (sign in -1..1) drawLine(tint, tip, tip + Offset(sign * .46f*r, dy * r * if (sign == 0) .9f else .44f),
                1.6.dp.toPx(), StrokeCap.Round)
        }
        val t = if (daytime) progress else .5f
        val point = Offset(edge + t*w, baseline - 4*h*t*(1-t))
        drawCircle(Color.Transparent, edge + 2.dp.toPx(), point, blendMode = BlendMode.Clear)
        if (daytime) {
            drawCircle(DaylightAccent, 7.dp.toPx(), point)
            repeat(8) { rotate(it * 45f, point) {
                drawLine(DaylightAccent, point - Offset(0f, 10.dp.toPx()), point - Offset(0f, 13.dp.toPx()),
                    2.dp.toPx(), StrokeCap.Round)
            } }
        } else {
            drawCircle(OnSceneSoft, 10.dp.toPx(), point)
            drawCircle(Color.Transparent, 9.dp.toPx(), point + Offset(4.dp.toPx(), -4.dp.toPx()), blendMode = BlendMode.Clear)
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
