package uk.sume.brolly.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import uk.sume.brolly.data.Freshness
import uk.sume.brolly.data.Sky
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class Glyph { Plus, Places, Readings, Share, Close, Search, ChevronUp, ChevronRight, Grip, Pin, Umbrella, Offline }

/** One stroke weight, round caps, drawn not imported: every icon in Brolly is authored here. */
@Composable
fun GlyphIcon(glyph: Glyph, color: Color, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension
        val st = Stroke(width = s * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun o(x: Float, y: Float) = Offset(x * s, y * s)
        when (glyph) {
            Glyph.Offline -> {
                // Broken Wi-Fi arcs leave room for the diagonal slash.
                fun arc(radius: Float, start: Float, sweep: Float) {
                    drawArc(color, start, sweep, false, o(.5f - radius, .83f - radius),
                        androidx.compose.ui.geometry.Size(2 * radius * s, 2 * radius * s), style = st)
                }
                arc(.62f, 229f, 10f)
                arc(.62f, 259f, 52f)
                arc(.40f, 231f, 30f)
                arc(.40f, 294f, 15f)
                drawCircle(color, s * .065f, o(.5f, .81f))
                drawLine(color, o(.12f, .12f), o(.88f, .88f), st.width, StrokeCap.Round)
            }
            Glyph.Plus -> {
                drawLine(color, o(0.5f, 0.2f), o(0.5f, 0.8f), st.width, StrokeCap.Round)
                drawLine(color, o(0.2f, 0.5f), o(0.8f, 0.5f), st.width, StrokeCap.Round)
            }
            Glyph.Places -> {
                // a list of places: three rows, each a marker and a line
                for (y in listOf(0.27f, 0.5f, 0.73f)) {
                    drawCircle(color, st.width * 0.62f, o(0.22f, y))
                    drawLine(color, o(0.4f, y), o(0.8f, y), st.width, StrokeCap.Round)
                }
            }
            Glyph.Readings -> {
                // three station ticks of different heights on a baseline
                drawLine(color, o(0.2f, 0.8f), o(0.8f, 0.8f), st.width, StrokeCap.Round)
                drawLine(color, o(0.28f, 0.68f), o(0.28f, 0.34f), st.width, StrokeCap.Round)
                drawLine(color, o(0.5f, 0.68f), o(0.5f, 0.2f), st.width, StrokeCap.Round)
                drawLine(color, o(0.72f, 0.68f), o(0.72f, 0.48f), st.width, StrokeCap.Round)
            }
            Glyph.Share -> {
                val p = Path().apply {
                    moveTo(s * 0.5f, s * 0.64f); lineTo(s * 0.5f, s * 0.16f)
                    moveTo(s * 0.32f, s * 0.33f); lineTo(s * 0.5f, s * 0.15f); lineTo(s * 0.68f, s * 0.33f)
                    moveTo(s * 0.24f, s * 0.5f); lineTo(s * 0.24f, s * 0.82f); lineTo(s * 0.76f, s * 0.82f); lineTo(s * 0.76f, s * 0.5f)
                }
                drawPath(p, color, style = st)
            }
            Glyph.Close -> {
                drawLine(color, o(0.26f, 0.26f), o(0.74f, 0.74f), st.width, StrokeCap.Round)
                drawLine(color, o(0.74f, 0.26f), o(0.26f, 0.74f), st.width, StrokeCap.Round)
            }
            Glyph.ChevronUp -> {
                drawLine(color, o(0.24f, 0.62f), o(0.5f, 0.36f), st.width, StrokeCap.Round)
                drawLine(color, o(0.5f, 0.36f), o(0.76f, 0.62f), st.width, StrokeCap.Round)
            }
            Glyph.ChevronRight -> {
                drawLine(color, o(0.38f, 0.24f), o(0.64f, 0.5f), st.width, StrokeCap.Round)
                drawLine(color, o(0.64f, 0.5f), o(0.38f, 0.76f), st.width, StrokeCap.Round)
            }
            Glyph.Grip -> {
                // two columns of three dots: the universal "drag me"
                for (x in listOf(0.38f, 0.62f)) for (y in listOf(0.28f, 0.5f, 0.72f)) drawCircle(color, st.width * 0.6f, o(x, y))
            }
            Glyph.Search -> {
                drawCircle(color, s * 0.26f, o(0.44f, 0.44f), style = st)
                drawLine(color, o(0.64f, 0.64f), o(0.8f, 0.8f), st.width, StrokeCap.Round)
            }
            Glyph.Umbrella -> {
                drawArc(color, 180f, 180f, false, o(.07f, .16f), Size(.86f * s, .74f * s), style = st)
                drawLine(color, o(.07f, .53f), o(.93f, .53f), st.width, StrokeCap.Round)
                drawLine(color, o(.5f, .07f), o(.5f, .16f), st.width, StrokeCap.Round)
                drawLine(color, o(.5f, .53f), o(.5f, .81f), st.width)
                drawArc(color, 0f, 180f, false, o(.28f, .70f), Size(.22f * s, .22f * s), style = st)
            }
            Glyph.Pin -> {
                val pin = Path().apply {
                    moveTo(0.5f * s, 0.88f * s)
                    cubicTo(0.5f * s, 0.88f * s, 0.22f * s, 0.62f * s, 0.22f * s, 0.4f * s)
                    cubicTo(0.22f * s, 0.24f * s, 0.35f * s, 0.12f * s, 0.5f * s, 0.12f * s)
                    cubicTo(0.65f * s, 0.12f * s, 0.78f * s, 0.24f * s, 0.78f * s, 0.4f * s)
                    cubicTo(0.78f * s, 0.62f * s, 0.5f * s, 0.88f * s, 0.5f * s, 0.88f * s)
                    close()
                }
                drawPath(pin, color, style = st)
                drawCircle(color, s * 0.09f, o(0.5f, 0.4f), style = st)
            }
        }
    }
}

/** Freshness as line form: solid = measured, dashed = modelled, half height = stale. Never colour alone. */
@Composable
fun FreshnessLine(freshness: Freshness, color: Color, modifier: Modifier = Modifier, height: Dp = 22.dp) {
    Canvas(modifier.size(width = 6.dp, height = height)) {
        val x = size.width / 2
        val w = 2.2.dp.toPx()
        when (freshness) {
            Freshness.Live -> drawLine(color, Offset(x, 0f), Offset(x, size.height), w, StrokeCap.Round)
            // Delayed keeps the solid form but turns amber, so a stale station is scannable;
            // the age beside it still says how late, so colour never carries it alone.
            Freshness.Delayed -> drawLine(Color(0xFFFFB84D), Offset(x, 0f), Offset(x, size.height), w, StrokeCap.Round)
            Freshness.Model -> drawLine(
                color, Offset(x, 0f), Offset(x, size.height), w, StrokeCap.Butt,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx())),
            )
            Freshness.Stale -> drawLine(color, Offset(x, size.height * 0.25f), Offset(x, size.height * 0.75f), w, StrokeCap.Round)
        }
    }
}

/** Small weather pictograms for the hourly strip, drawn to match the scene's shapes. */
@Composable
fun SkyGlyph(sky: Sky, isDay: Boolean, modifier: Modifier = Modifier, size: Dp = 34.dp) {
    Canvas(modifier.size(size)) { drawSkyGlyph(sky, isDay) }
}

internal fun DrawScope.drawSkyGlyph(sky: Sky, isDay: Boolean) {
    val s = this.size.minDimension
    val sun = Color(0xFFFFD257)
    val cloud = Color(0xFFE9EEF8)
    val dark = Color(0xFFAAB6CC)
    fun cloudAt(cx: Float, cy: Float, k: Float, c: Color) {
        drawCircle(c, s * 0.17f * k, Offset(cx - s * 0.12f * k, cy))
        drawCircle(c, s * 0.22f * k, Offset(cx + s * 0.06f * k, cy - s * 0.06f * k))
        drawRoundRect(c, Offset(cx - s * 0.3f * k, cy - s * 0.04f * k), Size(s * 0.6f * k, s * 0.2f * k), androidx.compose.ui.geometry.CornerRadius(s * 0.1f * k))
    }
    fun sunAt(cx: Float, cy: Float, r: Float) {
        if (isDay) {
            for (i in 0 until 8) {
                val a = i * PI.toFloat() / 4f
                drawLine(sun, Offset(cx + cos(a) * r * 1.35f, cy + sin(a) * r * 1.35f), Offset(cx + cos(a) * r * 1.75f, cy + sin(a) * r * 1.75f), s * 0.05f, StrokeCap.Round)
            }
            drawCircle(sun, r, Offset(cx, cy))
        } else {
            drawCircle(Color(0xFFF1EFE3), r, Offset(cx, cy))
            drawCircle(Color(0xFF121833), r * 0.8f, Offset(cx + r * 0.5f, cy - r * 0.3f))
        }
    }
    when (sky) {
        Sky.Clear -> sunAt(s * 0.5f, s * 0.5f, s * 0.2f)
        Sky.PartlyCloudy -> { sunAt(s * 0.38f, s * 0.38f, s * 0.15f); cloudAt(s * 0.56f, s * 0.6f, 1f, cloud) }
        Sky.Overcast -> { cloudAt(s * 0.4f, s * 0.42f, 0.8f, dark); cloudAt(s * 0.56f, s * 0.58f, 1f, cloud) }
        Sky.Haze -> { sunAt(s * 0.5f, s * 0.4f, s * 0.14f); for (i in 0 until 3) drawLine(Color(0xFFD9B77A), Offset(s * 0.2f, s * (0.64f + i * 0.1f)), Offset(s * 0.8f, s * (0.64f + i * 0.1f)), s * 0.05f, StrokeCap.Round) }
        Sky.Drizzle, Sky.Rain -> {
            cloudAt(s * 0.5f, s * 0.38f, 1f, cloud)
            val n = if (sky == Sky.Rain) 3 else 2
            for (i in 0 until n) {
                val x = s * (0.34f + i * 0.16f)
                drawLine(Color(0xFF7FB6FF), Offset(x, s * 0.62f), Offset(x - s * 0.05f, s * 0.82f), s * 0.05f, StrokeCap.Round)
            }
        }
        Sky.Thunder -> {
            cloudAt(s * 0.5f, s * 0.36f, 1f, dark)
            val p = Path().apply { moveTo(s * 0.54f, s * 0.54f); lineTo(s * 0.42f, s * 0.7f); lineTo(s * 0.52f, s * 0.7f); lineTo(s * 0.44f, s * 0.88f) }
            drawPath(p, Color(0xFFFFE95C), style = Stroke(s * 0.06f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        Sky.Snow -> {
            cloudAt(s * 0.5f, s * 0.38f, 1f, cloud)
            for (i in 0 until 3) drawCircle(Color.White, s * 0.04f, Offset(s * (0.34f + i * 0.16f), s * 0.74f + (i % 2) * s * 0.08f))
        }
    }
}
