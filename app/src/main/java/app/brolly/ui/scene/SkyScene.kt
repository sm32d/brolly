package app.brolly.ui.scene

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import app.brolly.data.Sky
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private val Night = Color(0xFF0B1230)
class SkyPalette(val top: Color, val mid: Color, val bottom: Color, val cloud: Color, val cloudShade: Color, val ground: Color, val ground2: Color)

fun palette(sky: Sky, day: Boolean): SkyPalette {
    val d = when (sky) {
        Sky.Clear -> SkyPalette(Color(0xFF2B6AD0), Color(0xFF6BA6E8), Color(0xFFF3C58C), Color(0xFFFFFFFF), Color(0xFFDCE8F6), Color(0xFF2A2640), Color(0xFF3A3556))
        Sky.PartlyCloudy -> SkyPalette(Color(0xFF3D72C2), Color(0xFF7FA9D8), Color(0xFFE9C9A0), Color(0xFFFFFFFF), Color(0xFFD3DEEA), Color(0xFF2A2640), Color(0xFF3A3556))
        Sky.Overcast -> SkyPalette(Color(0xFF5E6D86), Color(0xFF8795AA), Color(0xFFC3CAD3), Color(0xFFDDE3EA), Color(0xFFB2BCC9), Color(0xFF2B2A3C), Color(0xFF3B3A50))
        Sky.Drizzle -> SkyPalette(Color(0xFF4B5C78), Color(0xFF6E809A), Color(0xFFAAB6C5), Color(0xFFC3CCD8), Color(0xFF98A5B6), Color(0xFF27283A), Color(0xFF383A50))
        Sky.Rain -> SkyPalette(Color(0xFF34435E), Color(0xFF506580), Color(0xFF8496AB), Color(0xFF9AA8BA), Color(0xFF6F7F95), Color(0xFF212337), Color(0xFF313650))
        Sky.Thunder -> SkyPalette(Color(0xFF1B2745), Color(0xFF2E4673), Color(0xFF4A628F), Color(0xFF4B5873), Color(0xFF343F58), Color(0xFF14172A), Color(0xFF232844))
        Sky.Haze -> SkyPalette(Color(0xFF9C8660), Color(0xFFC9B185), Color(0xFFE8D5AF), Color(0xFFEBDDC2), Color(0xFFCDBA97), Color(0xFF3A3144), Color(0xFF4B4154))
        Sky.Snow -> SkyPalette(Color(0xFF8499B6), Color(0xFFB2C2D6), Color(0xFFE4EBF3), Color(0xFFF5F8FB), Color(0xFFD3DDE8), Color(0xFF2C3046), Color(0xFF3C4160))
    }
    if (day) return d
    return when (sky) {
        Sky.Clear, Sky.PartlyCloudy -> SkyPalette(Color(0xFF080E2A), Color(0xFF16245A), Color(0xFF354583), Color(0xFF39477A), Color(0xFF263262), Color(0xFF0E1128), Color(0xFF191D3C))
        else -> SkyPalette(
            lerp(d.top, Night, 0.62f), lerp(d.mid, Night, 0.62f), lerp(d.bottom, Night, 0.55f),
            lerp(d.cloud, Night, 0.62f), lerp(d.cloudShade, Night, 0.62f), lerp(d.ground, Night, 0.4f), lerp(d.ground2, Night, 0.3f),
        )
    }
}

@Composable
fun rememberReducedMotion(): Boolean {
    val ctx = LocalContext.current
    return remember {
        runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
}

/**
 * The hero of Brolly: a layered, animated sky for one place.
 * `shift` is the pager offset (-1..1) used for parallax, so scrolling between places moves layers at different speeds.
 */
@Composable
fun SkyScene(
    sky: Sky,
    isDay: Boolean,
    rainMmH: Double,
    windKmh: Double,
    hazeLevel: Float,
    shift: Float,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val target = palette(sky, isDay)
    val spec = tween<Color>(900)
    val top by animateColorAsState(target.top, spec, label = "top")
    val mid by animateColorAsState(target.mid, spec, label = "mid")
    val bottom by animateColorAsState(target.bottom, spec, label = "bottom")
    val cloud by animateColorAsState(target.cloud, spec, label = "cloud")
    val shade by animateColorAsState(target.cloudShade, spec, label = "shade")
    val ground by animateColorAsState(target.ground, spec, label = "ground")
    val ground2 by animateColorAsState(target.ground2, spec, label = "ground2")

    val reduced = rememberReducedMotion()
    val time = remember { mutableFloatStateOf(4.2f) }
    LaunchedEffect(active, reduced) {
        if (!active || reduced) return@LaunchedEffect
        val base = time.floatValue
        val start = androidx.compose.runtime.withFrameNanos { it }
        while (true) {
            androidx.compose.runtime.withFrameNanos { n -> time.floatValue = base + (n - start) / 1_000_000_000f }
        }
    }

    Canvas(modifier.clipToBounds()) {
        val t = time.floatValue
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(top, mid, bottom), 0f, h * 0.78f))

        if (!isDay && sky != Sky.Rain && sky != Sky.Thunder) drawStars(t, shift)
        if (sky == Sky.Clear || sky == Sky.PartlyCloudy || sky == Sky.Haze) {
            if (isDay) drawSun(t, shift, sky, hazeLevel) else drawMoon(shift)
        }

        val cloudCount = when (sky) {
            Sky.Clear -> 2; Sky.PartlyCloudy -> 5; Sky.Haze -> 3; Sky.Overcast -> 8
            Sky.Drizzle -> 8; Sky.Rain -> 9; Sky.Thunder -> 9; Sky.Snow -> 8
        }
        drawClouds(t, shift, cloudCount, windKmh.toFloat(), cloud, shade, dense = sky in listOf(Sky.Rain, Sky.Thunder, Sky.Drizzle, Sky.Overcast, Sky.Snow))

        when (sky) {
            Sky.Rain, Sky.Thunder -> drawRain(t, rainMmH.toFloat(), windKmh.toFloat(), heavy = true)
            Sky.Drizzle -> drawRain(t, 0.4f, windKmh.toFloat(), heavy = false)
            Sky.Snow -> drawSnow(t, shift)
            else -> {}
        }
        if (sky == Sky.Thunder) drawLightning(t)
        if (hazeLevel > 0.02f) drawRect(Color(0xFFD9B77A).copy(alpha = (hazeLevel * 0.38f).coerceAtMost(0.5f)))

        drawSkyline(t, shift, ground, ground2, lit = !isDay)
        // reading scrim: text always sits on a dark, even ground
        drawRect(
            Brush.verticalGradient(
                0.30f to Color.Transparent,
                0.62f to Color(0xFF05060F).copy(alpha = 0.5f),
                1f to Color(0xFF05060F).copy(alpha = 0.82f),
                startY = 0f, endY = h,
            ),
        )
    }
}

private fun hash(i: Int, salt: Int = 0): Float {
    var x = i * 374761393 + salt * 668265263
    x = (x xor (x ushr 13)) * 1274126177
    x = x xor (x ushr 16)
    return (x and 0xFFFFFF) / 16777216f
}

private fun DrawScope.drawStars(t: Float, shift: Float) {
    for (i in 0 until 70) {
        val x = hash(i, 1) * size.width
        val y = hash(i, 2) * size.height * 0.5f + shift * size.height * 0.03f
        val tw = 0.45f + 0.55f * (0.5f + 0.5f * sin(t * (0.8f + hash(i, 3) * 1.6f) + hash(i, 4) * 6f))
        drawCircle(Color.White.copy(alpha = tw * 0.9f), radius = (0.8f + hash(i, 5) * 1.6f) * (size.width / 390f), center = Offset(x, y))
    }
}

private fun DrawScope.drawSun(t: Float, shift: Float, sky: Sky, haze: Float) {
    val r = size.width * 0.105f
    val c = Offset(size.width * 0.72f, size.height * 0.2f + shift * size.height * 0.09f)
    val pulse = 1f + 0.04f * sin(t * 1.4f)
    val dim = if (sky == Sky.Haze) 0.55f else 1f - 0.12f * (if (sky == Sky.PartlyCloudy) 1f else 0f)
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFFFE9A6).copy(alpha = 0.55f * dim), Color.Transparent), c, r * 4.2f * pulse),
        radius = r * 4.2f * pulse, center = c,
    )
    if (sky == Sky.Clear) {
        val rot = t * 0.12f
        for (i in 0 until 14) {
            val a = rot + i * (2 * PI.toFloat() / 14f)
            val len = r * (0.5f + 0.18f * sin(t * 1.1f + i))
            val p0 = Offset(c.x + cos(a) * r * 1.28f, c.y + sin(a) * r * 1.28f)
            val p1 = Offset(c.x + cos(a) * (r * 1.28f + len), c.y + sin(a) * (r * 1.28f + len))
            drawLine(Color(0xFFFFE08A).copy(alpha = 0.7f), p0, p1, strokeWidth = r * 0.09f, cap = StrokeCap.Round)
        }
    }
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF7D0), Color(0xFFFFD257), Color(0xFFFFB03A)), c, r), radius = r * pulse, center = c, alpha = dim)
}

private fun DrawScope.drawMoon(shift: Float) {
    val r = size.width * 0.085f
    val c = Offset(size.width * 0.74f, size.height * 0.2f + shift * size.height * 0.09f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFF3F1E6).copy(alpha = 0.28f), Color.Transparent), c, r * 3.6f), radius = r * 3.6f, center = c)
    drawCircle(Color(0xFFF1EFE3), radius = r, center = c)
    drawCircle(Color(0xFFD9D6C6), radius = r * 0.2f, center = Offset(c.x - r * 0.3f, c.y - r * 0.2f))
    drawCircle(Color(0xFFD9D6C6), radius = r * 0.13f, center = Offset(c.x + r * 0.35f, c.y + r * 0.25f))
    drawCircle(Color(0xFFE3E0D0), radius = r * 0.1f, center = Offset(c.x + r * 0.1f, c.y - r * 0.5f))
}

/** One seamless cloud silhouette (a union of puffs), built once and painted with a top-lit gradient. */
private val cloudPath: androidx.compose.ui.graphics.Path by lazy {
    fun oval(cx: Float, cy: Float, r: Float) = androidx.compose.ui.graphics.Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r))
    }
    var p = androidx.compose.ui.graphics.Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(-115f, -26f, 115f, 26f, CornerRadius(26f)))
    }
    for (c in listOf(oval(-52f, -30f, 32f), oval(-6f, -50f, 46f), oval(48f, -34f, 36f), oval(86f, -10f, 22f))) {
        p = androidx.compose.ui.graphics.Path.combine(androidx.compose.ui.graphics.PathOperation.Union, p, c)
    }
    p
}

private fun DrawScope.drawCloud(cx: Float, cy: Float, s: Float, color: Color, shade: Color, alpha: Float) {
    withTransform({ translate(cx, cy); scale(s, s, Offset.Zero) }) {
        drawPath(cloudPath, // bottoms melt into the sky instead of ending on a hard shared horizon
        Brush.verticalGradient(listOf(color, lerp(color, shade, 0.4f), shade.copy(alpha = 0.12f)), startY = -90f, endY = 30f), alpha = alpha)
    }
}

private fun DrawScope.drawClouds(t: Float, shift: Float, count: Int, windKmh: Float, color: Color, shade: Color, dense: Boolean) {
    val density = size.width / 390f
    for (i in 0 until count) {
        val layer = hash(i, 11) // 0 far .. 1 near
        val s = (0.55f + layer * 0.9f) * density
        val speed = (0.006f + 0.014f * layer) * (0.7f + windKmh / 24f)
        val span = size.width + 520f * density
        // horizontal parallax: near clouds slide further than far ones when you swipe between places
        val x = ((hash(i, 12) * span + t * speed * span) % span) - 260f * density + shift * size.width * (0.12f + 0.4f * layer)
        val yBase = size.height * (if (dense) 0.06f + hash(i, 13) * 0.34f else 0.08f + hash(i, 13) * 0.3f)
        val y = yBase + shift * size.height * (0.04f + 0.07f * layer)
        val c = if (dense) color else lerp(color, Color.White, 0.2f)
        drawCloud(x, y, s, c, shade, alpha = 0.6f + 0.4f * layer)
    }
}

private fun DrawScope.drawRain(t: Float, mmH: Float, windKmh: Float, heavy: Boolean) {
    val density = size.width / 390f
    val intensity = if (heavy) (mmH / 6f).coerceIn(0.25f, 1f) else 0.18f
    val count = (70 + 190 * intensity).toInt()
    val slant = (0.12f + (windKmh / 60f).coerceIn(0f, 0.4f))
    val groundY = size.height * 0.8f
    val color = Color(0xFFDCEEFF)
    for (i in 0 until count) {
        val depth = hash(i, 21)
        val len = (14f + 30f * depth) * density
        val speed = 0.9f + 1.1f * depth
        val p = (hash(i, 22) + t * speed * 0.9f) % 1f
        val y = p * groundY
        val x = (hash(i, 23) * (size.width + 120f) - 60f) + y * slant
        drawLine(color.copy(alpha = 0.2f + 0.45f * depth), Offset(x, y), Offset(x + len * slant, y + len), strokeWidth = (1f + 1.6f * depth) * density, cap = StrokeCap.Round)
    }
    if (heavy) {
        val ripples = 14
        for (i in 0 until ripples) {
            val p = (hash(i, 31) * 3f + t * 0.9f) % 1f
            val cx = hash(i, 32) * size.width
            val cy = groundY + 10f * density + hash(i, 33) * size.height * 0.1f
            val rr = (6f + 30f * p) * density
            drawOval(color.copy(alpha = (1f - p) * 0.32f), Offset(cx - rr, cy - rr * 0.28f), Size(rr * 2, rr * 0.56f), style = Stroke(1.2f * density))
        }
    }
}

private fun DrawScope.drawSnow(t: Float, shift: Float) {
    val density = size.width / 390f
    for (i in 0 until 90) {
        val depth = hash(i, 41)
        val p = (hash(i, 42) + t * (0.05f + 0.1f * depth)) % 1f
        val y = p * size.height * 0.85f
        val x = hash(i, 43) * size.width + sin(t * (0.6f + depth) + i) * 18f * density + shift * 30f * depth
        drawCircle(Color.White.copy(alpha = 0.5f + 0.4f * depth), (1.4f + 2.6f * depth) * density, Offset(x, y))
    }
}

private fun DrawScope.drawLightning(t: Float) {
    val period = 7.5f
    val cycle = floor(t / period).toInt()
    val ph = t % period
    val flash = when {
        ph in 6.2f..6.32f -> 1f
        ph in 6.32f..6.45f -> 0.15f
        ph in 6.45f..6.58f -> 0.85f
        ph in 6.58f..7.1f -> 0.5f * (1f - (ph - 6.58f) / 0.52f)
        else -> 0f
    }
    if (flash <= 0f) return
    drawRect(Color(0xFFDDE6FF).copy(alpha = 0.34f * flash))
    if (ph in 6.2f..6.7f) {
        val r = Random(cycle * 977 + 5)
        var x = size.width * (0.2f + r.nextFloat() * 0.55f)
        var y = size.height * 0.16f
        val pts = mutableListOf(Offset(x, y))
        while (y < size.height * 0.74f) {
            x += (r.nextFloat() - 0.5f) * size.width * 0.16f
            y += size.height * (0.04f + r.nextFloat() * 0.05f)
            pts += Offset(x, y)
        }
        val d = size.width / 390f
        for (k in 0 until pts.size - 1) {
            drawLine(Color(0xFFBBD0FF).copy(alpha = 0.35f * flash), pts[k], pts[k + 1], strokeWidth = 14f * d, cap = StrokeCap.Round)
            drawLine(Color(0xFFFFFBD6).copy(alpha = flash), pts[k], pts[k + 1], strokeWidth = 3.2f * d, cap = StrokeCap.Round)
        }
    }
}

private fun DrawScope.drawSkyline(t: Float, shift: Float, far: Color, near: Color, lit: Boolean) {
    val d = size.width / 390f
    val baseY = size.height
    fun layer(seed: Int, color: Color, minH: Float, maxH: Float, parallax: Float) {
        var x = -20f * d + shift * parallax * d
        var i = 0
        while (x < size.width + 40f * d) {
            val bw = (26f + hash(i + seed, 51) * 40f) * d
            val bh = (minH + hash(i + seed, 52) * (maxH - minH)) * d
            drawRect(color, Offset(x, baseY - bh), Size(bw, bh))
            if (lit && bw > 20f * d) {
                val cols = max(2, (bw / (9f * d)).toInt())
                val rows = max(2, (bh / (13f * d)).toInt())
                for (cx in 0 until cols) for (ry in 0 until rows) {
                    val on = hash(cx + ry * 7 + i * 31 + seed, 53)
                    if (on > 0.72f) {
                        val tw = 0.55f + 0.45f * (0.5f + 0.5f * sin(t * 0.7f + on * 40f))
                        drawRect(Color(0xFFFFD98A).copy(alpha = 0.55f * tw), Offset(x + 4f * d + cx * 9f * d, baseY - bh + 6f * d + ry * 13f * d), Size(4f * d, 6f * d))
                    }
                }
            }
            x += bw + (2f + hash(i + seed, 54) * 6f) * d
            i++
        }
    }
    layer(100, far, 90f, 190f, 14f)
    layer(200, near, 40f, 120f, 30f)
}

internal fun hazeFromAir(value: Int?): Float = if (value == null) 0f else min(1f, max(0f, (value - 55) / 120f))

internal fun nearlyEqual(a: Float, b: Float) = abs(a - b) < 0.001f
