package uk.sume.brolly.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import uk.sume.brolly.data.Place
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Cover art per place: the skyline that stands at the foot of the live sky.
 *
 * A place resolves to the nearest known city (see [Skylines.forPlace]); anywhere else falls back to
 * [Skylines.Generic]. To add a city: write its landmarks as [Pen] drawings below, compose a [Skyline]
 * from a filler [Look] and those landmarks, and add one [Anchor] line. Nothing else in the app changes.
 */
class Frame(
    val d: Float,          // pixels per layout unit (screen width / 390)
    val baseY: Float,      // y of the ground line (bottom of the canvas)
    val shift: Float,      // pager offset for parallax, -1..1
    val t: Float,          // seconds, for twinkle and beacons
    val far: Color,
    val near: Color,
    val lit: Boolean,      // night: windows and beacons on
)

interface Skyline {
    val id: String
    fun draw(s: DrawScope, f: Frame)
}

// ---------------------------------------------------------------------------------------------
// Drawing kit
// ---------------------------------------------------------------------------------------------

/** A pen anchored at (x, ground) that draws in layout units with y pointing up. */
internal class Pen(val s: DrawScope, val x: Float, val base: Float, val d: Float) {
    fun px(v: Float) = x + v * d
    fun py(v: Float) = base - v * d

    class B(val pen: Pen) {
        val p = Path()
        fun m(a: Float, b: Float) = p.moveTo(pen.px(a), pen.py(b))
        fun l(a: Float, b: Float) = p.lineTo(pen.px(a), pen.py(b))
        fun q(cx: Float, cy: Float, a: Float, b: Float) = p.quadraticTo(pen.px(cx), pen.py(cy), pen.px(a), pen.py(b))
        fun c(x1: Float, y1: Float, x2: Float, y2: Float, a: Float, b: Float) =
            p.cubicTo(pen.px(x1), pen.py(y1), pen.px(x2), pen.py(y2), pen.px(a), pen.py(b))
        fun z() = p.close()
    }

    fun fill(c: Color, build: B.() -> Unit) = s.drawPath(B(this).apply(build).p, c)
    fun stroke(c: Color, w: Float, build: B.() -> Unit) =
        s.drawPath(B(this).apply(build).p, c, style = Stroke(w * d, cap = StrokeCap.Round, join = StrokeJoin.Round))
    fun rect(c: Color, x0: Float, y0: Float, x1: Float, y1: Float) =
        s.drawRect(c, Offset(px(x0), py(y1)), Size((x1 - x0) * d, (y1 - y0) * d))
    fun line(c: Color, x0: Float, y0: Float, x1: Float, y1: Float, w: Float) =
        s.drawLine(c, Offset(px(x0), py(y0)), Offset(px(x1), py(y1)), w * d, StrokeCap.Round)
    fun ring(c: Color, cx: Float, cy: Float, r: Float, w: Float) =
        s.drawCircle(c, r * d, Offset(px(cx), py(cy)), style = Stroke(w * d))
    fun dot(c: Color, cx: Float, cy: Float, r: Float) = s.drawCircle(c, r * d, Offset(px(cx), py(cy)))
    fun oval(c: Color, cx: Float, cy: Float, rx: Float, ry: Float) =
        s.drawOval(c, Offset(px(cx - rx), py(cy + ry)), Size(2f * rx * d, 2f * ry * d))

    /** A shape symmetric about x = cx, given as its right-hand profile from the ground up (half-width to height). */
    fun sym(c: Color, cx: Float, pts: List<Pair<Float, Float>>) = fill(c) {
        m(cx - pts[0].first, pts[0].second)
        for (pt in pts) l(cx + pt.first, pt.second)
        for (pt in pts.reversed()) l(cx - pt.first, pt.second)
        z()
    }
}

private val Beacon = Color(0xFFFF5A4D)
private val WindowGold = Color(0xFFFFD98A)

/** Facade look of the filler buildings between and behind landmarks. */
internal class Look(val wMin: Float, val wMax: Float, val roofs: List<Roof>)

internal enum class Roof { Flat, Slant, Spire, Setback, Mansard, Tank, Slab }

private fun DrawScope.windows(f: Frame, x: Float, top: Float, bw: Float, bh: Float, colW: Float, rowH: Float, key: Int, thr: Float, w: Float, h: Float) {
    val d = f.d
    val cols = ((bw / d - 6f - w) / colW).toInt() + 1
    val rows = ((bh / d - 8f - h) / rowH).toInt() + 1
    if (bh / d < 8f + h) return
    for (cx in 0 until cols) for (ry in 0 until rows) {
        val on = hash(cx + ry * 7 + key, 53)
        if (on > thr) {
            val tw = 0.55f + 0.45f * (0.5f + 0.5f * sin(f.t * 0.7f + on * 40f))
            drawRect(WindowGold.copy(alpha = 0.55f * tw), Offset(x + 4f * d + cx * colW * d, top + 6f * d + ry * rowH * d), Size(w * d, h * d))
        }
    }
}

private fun DrawScope.block(f: Frame, x: Float, bw: Float, bh: Float, roof: Roof, color: Color, i: Int, seed: Int, detailed: Boolean) {
    val d = f.d
    val base = f.baseY
    val top = base - bh
    when (roof) {
        Roof.Flat -> drawRect(color, Offset(x, top), Size(bw, bh))
        Roof.Slant -> drawPath(Path().apply {
            moveTo(x, base); lineTo(x, top + 11f * d); lineTo(x + bw, top); lineTo(x + bw, base); close()
        }, color)
        Roof.Spire -> {
            drawRect(color, Offset(x, top), Size(bw, bh))
            val sp = (14f + hash(i + seed, 56) * 20f) * d
            drawRect(color, Offset(x + bw / 2f - 1.2f * d, top - sp), Size(2.4f * d, sp))
            if (f.lit) {
                val blink = if (((f.t * 0.9f + hash(i + seed, 57) * 6f) % 2f) < 1.2f) 0.9f else 0.15f
                drawCircle(Beacon.copy(alpha = blink), 1.7f * d, Offset(x + bw / 2f, top - sp))
            }
        }
        Roof.Setback -> {
            drawRect(color, Offset(x, top), Size(bw, bh))
            drawRect(color, Offset(x + bw * 0.2f, top - 9f * d), Size(bw * 0.6f, 9.5f * d))
            drawRect(color, Offset(x + bw * 0.38f, top - 15f * d), Size(bw * 0.24f, 6f * d))
        }
        Roof.Mansard -> {
            drawRect(color, Offset(x, top), Size(bw, bh))
            drawPath(Path().apply {
                moveTo(x - 1f * d, top + 0.5f * d); lineTo(x + bw * 0.13f, top - 9f * d)
                lineTo(x + bw * 0.87f, top - 9f * d); lineTo(x + bw + 1f * d, top + 0.5f * d); close()
            }, color)
            drawRect(color, Offset(x + bw * 0.22f, top - 15f * d), Size(3.2f * d, 7f * d))
            drawRect(color, Offset(x + bw * 0.62f, top - 14f * d), Size(3.2f * d, 6f * d))
        }
        Roof.Tank -> {
            drawRect(color, Offset(x, top), Size(bw, bh))
            val tx = x + bw * (0.25f + hash(i + seed, 58) * 0.4f)
            drawRect(color, Offset(tx, top - 5f * d), Size(1.4f * d, 5f * d))
            drawRect(color, Offset(tx + 8f * d, top - 5f * d), Size(1.4f * d, 5f * d))
            drawRect(color, Offset(tx - 1.5f * d, top - 15f * d), Size(12f * d, 10f * d))
            drawPath(Path().apply {
                moveTo(tx - 2.5f * d, top - 15f * d); lineTo(tx + 4.5f * d, top - 21f * d); lineTo(tx + 11.5f * d, top - 15f * d); close()
            }, color)
        }
        Roof.Slab -> {
            drawRect(color, Offset(x, top), Size(bw, bh))
            // parapet, lift-motor room and water tank on the roof
            drawRect(color, Offset(x - 1.2f * d, top - 2.4f * d), Size(bw + 2.4f * d, 2.6f * d))
            drawRect(color, Offset(x + bw - 11f * d, top - 8f * d), Size(9f * d, 6f * d))
            drawRect(color, Offset(x + bw * 0.28f, top - 7f * d), Size(11f * d, 5f * d))
            // the corridor line of every storey: the quiet signature of a heartland block
            var y = top + 9f * d
            while (y < base) {
                drawRect(Color.White.copy(alpha = 0.07f), Offset(x, y), Size(bw, 0.9f * d))
                y += 6.6f * d
            }
            // lift core
            drawRect(Color.Black.copy(alpha = 0.16f), Offset(x + bw - 11f * d, top), Size(9f * d, bh))
        }
    }
    // A narrow return wall keeps adjacent rooftops legible in daylight.
    if (roof != Roof.Slab && bh > 14f * d) {
        val inset = if (roof == Roof.Slant) 4f * d else 0f
        drawRect(Color.Black.copy(alpha = 0.11f), Offset(x + bw * 0.76f, top + inset), Size(bw * 0.24f, bh - inset))
    }
    if (f.lit && bw > 20f * d && (!detailed || roof == Roof.Slab)) {
        if (roof == Roof.Slab) windows(f, x, top, bw, bh, 8f, 6.6f, i * 31 + seed, 0.62f, 3.4f, 3.6f)
        else windows(f, x, top, bw, bh, 9f, 13f, i * 31 + seed, 0.72f, 4f, 6f)
    }
}

private fun DrawScope.fillerLayer(f: Frame, seed: Int, color: Color, minH: Float, maxH: Float, parallax: Float, look: Look, detailed: Boolean = false) {
    val d = f.d
    var x = -20f * d + f.shift * parallax * d
    var i = 0
    while (x < size.width + 40f * d) {
        val bw = (look.wMin + hash(i + seed, 51) * (look.wMax - look.wMin)) * d
        val bh = (minH + hash(i + seed, 52) * (maxH - minH)) * d
        val roof = look.roofs[(hash(i + seed, 55) * look.roofs.size).toInt().coerceIn(0, look.roofs.size - 1)]
        block(f, x, bw, bh, roof, color, i, seed, detailed)
        if (detailed && bh > 20f * d && roof != Roof.Slab) {
            val pen = Pen(this, x, f.baseY, d)
            val w = bw / d
            val h = bh / d
            val shade = Color.Black.copy(alpha = 0.22f)
            if (roof == Roof.Mansard) {
                pen.line(shade, 0f, h - 1f, w, h - 1f, 2f)
                pen.rect(color, 5f, h, 8f, h + 13f)
                pen.rect(color, w - 10f, h, w - 7f, h + 15f)
            }
            val top = if (roof == Roof.Slant) h - 12f else h - 3f
            val columns = (w / (if (roof == Roof.Mansard) 8f else 6f)).toInt().coerceAtLeast(2)
            val pitch = if (roof == Roof.Mansard) 10f else 7f
            val glass = if (color == f.far) shade else Color.White.copy(alpha = 0.08f)
            for (j in 1..((top - 1f) / pitch).toInt()) {
                val y = top - (j - 1) * pitch
                if (i % 3 == 0) pen.rect(shade, 1f, y - 4f, w - 2f, y)
                for (k in 0 until columns) {
                    val a = 2f + k * (w - 4f) / columns
                    val n = hash(i * 157 + j * 17 + k, seed)
                    val pane = if (f.lit && n > 0.76f) WindowGold.copy(alpha = 0.52f * n) else glass
                    pen.rect(pane, a, y - pitch * 0.53f, a + 3f, y)
                }
            }
        }
        x += bw + (2f + hash(i + seed, 54) * 6f) * d
        i++
    }
}

private fun landmarkColor(f: Frame) = lerp(f.far, Color.White, if (f.lit) 0.26f else 0.13f)

/** Standard recipe: far filler, landmarks on the far parallax, near filler overlapping their feet. */
private class Composed(
    override val id: String,
    private val farLook: Look, private val farH: ClosedFloatingPointRange<Float>,
    private val nearLook: Look, private val nearH: ClosedFloatingPointRange<Float>,
    private val landmarks: List<Pair<Float, (Pen, Frame, Color) -> Unit>>,
    private val water: Float = 0f,
    private val accent: Color = WindowGold,
    private val ridgeHeight: Float = 0f,
    private val trees: Boolean = false,
    private val nearExtra: ((DrawScope, Frame) -> Unit)? = null,
) : Skyline {
    private val streetSeed = id.hashCode() and 0xffff

    override fun draw(s: DrawScope, f: Frame) {
        val detailed = water > 0f || trees
        val base = f.baseY - water * f.d
        val city = if (water == 0f) f else Frame(f.d, base, f.shift, f.t, f.far, f.near, f.lit)
        val shore = Pen(s, f.shift * 14f * f.d, base, f.d)
        if (ridgeHeight > 0f) shore.ridge(f, streetSeed, ridgeHeight)
        with(s) {
            fillerLayer(city, streetSeed + 100, f.far, farH.start, farH.endInclusive, 14f, farLook, detailed)
            val lc = if (detailed) lerp(f.far, Color.White, if (f.lit) 0.36f else 0.32f) else landmarkColor(f)
            for ((frac, art) in landmarks) art(Pen(s, size.width * frac + shore.x, base, f.d), city, lc)
            fillerLayer(city, streetSeed + 200, f.near, nearH.start, nearH.endInclusive, 30f, nearLook, detailed)
        }
        if (trees) Pen(s, f.shift * 30f * f.d, base, f.d).garden(city, streetSeed)
        if (water > 0f) shore.waterline(f, water, streetSeed, accent, landmarks)
        nearExtra?.invoke(s, f)
    }
}

// ---------------------------------------------------------------------------------------------
// Landmarks. Units are layout units, origin at the landmark's centre on the ground, y up.
// ---------------------------------------------------------------------------------------------

private fun elizabethTower(p: Pen, f: Frame, c: Color) {
    p.rect(c, -9f, 0f, 9f, 84f)
    p.rect(c, -11f, 84f, 11f, 100f)
    p.fill(c) { m(-10f, 100f); l(10f, 100f); l(1.2f, 130f); l(-1.2f, 130f); z() }
    p.line(c, 0f, 128f, 0f, 140f, 1.2f)
    for (sx in listOf(-11f, 11f)) p.fill(c) { m(sx - 1.8f, 100f); l(sx + 1.8f, 100f); l(sx, 108f); z() }
    if (f.lit) p.dot(WindowGold.copy(alpha = 0.8f), 0f, 92f, 4.2f)
    p.facade(f, -7f, 8f, 14f, 81f, 4, 18, pitch = 10f)
    for (y in 19..83 step 16) p.rect(f.far, -10f, y.toFloat(), 10f, y + 1.5f)
    p.dot(if (f.lit) WindowGold else Color(0xFFF2E6CD), 0f, 92f, 7f)
    p.ring(f.near, 0f, 92f, 7f, 1f)
    p.line(f.near, 0f, 92f, 4f, 95f, 1.3f)
    p.line(f.near, 0f, 92f, -3f, 94f, 1.4f)
    for (i in 1..3) {
        val r = 10f - i * 2f
        p.line(f.far, -r, 100f + i * 6f, r, 100f + i * 6f, 1.5f)
    }
}

private fun parliament(p: Pen, f: Frame, c: Color) {
    p.rect(c, -58f, 0f, 58f, 30f)
    var x = -54f
    while (x < 56f) { p.fill(c) { m(x - 2.4f, 30f); l(x + 2.4f, 30f); l(x, 40f); z() }; x += 12f }
    p.rect(c, 30f, 30f, 44f, 62f)
    p.fill(c) { m(28f, 62f); l(46f, 62f); l(37f, 78f); z() }
    p.arcade(f, -54f, 13f, 19, 6f, 13f)
    p.arcade(f, 33f, 39f, 3, 4f, 18f)
    p.line(f.far, -58f, 28f, 58f, 28f, 2f)
}

private fun theShard(p: Pen, f: Frame, c: Color) {
    p.fill(c) { m(-15f, 0f); l(15f, 0f); l(5f, 112f); l(2.4f, 150f); l(0.6f, 172f); l(-1.4f, 150f); l(-5f, 116f); z() }
    p.line(Color.White.copy(alpha = 0.10f), 1f, 6f, 1.2f, 160f, 0.8f)
    p.fill(lerp(c, f.far, 0.7f)) { m(-15f, 0f); l(0f, 0f); l(0.5f, 166f); z() }
    for (i in 3..24) {
        val y = 6f * i
        val r = 14f - y * 0.085f
        p.line(if (f.lit && i % 4 == 0) WindowGold else f.far, 1f, y, r, y, 1f)
    }
}

private fun theGherkin(p: Pen, f: Frame, c: Color) {
    p.fill(c) { m(-7f, 0f); c(-16f, 18f, -14f, 50f, 0f, 74f); c(14f, 50f, 16f, 18f, 7f, 0f); z() }
    for (i in 0..4) {
        val y = 15f + i * 10f
        val r = 12f - i
        p.stroke(f.far, 1.3f) { m(-r, y); q(0f, y + 4f, r - 3f, y + 11f) }
    }
}

private fun londonEye(p: Pen, f: Frame, c: Color) {
    p.ring(c, 0f, 52f, 44f, 1.6f)
    for (k in 0 until 6) {
        val a = k * PI.toFloat() / 6f
        p.line(c, -cos(a) * 44f, 52f - sin(a) * 44f, cos(a) * 44f, 52f + sin(a) * 44f, 0.7f)
    }
    for (k in 0 until 16) {
        val a = k * 2f * PI.toFloat() / 16f
        p.dot(c, cos(a) * 44f, 52f + sin(a) * 44f, 1.9f)
    }
    p.line(c, -20f, 0f, 2f, 52f, 2.8f); p.line(c, 8f, 0f, 2f, 52f, 2.8f)
    p.ring(if (f.lit) Color(0xFFFF887C) else c, 0f, 52f, 41f, 1f)
    p.dot(c, 0f, 52f, 4f)
}

private fun pagoda(p: Pen, f: Frame, c: Color) {
    val red = lerp(c, Color(0xFFB73824), 0.66f)
    p.rect(red, -13f, 0f, 13f, 94f)
    for (i in 0..4) {
        val y = 41f + i * 14f
        val w = 31f - 2f * i
        p.rect(red, -16f, y - 11f, 16f, y)
        p.facade(f, -12f, 13f, y - 9f, y - 2f, 6, i, pitch = 7f)
        p.fill(f.near) {
            m(-w, y + 3f); q(-w * 0.6f, y - 1f, 0f, y + 10f)
            q(w * 0.6f, y - 1f, w, y + 3f); l(w - 6f, y - 2f); l(6f - w, y - 2f); z()
        }
        p.line(if (f.lit) WindowGold else c, 6f - w, y - 2f, w - 6f, y - 2f, 1f)
    }
    p.line(c, 0f, 106f, 0f, 129f, 1.5f)
    for (i in 0..6) p.oval(c, 0f, 109f + i * 2.5f, 3f - i * 0.23f, 0.8f)
}

private fun tokyoTower(p: Pen, f: Frame, c: Color) {
    val col = if (f.lit) Color(0xFFFF8A4A).copy(alpha = 0.92f) else lerp(c, Color(0xFFE7522A), 0.78f)
    fun w(y: Float) = 17f - 14.5f * y / 100f
    p.line(col, -17f, 0f, -2.5f, 100f, 2.2f); p.line(col, 17f, 0f, 2.5f, 100f, 2.2f)
    for (i in 0 until 6) {
        val y0 = i * 16.6f; val y1 = (i + 1) * 16.6f
        p.line(col, -w(y0), y0, w(y1), y1, 0.9f); p.line(col, w(y0), y0, -w(y1), y1, 0.9f)
    }
    p.rect(col, -w(46f) - 3.5f, 44f, w(46f) + 3.5f, 49f)
    p.rect(col, -w(72f) - 2.5f, 72f, w(72f) + 2.5f, 76f)
    p.rect(col, -3.5f, 98f, 3.5f, 102f)
    p.line(col, 0f, 100f, 0f, 138f, 1.6f)
    p.line(col, 0f, 126f, 0f, 150f, 0.9f)
    for (y in 105..135 step 10) p.rect(Color.White, -1f, y.toFloat(), 1f, y + 5f)
    p.rect(f.near, -12f, 45f, 12f, 47f)
    p.dot(Beacon, 0f, 150f, 1.1f)
}

private fun tokyoSkytree(p: Pen, f: Frame, c: Color) {
    p.fill(c) { m(-10f, 0f); l(10f, 0f); l(3f, 112f); l(-3f, 112f); z() }
    p.rect(c, -3f, 110f, 3f, 139f)
    p.rect(c, -10.5f, 120f, 10.5f, 126f)
    p.rect(c, -8f, 136f, 8f, 141f)
    p.fill(c) { m(-2f, 141f); l(2f, 141f); l(0.5f, 196f); l(-0.5f, 196f); z() }
    if (f.lit) { p.dot(Color(0xFF9FD8FF).copy(alpha = 0.8f), 0f, 123f, 1.4f); p.dot(Beacon.copy(alpha = 0.8f), 0f, 196f, 1.4f) }
    val led = if (f.lit) Color(0xFF9BE2FF) else f.far
    for (i in 2..12) {
        val y = i * 8f
        val r = 9f - y / 16f
        p.line(f.far, -r, y, r, y + 8f, 1f)
        p.line(f.far, r, y, -r, y + 8f, 1f)
    }
    p.line(led, -10f, 122f, 10f, 122f, 2f)
    p.line(led, -7f, 138f, 7f, 138f, 1.5f)
    p.line(led, 0f, 75f, 0f, 117f, 1.5f)
}

private fun empireState(p: Pen, f: Frame, c: Color) {
    p.rect(c, -22f, 0f, 22f, 48f); p.rect(c, -17f, 48f, 17f, 72f); p.rect(c, -12f, 72f, 12f, 92f); p.rect(c, -7f, 92f, 7f, 104f)
    p.fill(c) { m(-4f, 104f); l(4f, 104f); l(0.8f, 124f); l(-0.8f, 124f); z() }
    p.line(c, 0f, 122f, 0f, 142f, 1.5f)
    if (f.lit) p.rect(Color(0xFFFFB27A).copy(alpha = 0.6f), -5f, 94f, 5f, 103f)
    p.facade(f, -10f, 11f, 30f, 90f, 6, 12)
    for (x in listOf(-15f, 13f)) p.facade(f, x, x + 3f, 30f, 69f, 1, x.toInt())
    for (x in -2..2) p.line(f.far, x * 2.5f, 93f, x * 2.5f, 103f, 0.9f)
}

private fun oneWorldTrade(p: Pen, f: Frame, c: Color) {
    p.fill(c) { m(-13f, 0f); l(13f, 0f); l(10f, 134f); l(-10f, 134f); z() }
    p.rect(f.far, -4f, 134f, 4f, 141f)
    p.line(c, 0f, 139f, 0f, 194f, 1.5f)
    if (f.lit) p.dot(Color(0xFFFFFFFF).copy(alpha = 0.8f), 0f, 194f, 1.5f)
    p.fill(lerp(c, f.far, 0.6f)) { m(-12f, 10f); l(10f, 134f); l(-10f, 134f); z() }
    p.fill(lerp(c, Color(0xFFBCE4F8), 0.42f)) { m(12f, 10f); l(-10f, 134f); l(0f, 78f); z() }
    for (i in 6..26) p.line(f.far.copy(alpha = 0.46f), -10f, i * 5f, 10f, i * 5f, 1f)
    p.line(if (f.lit) Color.White else c, -10f, 134f, 10f, 134f, 2f)
}

private fun chryslerBuilding(p: Pen, f: Frame, c: Color) {
    p.rect(c, -11f, 0f, 11f, 82f)
    p.fill(c) { m(-11f, 82f); l(11f, 82f); l(11f, 96f); q(8f, 114f, 0f, 130f); q(-8f, 114f, -11f, 96f); z() }
    p.line(c, 0f, 128f, 0f, 152f, 1.4f)
    if (f.lit) p.fill(Color(0xFFDDE8FF).copy(alpha = 0.55f)) { m(-9f, 98f); q(0f, 80f, 9f, 98f); q(5f, 112f, 0f, 124f); q(-5f, 112f, -9f, 98f); z() }
    p.facade(f, -9f, 10f, 20f, 92f, 5, 33)
    for (i in 0..4) {
        val r = 10f - i * 1.6f
        val y = 94f + i * 6f
        p.stroke(f.far, 1.6f) { m(-r, y); q(0f, y + 11f, r, y) }
    }
}

private fun eiffelTower(p: Pen, f: Frame, c: Color) {
    p.fill(c) {
        m(-25f, 0f); c(-16f, 36f, -9.5f, 72f, -4.8f, 108f); l(-1.5f, 130f); l(-0.6f, 152f)
        l(0.6f, 152f); l(1.5f, 130f); l(4.8f, 108f); c(9.5f, 72f, 16f, 36f, 25f, 0f)
        l(18f, 0f); c(12f, 39f, -12f, 39f, -18f, 0f); z()
    }
    p.rect(c, -19.5f, 36f, 19.5f, 40.5f); p.rect(c, -11.5f, 75f, 11.5f, 79f); p.rect(c, -6.5f, 104f, 6.5f, 107f)
    // Cross braces taper towards the upper platform.
    val iron = lerp(c, f.near, 0.8f)
    for (side in listOf(-1f, 1f)) {
        p.stroke(if (f.lit) WindowGold else iron, 1.2f) {
            m(side * 22f, 3f); q(side * 11f, 44f, side * 3f, 108f)
        }
    }
    for (i in 0..4) {
        val y = 41f + i * 12f
        val r = 11f - i * 1.5f
        p.line(iron, -r, y, r - 1.5f, y + 11f, 1f)
        p.line(iron, r, y, 1.5f - r, y + 11f, 1f)
    }
    if (f.lit) {
        val tw = 0.55f + 0.45f * (0.5f + 0.5f * sin(f.t * 3.1f))
        for (k in 0..9) p.dot(WindowGold.copy(alpha = 0.55f * tw), -10f + k * 2.2f, 24f + (k % 3) * 18f, 0.7f)
        p.dot(WindowGold.copy(alpha = 0.9f), 0f, 152f, 1.6f)
    }
    for (i in 0..2) {
        val r = 18f - i * 6f
        val y = listOf(38f, 77f, 105f)[i]
        p.line(if (f.lit) WindowGold else f.far, -r, y, r, y, 1.2f)
    }
    p.line(c, 0f, 150f, 0f, 161f, 0.9f)
}

private fun sacreCoeur(p: Pen, f: Frame, c: Color) {
    p.fill(c) { m(-78f, 0f); q(-30f, 28f, 0f, 26f); q(30f, 24f, 78f, 0f); z() }
    p.rect(c, -38f, 22f, 38f, 36f)
    p.fill(c) { m(-14f, 36f); q(-14f, 70f, 0f, 74f); q(14f, 70f, 14f, 36f); z() }
    p.rect(c, -2.4f, 72f, 2.4f, 84f); p.fill(c) { m(-3f, 84f); q(0f, 92f, 3f, 84f); z() }
    for (sx in listOf(-27f, 27f)) p.fill(c) { m(sx - 8f, 34f); q(sx - 8f, 54f, sx, 56f); q(sx + 8f, 54f, sx + 8f, 34f); z() }
    p.arcade(f, -33f, 25f, 12, 6f, 9f)
    p.arcade(f, -10f, 39f, 5, 5f, 10f)
    for (x in -2..2) p.stroke(f.far, 0.9f) {
        m(x * 6f, 51f); q(x * 5f, 67f, 0f, 74f)
    }
    p.line(c, 0f, 87f, 0f, 94f, 1.4f)
    p.line(c, -3f, 91f, 3f, 91f, 1.3f)
}

private fun operaHouse(p: Pen, f: Frame, c: Color) {
    fun shell(x0: Float, w: Float, h: Float) {
        val porcelain = lerp(c, Color.White, if (f.lit) 0.42f else 0.82f)
        p.fill(porcelain) {
            m(x0, 6f); q(x0 + 2f, h * 0.82f, x0 + w, h)
            q(x0 + w * 0.67f, h * 0.42f, x0 + w, 6f); z()
        }
        p.fill(c) {
            m(x0 + 4f, 6f); q(x0 + w * 0.47f, h * 0.72f, x0 + w, h)
            q(x0 + w * 0.67f, h * 0.42f, x0 + w, 6f); z()
        }
        p.fill(f.far) { m(x0 + 4f, 6f); q(x0 + w / 2f, h * 0.64f, x0 + w, 6f); z() }
    }
    p.rect(c, -42f, 0f, 52f, 6f)
    shell(-36f, 26f, 48f); shell(-20f, 23f, 39f); shell(-5f, 20f, 31f)
    shell(18f, 26f, 32f); shell(32f, 20f, 25f)
    p.facade(f, -36f, 51f, 2f, 6f, 24, 19, pitch = 3f)
}

private fun harbourBridge(p: Pen, f: Frame, c: Color) {
    fun archY(t: Float) = 28f * ((1 - t) * (1 - t) + t * t) + 138f * 2f * t * (1 - t)
    p.stroke(c, 5f) { m(-86f, 28f); q(0f, 138f, 86f, 28f) }
    p.rect(c, -86f, 24f, 86f, 29f)
    for (k in -9..9) {
        val x = k * 8.4f
        val t = (x + 86f) / 172f
        p.line(c, x, 28f, x, archY(t) - 2f, 0.9f)
    }
    for (sx in listOf(-92f, 92f)) p.fill(c) { m(sx - 7f, 0f); l(sx + 7f, 0f); l(sx + 5f, 46f); l(sx - 5f, 46f); z() }
    p.stroke(c, 2f) { m(-86f, 28f); q(0f, 166f, 86f, 28f) }
    for (i in 0..19) {
        val t = i / 20f
        val u = t + 0.05f
        p.line(c, -86f + 172f * t, archY(t), -86f + 172f * u, archY(u) + 56f * u * (1f - u), 1.3f)
        if (f.lit) p.dot(WindowGold, -86f + 172f * t, 30f, 0.9f)
    }
}

private fun sydneyTower(p: Pen, f: Frame, c: Color) {
    p.rect(c, -2.6f, 0f, 2.6f, 120f)
    p.fill(c) { m(-12f, 120f); l(12f, 120f); l(9f, 138f); l(-9f, 138f); z() }
    p.line(c, 0f, 138f, 0f, 174f, 1.3f)
    if (f.lit) p.rect(WindowGold.copy(alpha = 0.7f), -10f, 124f, 10f, 128f)
    for (i in 0..3) p.line(f.far, -9f, 122f + i * 4f, 9f, 122f + i * 4f, 1.3f)
    for (side in listOf(-1f, 1f)) p.line(c, side * 10f, 120f, side * 2f, 42f, 0.7f)
}


/** Draws a landmark at [k] times its natural size, for cities whose own filler is low. */
private fun scaled(k: Float, art: (Pen, Frame, Color) -> Unit): (Pen, Frame, Color) -> Unit =
    { p, f, c -> art(Pen(p.s, p.x, p.base, p.d * k), f, c) }

// ---- India ----------------------------------------------------------------------------------

private fun goldTint(f: Frame, c: Color) = lerp(c, Color(0xFFE9B949), if (f.lit) 0.9f else 0.82f)

private fun harmandirSahib(p: Pen, f: Frame, c: Color) {
    val g = goldTint(f, c)
    val fl = Color.Black.copy(alpha = 0.16f)
    // the sarovar's edge and the causeway that runs out to the sanctum
    p.rect(c, -64f, 0f, 64f, 3f)
    p.rect(c, -118f, 1.2f, -26f, 4.4f)
    for (k in 0..6) p.rect(c, -112f + k * 14f, 4.4f, -110.6f + k * 14f, 8f)
    // marble sanctum, then the gilded upper storey
    p.rect(c, -24f, 3f, 24f, 22f)
    p.rect(g, -22f, 22f, 22f, 38f)
    p.rect(g, -24f, 36f, 24f, 39f)
    for (k in -4..4) p.line(fl, k * 5f, 23f, k * 5f, 36f, 0.7f)
    // chhatris along the roofline
    for (x in listOf(-20f, -9f, 9f, 20f)) {
        p.rect(g, x - 3f, 39f, x + 3f, 45f)
        p.fill(g) { m(x - 3.8f, 45f); q(x, 55f, x + 3.8f, 45f); z() }
        p.line(g, x, 49f, x, 57f, 0.8f)
    }
    // the fluted, lotus-shaped dome
    p.rect(g, -17f, 38f, 17f, 41f)
    p.fill(g) { m(-16f, 41f); c(-22f, 46f, -17f, 56f, 0f, 61f); c(17f, 56f, 22f, 46f, 16f, 41f); z() }
    for (k in listOf(-10f, -5f, 0f, 5f, 10f)) p.line(fl, k, 42f, k * 0.45f, 58f, 0.7f)
    for (i in -4..4) {
        val x = i * 4f
        p.stroke(Color(0xFFFFE098), 0.8f) { m(x, 42f); q(x * 1.15f, 54f, 0f, 61f) }
    }
    p.line(g, 0f, 60f, 0f, 70f, 1.3f); p.dot(g, 0f, 71f, 1.8f)
    p.rect(lerp(c, Color.White, 0.55f), -24f, 3f, 24f, 22f)
    p.arcade(f, -20f, 5f, 9, 5f, 13f)
    p.arcade(f, -18f, 25f, 7, 6f, 8f)
    for (i in 0..12) p.dot(Color(0xFFFFEAB0), i * 3.8f - 23f, 37f, 0.65f)
    p.line(g, -118f, 8f, -23f, 8f, 1f)
}

private fun babaAtal(p: Pen, f: Frame, c: Color) {
    p.rect(c, -10f, 0f, 10f, 20f); p.rect(c, -9f, 20f, 9f, 34f); p.rect(c, -8f, 34f, 8f, 46f)
    p.rect(c, -7f, 46f, 7f, 56f); p.rect(c, -6f, 56f, 6f, 64f)
    p.fill(goldTint(f, c)) { m(-6f, 64f); q(0f, 82f, 6f, 64f); z() }
    p.line(c, 0f, 72f, 0f, 88f, 1.1f)
    for (i in 1..7) {
        val y = 8f * i
        val r = 11f - i * 0.5f
        p.line(f.far, -r, y, r, y, 1f)
        p.arcade(f, -4f, y + 1f, 3, 4f, 5f)
    }
}

private fun indiaGate(p: Pen, f: Frame, c: Color) {
    p.rect(c, -24f, 0f, -9f, 40f); p.rect(c, 9f, 0f, 24f, 40f)
    p.rect(c, -26f, 38f, 26f, 50f); p.rect(c, -22f, 50f, 22f, 55f)
    p.rect(f.far, -9f, 0f, 9f, 38f)
    for (side in listOf(-1f, 1f)) {
        p.line(f.far, side * 21f, 5f, side * 21f, 37f, 2f)
        p.line(f.far, side * 10f, 5f, side * 10f, 29f, 1.3f)
        p.rect(c, side * 17f - 9f, 3f, side * 17f + 9f, 10f)
        p.line(f.far, side * 9f, 29f, side * 24f, 29f, 1f)
    }
    p.fill(c) { m(-9f, 29f); q(0f, 46f, 9f, 29f); l(9f, 39f); l(-9f, 39f); z() }
    p.line(f.far, -26f, 47f, 26f, 47f, 1.5f)
    p.line(f.far, -21f, 51f, 21f, 51f, 0.8f)
    p.oval(c, 0f, 56f, 8f, 2f)
}

private fun qutubMinar(p: Pen, f: Frame, c: Color) {
    for (i in 0..4) {
        val y0 = i * 15f; val w0 = 9f - i * 1.5f; val w1 = w0 - 1.2f
        p.fill(c) { m(-w0, y0); l(w0, y0); l(w1, y0 + 15f); l(-w1, y0 + 15f); z() }
        for (j in -2..2) p.line(f.far, j * w0 / 3f, y0, j * w1 / 3f, y0 + 14f, 0.55f)
        p.rect(if (f.lit) WindowGold else c, -(w1 + 1.8f), y0 + 14f, w1 + 1.8f, y0 + 16.8f)
    }
    p.fill(c) { m(-3.4f, 76f); q(0f, 90f, 3.4f, 76f); z() }
}

private fun gatewayOfIndia(p: Pen, f: Frame, c: Color) {
    p.rect(c, -27f, 0f, 27f, 30f)
    p.fill(c) { m(-13f, 30f); q(0f, 54f, 13f, 30f); z() }
    for (sx in listOf(-22f, 22f)) {
        p.rect(c, sx - 4.5f, 30f, sx + 4.5f, 42f)
        p.fill(c) { m(sx - 5f, 42f); q(sx, 53f, sx + 5f, 42f); z() }
    }
    p.line(c, 0f, 41f, 0f, 53f, 1.1f)
    p.fill(f.far) { m(-8f, 0f); l(-8f, 20f); q(0f, 35f, 8f, 20f); l(8f, 0f); z() }
    p.line(f.far, -27f, 29f, 27f, 29f, 1.3f)
    for (x in listOf(-22f, 22f)) {
        p.arcade(f, x - 2f, 32f, 2, 4f, 8f)
        p.arcade(f, x - 2f, 5f, 2, 4f, 15f)
        p.line(c, x, 47f, x, 51f, 0.8f)
    }
    for (i in -3..3) p.line(f.far, i * 3f, 31f, i * 3f, 34f, 1.1f)
}

private fun seaLink(p: Pen, f: Frame, c: Color) {
    p.rect(c, -110f, 10f, 110f, 14f)
    p.line(c, -6f, 10f, 0f, 96f, 2.6f); p.line(c, 6f, 10f, 0f, 96f, 2.6f)
    for (k in 1..7) {
        p.line(c, 0f, 34f + k * 8f, -k * 14f, 14f, 0.6f)
        p.line(c, 0f, 34f + k * 8f, k * 14f, 14f, 0.6f)
    }
    if (f.lit) p.dot(Beacon.copy(alpha = 0.8f), 0f, 97f, 1.6f)
    for (i in -5..5) p.rect(c, i * 20f - 1.5f, 0f, i * 20f + 1.5f, 10f)
    if (f.lit) for (i in -13..13) p.dot(WindowGold, i * 8f, 15f, 0.9f)
}

// ---- Gulf, East and South-East Asia -----------------------------------------------------------

private fun burjKhalifa(p: Pen, f: Frame, c: Color) {
    p.sym(c, 0f, listOf(10f to 0f, 10f to 50f, 7.5f to 50f, 7.5f to 90f, 5.5f to 90f, 5.5f to 130f, 3.8f to 130f, 3.8f to 170f, 2f to 170f, 0.8f to 226f))
    if (f.lit) p.dot(WindowGold.copy(alpha = 0.8f), 0f, 226f, 1.3f)
    p.facade(f, -6f, 7f, 20f, 89f, 4, 72, Color(0xFFB0E8FF))
    p.facade(f, -3f, 4f, 90f, 164f, 2, 24, Color(0xFFD0F0FF))
    val silver = if (f.lit) Color(0xFFA4DEFF) else Color.White.copy(alpha = 0.7f)
    for (i in 0..3) {
        val x = i * 2f - 6f
        p.line(silver, x, 25f, x, 84f + 33f * i, 0.9f)
    }
}

private fun burjAlArab(p: Pen, f: Frame, c: Color) {
    p.rect(c, -30f, 0f, 16f, 4f)
    // Sail, spine and cantilevered helipad.
    p.fill(c) { m(-19f, 4f); q(-28f, 54f, 9f, 102f); l(17f, 4f); z() }
    p.fill(lerp(c, f.near, 0.6f)) { m(-15f, 8f); q(-22f, 54f, 6f, 90f); l(11f, 8f); z() }
    p.line(c, 9f, 102f, 8f, 114f, 1.4f)
    p.line(c, 10f, 84f, 25f, 84f, 2.6f)
    p.line(c, 10f, 74f, 20f, 84f, 2f)
    for (i in 0..4) {
        val y = 24f + i * 11f
        p.line(if (f.lit) WindowGold.copy(alpha = 0.65f) else c, -15f + i * i * 0.78f, y, 10f, y, 1f)
    }
    for (i in 0..2) {
        val y = 18f + i * 20f
        p.line(c, 10f, y, -14f + 3f * i, y + 10f, 1.5f)
        p.line(c, -14f + 3f * i, y + 10f, 9f, y + 20f, 1.5f)
    }
}

private fun iccTower(p: Pen, f: Frame, c: Color) {
    p.rect(c, -14f, 0f, 14f, 116f); p.rect(c, -10f, 116f, 10f, 124f)
    p.line(c, -3f, 124f, -3f, 140f, 0.9f); p.line(c, 3f, 124f, 3f, 136f, 0.9f)
    if (f.lit) for (k in 0..4) p.rect(WindowGold.copy(alpha = 0.3f), -12f, 20f + k * 20f, 12f, 21.4f + k * 20f)
    p.facade(f, -12f, 13f, 17f, 114f, 7, 28, Color(0xFFB5EAFF), 4f)
    p.line(f.far, 7f, 15f, 7f, 116f, 2f)
    p.rect(if (f.lit) Color(0xFF91CBFF) else f.far, -9f, 118f, 9f, 121f)
}

private fun junk(p: Pen, f: Frame, c: Color) {
    p.fill(f.near) { m(-23f, 11f); q(0f, 4f, 24f, 12f); l(18f, 2f); l(-17f, 2f); z() }
    for (i in 0..2) {
        val x = -15f + i * 13f
        val h = listOf(34f, 46f, 39f)[i]
        p.line(c, x, 6f, x, h + 2f, 1f)
        p.fill(Color(0xFFD44832)) {
            m(x - 2f, 11f); l(x, h); q(x + 11f, h - 6f, x + 9f, 14f); z()
        }
        for (k in 1..4) {
            val y = 11f + k * (h - 11f) / 5f
            p.line(f.near, x - 1f, y, x + 9f - k, y + 2f, 0.65f)
        }
    }
}

private fun bankOfChina(p: Pen, f: Frame, c: Color) {
    p.fill(c) {
        m(-14f, 0f); l(-14f, 148f); l(0f, 134f); l(0f, 120f)
        l(14f, 106f); l(14f, 0f); z()
    }
    val trim = if (f.lit) Color(0xFFCCE8FF) else lerp(c, f.near, 0.8f)
    for (i in 0..2) {
        val y = 22f + i * 28f
        p.line(trim, -13f, y, 13f, y + 26f, 1.3f)
        p.line(trim, 13f, y, -13f, y + 26f, 1.3f)
    }
    p.line(trim, -13f, 106f, 0f, 119f, 1.3f)
    p.line(trim, 0f, 119f, -13f, 132f, 1.3f)
    p.line(c, -13f, 147f, -13f, 169f, 1f)
    p.line(c, -5f, 138f, -5f, 164f, 1f)
    for (i in 1..6) p.line(trim.copy(alpha = 0.55f), -13f, 22f + 14f * i, 13f, 22f + 14f * i, 0.8f)
}

private fun petronas(p: Pen, f: Frame, c: Color) {
    val prof = listOf(11f to 0f, 11f to 92f, 9f to 100f, 9f to 120f, 6.5f to 128f, 6.5f to 142f, 4f to 150f, 3f to 166f, 0.8f to 190f)
    p.sym(c, -15f, prof); p.sym(c, 15f, prof)
    val steel = lerp(c, f.near, 0.55f)
    for (x in listOf(-15f, 15f)) {
        for (y in 40..136 step 6) {
            val r = if (y < 94) 11f else if (y < 124) 9f else 6.5f
            p.line(steel, x - r, y.toFloat(), x + r, y.toFloat(), 1.2f)
        }
        p.line(c, x, 58f, 0f, 80f, 1.6f)
    }
    p.rect(c, -6f, 78f, 6f, 84f)
    if (f.lit) { p.dot(WindowGold.copy(alpha = 0.7f), -15f, 190f, 1.2f); p.dot(WindowGold.copy(alpha = 0.7f), 15f, 190f, 1.2f) }
    for (x in listOf(-15f, 15f)) {
        p.facade(f, x - 8f, x + 9f, 32f, 118f, 5, x.toInt(), Color(0xFFBDEEFF), 6f)
        for (side in listOf(-1f, 1f)) p.line(if (f.lit) Color(0xFFD1F2FF) else c,
            x + 8f * side, 40f, x + 5f * side, 142f, 1.1f)
        for (y in 124..148 step 4) p.line(steel, x - 5f, y.toFloat(), x + 5f, y.toFloat(), 1f)
    }
    p.line(steel, -6f, 81f, 6f, 81f, 1f)
}

private fun menaraKl(p: Pen, f: Frame, c: Color) {
    p.sym(c, 0f, listOf(3.4f to 0f, 1.6f to 92f))
    p.oval(c, 0f, 98f, 7.5f, 4.6f)
    p.line(c, 0f, 91f, 0f, 142f, 1.1f)
    if (f.lit) p.dot(Beacon.copy(alpha = 0.8f), 0f, 142f, 1.3f)
    p.line(if (f.lit) WindowGold else f.far, -7f, 98f, 7f, 98f, 1.7f)
    p.oval(c, 0f, 105f, 5f, 1.5f)
}

private fun orientalPearl(p: Pen, f: Frame, c: Color) {
    val glow = if (f.lit) Color(0xFFFF8AC8) else lerp(c, Color(0xFFD35375), 0.6f)
    p.line(c, -14f, 0f, -2f, 48f, 2.2f); p.line(c, 14f, 0f, 2f, 48f, 2.2f); p.line(c, 0f, 0f, 0f, 48f, 2.2f)
    p.dot(glow, 0f, 54f, 11f)
    p.rect(c, -1.6f, 62f, 1.6f, 96f)
    p.dot(glow, 0f, 100f, 7.5f)
    p.line(c, 0f, 106f, 0f, 142f, 1.2f); p.dot(glow, 0f, 126f, 2.6f)
    for ((y, r) in listOf(54f to 11f, 100f to 7.5f)) {
        p.oval(f.far, 0f, y, r, 2.2f)
        p.oval(Color.White.copy(alpha = 0.43f), -r * 0.35f, y + r * 0.45f, r * 0.35f, 1.6f)
        for (i in -2..2) p.dot(glow, i * r * 0.36f, y, 0.8f)
    }
    for (x in listOf(-3f, 3f)) p.line(c, x, 62f, x, 96f, 1.3f)
}

private fun worldFinancialCenter(p: Pen, f: Frame, c: Color) {
    p.fill(c) { m(-17f, 0f); l(-10f, 161f); l(10f, 161f); l(17f, 0f); z() }
    p.fill(f.far) { m(-5f, 139f); l(-8f, 158f); l(8f, 158f); l(5f, 139f); z() }
    p.facade(f, -9f, 10f, 20f, 135f, 6, 29, Color(0xFFA5E9FF))
    for (side in listOf(-1f, 1f)) p.line(if (f.lit) Color(0xFF90D8FF) else f.far,
        side * 12f, 30f, side * 7f, 139f, 1.2f)
}

private fun shanghaiTower(p: Pen, f: Frame, c: Color) {
    p.fill(c) {
        m(-15f, 0f); q(-16f, 74f, -10f, 130f); q(-7f, 158f, -11f, 199f)
        q(-3f, 207f, 10f, 202f); q(16f, 144f, 12f, 103f); l(16f, 0f); z()
    }
    p.fill(lerp(c, f.near, 0.6f)) {
        m(-15f, 0f); c(-14f, 115f, 15f, 124f, 10f, 202f)
        q(16f, 144f, 12f, 103f); l(16f, 0f); z()
    }
    p.stroke(if (f.lit) Color(0xFF9FD8FF) else c, 1.6f) {
        m(-10f, 194f); q(0f, 201f, 10f, 197f)
    }
    for (i in 6..38) {
        val y = i * 5f
        val left = if (y > 120f) -8f else -10f
        val light = if (f.lit && i % 4 == 1) Color(0xFF93D8FF) else f.far
        p.line(light, left, y, 9f, y + 2f, 1f)
    }
    p.stroke(lerp(c, Color.White, 0.55f), 1.2f) { m(-14f, 23f); c(-10f, 110f, 15f, 124f, 10f, 202f) }
}

// ---- Europe and the Americas -------------------------------------------------------------------

private fun blueMosque(p: Pen, f: Frame, c: Color) {
    p.rect(c, -44f, 0f, 44f, 28f)
    p.fill(c) { m(-24f, 28f); q(0f, 82f, 24f, 28f); z() }
    for (sx in listOf(-1f, 1f)) {
        p.fill(c) { m(sx * 24f, 26f); q(sx * 34f, 54f, sx * 44f, 28f); z() }
        p.fill(c) { m(sx * 4f, 26f); q(sx * 14f, 52f, sx * 24f, 28f); z() }
    }
    for (mx in listOf(-56f, 56f)) {
        p.rect(c, mx - 2f, 0f, mx + 2f, 70f); p.rect(c, mx - 3.6f, 54f, mx + 3.6f, 57f)
        p.fill(c) { m(mx - 2.6f, 70f); l(mx + 2.6f, 70f); l(mx, 92f); z() }
    }
    p.arcade(f, -39f, 12f, 14, 6f, 12f)
    p.arcade(f, -15f, 30f, 7, 5f, 8f)
    for (i in -2..2) p.stroke(f.far, 0.8f) { m(i * 9f, 39f); q(i * 6f, 52f, 0f, 55f) }
    p.line(c, 0f, 54f, 0f, 63f, 1f)
    p.dot(WindowGold, 0f, 63f, 1.2f)
    for (x in listOf(-40f, 40f, -69f, 69f)) {
        val h = if (x * x > 2000f) 51f else 62f
        p.rect(c, x - 1.5f, 0f, x + 1.5f, h)
        p.line(c, x - 3f, h - 7f, x + 3f, h - 7f, 2f)
        p.fill(c) { m(x - 2f, h); l(x, h + 16f); l(x + 2f, h); z() }
    }
}

private fun galataTower(p: Pen, f: Frame, c: Color) {
    p.rect(c, -8f, 0f, 8f, 56f); p.rect(c, -10.5f, 54f, 10.5f, 60f)
    p.rect(c, -8.5f, 60f, 8.5f, 68f)
    p.fill(c) { m(-9.5f, 68f); l(9.5f, 68f); l(0f, 92f); z() }
    if (f.lit) p.rect(WindowGold.copy(alpha = 0.7f), -6f, 61f, 6f, 66f)
    p.arcade(f, -6f, 60f, 4, 4f, 6f)
    for (i in 0..3) p.arcade(f, -5f, 16f + i * 10f, 3, 5f, 5f)
    p.line(f.far, -9f, 55f, 9f, 55f, 1.3f)
}

private fun goldenGate(p: Pen, f: Frame, c: Color) {
    val red = lerp(c, Color(0xFFDD5033), 0.82f)
    for (x in listOf(-50f, 50f)) {
        p.rect(red, x - 4f, 0f, x - 1.2f, 112f); p.rect(red, x + 1.2f, 0f, x + 4f, 112f)
        for (y in listOf(38f, 68f, 98f)) p.rect(red, x - 4f, y, x + 4f, y + 3f)
    }
    p.rect(red, -128f, 22f, 128f, 25.5f)
    for (i in -15..15) p.line(red, i * 8f, 19f, i * 8f + 4f, 22f, 0.8f)
    p.line(red, -128f, 19f, 128f, 19f, 1f)
    p.stroke(red, 1.3f) { m(-50f, 112f); q(0f, -52f, 50f, 112f) }
    p.stroke(red, 1.3f) { m(-128f, 26f); q(-85f, 56f, -50f, 112f) }
    p.stroke(red, 1.3f) { m(128f, 26f); q(85f, 56f, 50f, 112f) }
    for (side in listOf(-1f, 1f)) {
        for (i in 1..12) {
            val t = i / 13f
            val x = side * (128f - 86f * t + 8f * t * t)
            p.line(red, x, 25.5f, x, 26f + 60f * t + 26f * t * t, 0.55f)
        }
        if (f.lit) p.dot(Beacon, side * 50f, 112f, 1.5f)
    }
    if (f.lit) for (i in -15..15) p.dot(WindowGold, i * 8f, 26f, 0.8f)
    for (k in -9..9) {
        val x = k * 5.2f; val t = (x + 50f) / 100f
        val y = 112f * (1 - t) * (1 - t) + 2f * -52f * t * (1 - t) + 112f * t * t
        p.line(red, x, 25.5f, x, y, 0.5f)
    }
}

private fun transamerica(p: Pen, f: Frame, c: Color) {
    p.sym(c, 0f, listOf(14f to 0f, 1.8f to 130f))
    for (side in listOf(-1f, 1f)) {
        p.fill(c) {
            m(side * 8f, 52f); l(side * 12f, 59f); l(side * 12f, 91f)
            l(side * 4f, 99f); l(side * 4f, 52f); z()
        }
    }
    p.line(c, 0f, 130f, 0f, 152f, 1.1f)
    for (i in 5..20) {
        val y = i * 6f
        val r = 13f - y * 0.09f
        p.line(if (f.lit && i % 3 == 0) WindowGold else f.far, -r, y, r, y, 1.1f)
    }
    p.line(f.far, 0f, 23f, 0f, 125f, 1f)
}

private fun rogersCentre(p: Pen, f: Frame, c: Color) {
    p.rect(c, -62f, 0f, 62f, 40f)
    p.fill(c) { m(-62f, 40f); c(-49f, 78f, 49f, 78f, 62f, 40f); z() }
    val seam = lerp(c, f.near, 0.65f)
    for (side in listOf(-1f, 1f)) {
        p.stroke(seam, 1.5f) { m(side * 38f, 40f); q(side * 35f, 59f, side * 16f, 67f) }
    }
    p.line(seam, -62f, 40f, 62f, 40f, 2f)
    for (x in -55..55 step 5) {
        p.line(if (f.lit) WindowGold else seam, x.toFloat(), 30f, x.toFloat(), 36f, 2f)
    }
    for (i in -2..2) p.stroke(seam, 0.9f) {
        m(i * 12f, 40f); q(i * 10f, 59f, i * 5f, 68f)
    }
    p.facade(f, -57f, 58f, 11f, 28f, 20, 61)
}

private fun cnTower(p: Pen, f: Frame, c: Color) {
    p.sym(c, 0f, listOf(4.6f to 0f, 2f to 116f, 1.6f to 132f))
    p.oval(c, 0f, 118f, 11f, 5.2f)
    p.line(if (f.lit) Beacon else f.far, -10f, 118f, 10f, 118f, 1.8f)
    p.oval(c, 0f, 132f, 3.4f, 3f)
    p.line(c, 0f, 134f, 0f, 200f, 1.3f)
    if (f.lit) p.dot(Beacon.copy(alpha = 0.85f), 0f, 200f, 1.5f)
    p.line(f.far, 1f, 18f, 0f, 112f, 1.4f)
    for (y in 146..183 step 9) p.line(Beacon, 0f, y.toFloat(), 0f, y + 4f, 1.5f)
    p.line(c, -7f, 112f, 7f, 112f, 2f)
}
// ---------------------------------------------------------------------------------------------
// The skylines
// ---------------------------------------------------------------------------------------------

object Skylines {
    /** The original procedural city, kept for any place without authored art. */
    val Generic: Skyline = object : Skyline {
        override val id = "generic"
        override fun draw(s: DrawScope, f: Frame) {
            val far = Look(20f, 44f, listOf(Roof.Flat, Roof.Slant, Roof.Spire, Roof.Setback, Roof.Tank, Roof.Flat))
            val near = Look(24f, 52f, listOf(Roof.Flat, Roof.Tank, Roof.Slant, Roof.Flat, Roof.Mansard))
            with(s) {
                fillerLayer(f, 100, f.far, 40f, 112f, 14f, far)
                fillerLayer(f, 200, f.near, 14f, 50f, 30f, near)
            }
        }
    }
    private val SingaporeBay: Skyline = MarinaBay

    private val SingaporeHeartland: Skyline = Composed(
        "singapore-heartland",
        Look(62f, 92f, listOf(Roof.Slab, Roof.Slab, Roof.Slab, Roof.Setback)), 88f..132f,
        Look(30f, 54f, listOf(Roof.Flat)), 10f..26f,
        emptyList(),
        nearExtra = { s, f ->
            // rain trees at the foot of the blocks
            var x = -10f * f.d + f.shift * 34f * f.d
            var i = 0
            while (x < s.size.width + 30f * f.d) {
                val w = (34f + hash(i, 71) * 30f) * f.d
                val h = (22f + hash(i, 72) * 18f) * f.d
                s.drawRect(f.near, Offset(x + w / 2f - 1.6f * f.d, f.baseY - h), Size(3.2f * f.d, h))
                s.drawOval(f.near, Offset(x, f.baseY - h * 1.35f), Size(w, h * 0.95f))
                x += w * (0.7f + hash(i, 73) * 0.5f)
                i++
            }
        },
    )

    private val Tokyo: Skyline = Composed(
        "tokyo",
        Look(22f, 46f, listOf(Roof.Spire, Roof.Flat, Roof.Slant, Roof.Setback)), 46f..104f,
        Look(24f, 52f, listOf(Roof.Flat, Roof.Tank, Roof.Flat)), 24f..70f,
        listOf(0.30f to scaled(1.23f, ::tokyoTower), 0.74f to ::tokyoSkytree, 0.51f to ::pagoda),
        trees = true, ridgeHeight = 100f,
    )

    private val London: Skyline = Composed(
        "london",
        Look(26f, 54f, listOf(Roof.Flat, Roof.Mansard, Roof.Setback, Roof.Flat)), 18f..56f,
        Look(26f, 56f, listOf(Roof.Flat)), 4f..9f,
        listOf(
            0.28f to ::parliament, 0.13f to ::elizabethTower, 0.52f to scaled(1.35f, ::theGherkin), 0.66f to ::theShard, 0.86f to ::londonEye,
        ),
        water = 26f, accent = Color(0xFFFFB674),
    )

    private val NewYork: Skyline = Composed(
        "new-york",
        Look(24f, 50f, listOf(Roof.Setback, Roof.Tank, Roof.Flat, Roof.Slant)), 70f..140f,
        Look(26f, 54f, listOf(Roof.Flat, Roof.Tank, Roof.Flat)), 12f..42f,
        listOf(0.22f to ::oneWorldTrade, 0.50f to scaled(1.12f, ::chryslerBuilding), 0.76f to scaled(1.35f, ::empireState)),
        water = 24f,
    )

    private val Paris: Skyline = Composed(
        "paris",
        Look(30f, 58f, listOf(Roof.Mansard)), 40f..70f,
        Look(30f, 62f, listOf(Roof.Flat)), 4f..12f,
        listOf(0.24f to scaled(1.25f, ::sacreCoeur), 0.70f to scaled(1.26f, ::eiffelTower)),
        trees = true,
    )

    private val Sydney: Skyline = Composed(
        "sydney",
        Look(22f, 48f, listOf(Roof.Flat, Roof.Slant, Roof.Setback)), 30f..72f,
        Look(26f, 56f, listOf(Roof.Flat)), 3f..7f,
        listOf(0.245f to ::harbourBridge, 0.52f to ::sydneyTower, 0.75f to scaled(1.55f, ::operaHouse)),
        water = 35f, accent = Color(0xFFBFEAFF),
    )

    private val Amritsar: Skyline = Composed(
        "amritsar",
        Look(22f, 46f, listOf(Roof.Flat, Roof.Mansard, Roof.Tank, Roof.Flat)), 30f..70f,
        Look(24f, 50f, listOf(Roof.Flat)), 2f..4f,
        listOf(0.14f to scaled(1.5f, ::babaAtal), 0.60f to scaled(1.95f, ::harmandirSahib)),
        water = 34f, accent = Color(0xFFFFBE45),
    )

    private val Delhi: Skyline = Composed(
        "delhi",
        Look(24f, 52f, listOf(Roof.Flat, Roof.Tank, Roof.Setback, Roof.Flat)), 36f..82f,
        Look(26f, 54f, listOf(Roof.Flat, Roof.Tank)), 4f..18f,
        listOf(0.24f to scaled(1.7f, ::qutubMinar), 0.60f to scaled(1.7f, ::indiaGate)),
        trees = true,
    )

    private val Mumbai: Skyline = Composed(
        "mumbai",
        Look(26f, 54f, listOf(Roof.Slab, Roof.Setback, Roof.Flat, Roof.Tank)), 22f..56f,
        Look(26f, 56f, listOf(Roof.Flat)), 2f..6f,
        listOf(0.30f to ::seaLink, 0.76f to scaled(2.1f, ::gatewayOfIndia)),
        water = 28f,
    )

    private val Dubai: Skyline = Composed(
        "dubai",
        Look(20f, 40f, listOf(Roof.Spire, Roof.Slant, Roof.Setback, Roof.Flat)), 46f..108f,
        Look(24f, 50f, listOf(Roof.Flat, Roof.Slant)), 12f..28f,
        listOf(0.28f to scaled(1.3f, ::burjAlArab), 0.60f to scaled(0.92f, ::burjKhalifa)),
        water = 21f, accent = Color(0xFFA4DDFF),
    )

    private val HongKong: Skyline = Composed(
        "hong-kong",
        Look(20f, 40f, listOf(Roof.Slab, Roof.Flat, Roof.Setback, Roof.Spire)), 70f..132f,
        Look(24f, 48f, listOf(Roof.Slab, Roof.Flat)), 15f..42f,
        listOf(0.22f to ::bankOfChina, 0.67f to scaled(1.32f, ::iccTower)),
        water = 27f, ridgeHeight = 167f, accent = Color(0xFFFF88B4),
        nearExtra = { s, f ->
            junk(Pen(s, s.size.width * 0.44f + f.shift * 34f * f.d, f.baseY - 5f * f.d, f.d), f, f.near)
        },
    )

    private val KualaLumpur: Skyline = Composed(
        "kuala-lumpur",
        Look(20f, 42f, listOf(Roof.Spire, Roof.Setback, Roof.Flat, Roof.Slant)), 46f..108f,
        Look(24f, 50f, listOf(Roof.Flat, Roof.Slab)), 14f..44f,
        listOf(0.18f to ::menaraKl, 0.55f to ::petronas),
        trees = true, ridgeHeight = 107f,
    )

    private val Shanghai: Skyline = Composed(
        "shanghai",
        Look(20f, 42f, listOf(Roof.Spire, Roof.Setback, Roof.Flat, Roof.Slant)), 50f..112f,
        Look(24f, 50f, listOf(Roof.Flat, Roof.Slab)), 14f..44f,
        listOf(0.26f to scaled(1.22f, ::orientalPearl), 0.62f to ::shanghaiTower, 0.78f to ::worldFinancialCenter),
        water = 23f, accent = Color(0xFFFF91D3),
    )

    private val Istanbul: Skyline = Composed(
        "istanbul",
        Look(26f, 52f, listOf(Roof.Flat, Roof.Mansard, Roof.Tank)), 28f..58f,
        Look(26f, 54f, listOf(Roof.Flat)), 4f..9f,
        listOf(0.20f to scaled(1.6f, ::galataTower), 0.56f to scaled(1.5f, ::blueMosque)),
        water = 26f, ridgeHeight = 76f,
    )

    private val SanFrancisco: Skyline = Composed(
        "san-francisco",
        Look(24f, 50f, listOf(Roof.Flat, Roof.Mansard, Roof.Slant)), 26f..62f,
        Look(26f, 54f, listOf(Roof.Flat)), 3f..7f,
        listOf(0.34f to ::goldenGate, 0.74f to ::transamerica),
        water = 28f, ridgeHeight = 90f, accent = Color(0xFFFF8562),
    )

    private val Toronto: Skyline = Composed(
        "toronto",
        Look(22f, 46f, listOf(Roof.Flat, Roof.Setback, Roof.Slab)), 30f..92f,
        Look(24f, 52f, listOf(Roof.Flat)), 5f..10f,
        listOf(0.30f to ::cnTower, 0.54f to ::rogersCentre),
        water = 29f, accent = Color(0xFFFF6262),
    )
    fun byId(id: String?): Skyline? = id?.let { all[it] }
    val ids: List<String> get() = all.keys.toList()

    /** A city a place can belong to: anything within [radiusKm] of its centre takes that skyline. */
    private class Anchor(val lat: Double, val lon: Double, val radiusKm: Double, val skyline: Skyline)

    private fun town(
        id: String, lat: Double, lon: Double, radius: Double, art: (Pen, Frame, Color) -> Unit,
    ) = Anchor(lat, lon, radius, Composed(
        "singapore-$id",
        Look(46f, 74f, listOf(Roof.Slab, Roof.Slab, Roof.Flat)), 26f..68f,
        Look(28f, 58f, listOf(Roof.Flat)), 5f..14f,
        listOf(0.5f to art),
    ))

    private val anchors = listOf(
        town("jurong", 1.338, 103.73, 3.00, ::chineseGarden),
        town("changi", 1.36, 103.989, 3.80, ::changi),
        town("bishan", 1.351, 103.849, 1.65, ::skyHabitat),
        town("kallang", 1.304, 103.875, 2.00, ::nationalStadium),
        town("sentosa", 1.251, 103.82, 2.35, ::sentosa),
        town("punggol", 1.405, 103.906, 2.60, ::punggol),
        town("toa-payoh", 1.332, 103.85, 1.65, ::dragonPlayground),
        Anchor(1.2830, 103.8600, 5.0, SingaporeBay),     // Marina Bay, the CBD, Orchard, Bugis
        Anchor(35.6762, 139.6503, 50.0, Tokyo),
        Anchor(51.5072, -0.1276, 40.0, London),
        Anchor(40.7128, -74.0060, 45.0, NewYork),
        Anchor(48.8566, 2.3522, 35.0, Paris),
        Anchor(-33.8688, 151.2093, 40.0, Sydney),
        Anchor(31.6340, 74.8723, 25.0, Amritsar),
        Anchor(28.6139, 77.2090, 40.0, Delhi),
        Anchor(19.0760, 72.8777, 40.0, Mumbai),
        Anchor(25.2048, 55.2708, 40.0, Dubai),
        Anchor(22.3193, 114.1694, 30.0, HongKong),
        Anchor(3.1390, 101.6869, 35.0, KualaLumpur),
        Anchor(31.2304, 121.4737, 45.0, Shanghai),
        Anchor(41.0082, 28.9784, 40.0, Istanbul),
        Anchor(37.7749, -122.4194, 30.0, SanFrancisco),
        Anchor(43.6532, -79.3832, 35.0, Toronto),
    )

    private val all = (listOf(Generic, SingaporeHeartland) + anchors.map { it.skyline }).associateBy { it.id }

    private fun km(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val p1 = Math.toRadians(lat1); val p2 = Math.toRadians(lat2)
        val dp = p2 - p1; val dl = Math.toRadians(lon2 - lon1)
        val a = Math.sin(dp / 2).let { it * it } + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2).let { it * it }
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    fun forLocation(lat: Double, lon: Double): Skyline {
        anchors.filter { km(lat, lon, it.lat, it.lon) <= it.radiusKm }
            .minByOrNull { km(lat, lon, it.lat, it.lon) }?.let { return it.skyline }
        // the rest of the island: heartland blocks
        if (lat in 1.15..1.50 && lon in 103.55..104.10) return SingaporeHeartland
        return Generic
    }

    fun forPlace(p: Place): Skyline {
        // City searches sometimes point at the island's centre rather than the waterfront.
        if (p.id != uk.sume.brolly.data.Locator.HERE_ID && p.name.trim().equals("Singapore", ignoreCase = true) &&
            p.lat in 1.15..1.50 && p.lon in 103.55..104.10
        ) return SingaporeBay
        return forLocation(p.lat, p.lon)
    }
}
