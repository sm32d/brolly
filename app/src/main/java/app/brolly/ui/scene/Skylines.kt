package app.brolly.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import app.brolly.data.Place
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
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
    val cols = max(2, (bw / (colW * d)).toInt())
    val rows = max(2, (bh / (rowH * d)).toInt())
    for (cx in 0 until cols) for (ry in 0 until rows) {
        val on = hash(cx + ry * 7 + key, 53)
        if (on > thr) {
            val tw = 0.55f + 0.45f * (0.5f + 0.5f * sin(f.t * 0.7f + on * 40f))
            drawRect(WindowGold.copy(alpha = 0.55f * tw), Offset(x + 4f * d + cx * colW * d, top + 6f * d + ry * rowH * d), Size(w * d, h * d))
        }
    }
}

private fun DrawScope.block(f: Frame, x: Float, bw: Float, bh: Float, roof: Roof, color: Color, i: Int, seed: Int) {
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
    if (f.lit && bw > 20f * d) {
        if (roof == Roof.Slab) windows(f, x, top, bw, bh, 8f, 6.6f, i * 31 + seed, 0.62f, 3.4f, 3.6f)
        else windows(f, x, top, bw, bh, 9f, 13f, i * 31 + seed, 0.72f, 4f, 6f)
    }
}

private fun DrawScope.fillerLayer(f: Frame, seed: Int, color: Color, minH: Float, maxH: Float, parallax: Float, look: Look) {
    val d = f.d
    var x = -20f * d + f.shift * parallax * d
    var i = 0
    while (x < size.width + 40f * d) {
        val bw = (look.wMin + hash(i + seed, 51) * (look.wMax - look.wMin)) * d
        val bh = (minH + hash(i + seed, 52) * (maxH - minH)) * d
        val roof = look.roofs[(hash(i + seed, 55) * look.roofs.size).toInt().coerceIn(0, look.roofs.size - 1)]
        block(f, x, bw, bh, roof, color, i, seed)
        x += bw + (2f + hash(i + seed, 54) * 6f) * d
        i++
    }
}

private fun landmarkColor(f: Frame) = lerp(f.far, Color.White, 0.13f)

/** Standard recipe: far filler, landmarks on the far parallax, near filler overlapping their feet. */
private class Composed(
    override val id: String,
    private val farLook: Look, private val farH: ClosedFloatingPointRange<Float>,
    private val nearLook: Look, private val nearH: ClosedFloatingPointRange<Float>,
    private val landmarks: List<Pair<Float, (Pen, Frame, Color) -> Unit>>,
    private val nearExtra: ((DrawScope, Frame) -> Unit)? = null,
) : Skyline {
    override fun draw(s: DrawScope, f: Frame) {
        with(s) {
            fillerLayer(f, 100, f.far, farH.start, farH.endInclusive, 14f, farLook)
            val lc = landmarkColor(f)
            for ((frac, art) in landmarks) art(Pen(s, size.width * frac + f.shift * 14f * f.d, f.baseY, f.d), f, lc)
            fillerLayer(f, 200, f.near, nearH.start, nearH.endInclusive, 30f, nearLook)
        }
        nearExtra?.invoke(s, f)
    }
}

// ---------------------------------------------------------------------------------------------
// Landmarks. Units are layout units, origin at the landmark's centre on the ground, y up.
// ---------------------------------------------------------------------------------------------

private fun marinaBaySands(p: Pen, f: Frame, c: Color) {
    for ((cx, lean) in listOf(-38f to 5f, 0f to 0f, 38f to -5f)) {
        p.fill(c) { m(cx - 8, 0f); l(cx + 8, 0f); l(cx + 8 + lean, 118f); l(cx - 8 + lean, 118f); z() }
    }
    // the SkyPark: a long deck with its curved cantilever
    p.fill(c) { m(-68f, 116f); l(46f, 116f); q(66f, 116f, 84f, 135f); q(60f, 127f, 44f, 126f); l(-68f, 126f); z() }
    if (f.lit) for (k in 0..6) p.dot(WindowGold.copy(alpha = 0.7f), -56f + k * 15f, 121f, 0.9f)
}

private fun singaporeFlyer(p: Pen, f: Frame, c: Color) {
    p.ring(c, 0f, 46f, 36f, 1.8f)
    for (k in 0 until 6) {
        val a = k * PI.toFloat() / 6f
        p.line(c, -cos(a) * 36f, 46f - sin(a) * 36f, cos(a) * 36f, 46f + sin(a) * 36f, 0.8f)
    }
    for (k in 0 until 14) {
        val a = k * 2f * PI.toFloat() / 14f
        p.dot(c, cos(a) * 36f, 46f + sin(a) * 36f, 1.9f)
    }
    p.line(c, -17f, 0f, 0f, 46f, 2.6f); p.line(c, 17f, 0f, 0f, 46f, 2.6f)
}

private fun artScienceLotus(p: Pen, f: Frame, c: Color) {
    p.fill(c) { m(-15f, 0f); q(0f, 18f, 15f, 0f); z() }
    for (deg in listOf(-62f, -31f, 0f, 31f, 62f)) {
        val a = deg * PI.toFloat() / 180f
        val tx = sin(a) * 30f
        val ty = 8f + cos(a) * 24f
        p.fill(c) { m(-3.2f, 6f); l(3.2f, 6f); l(tx, ty); z() }
    }
}

private fun superTree(p: Pen, f: Frame, c: Color, x: Float, h: Float) {
    p.fill(c) { m(x - 2.8f, 0f); l(x + 2.8f, 0f); l(x + 1.2f, h); l(x - 1.2f, h); z() }
    p.fill(c) { m(x - 19f, h + 14f); q(x, h - 12f, x + 19f, h + 14f); q(x, h + 5f, x - 19f, h + 14f); z() }
    if (f.lit) p.dot(Color(0xFF8CF0C0).copy(alpha = 0.55f), x, h + 5f, 1.6f)
}

private fun elizabethTower(p: Pen, f: Frame, c: Color) {
    p.rect(c, -9f, 0f, 9f, 84f)
    p.rect(c, -11f, 84f, 11f, 100f)
    p.fill(c) { m(-10f, 100f); l(10f, 100f); l(1.2f, 130f); l(-1.2f, 130f); z() }
    p.line(c, 0f, 128f, 0f, 140f, 1.2f)
    for (sx in listOf(-11f, 11f)) p.fill(c) { m(sx - 1.8f, 100f); l(sx + 1.8f, 100f); l(sx, 108f); z() }
    if (f.lit) p.dot(WindowGold.copy(alpha = 0.8f), 0f, 92f, 4.2f)
}

private fun parliament(p: Pen, f: Frame, c: Color) {
    p.rect(c, -58f, 0f, 58f, 30f)
    var x = -54f
    while (x < 56f) { p.fill(c) { m(x - 2.4f, 30f); l(x + 2.4f, 30f); l(x, 40f); z() }; x += 12f }
    p.rect(c, 30f, 30f, 44f, 62f)
    p.fill(c) { m(28f, 62f); l(46f, 62f); l(37f, 78f); z() }
}

private fun theShard(p: Pen, f: Frame, c: Color) {
    p.fill(c) { m(-15f, 0f); l(15f, 0f); l(5f, 112f); l(2.4f, 150f); l(0.6f, 172f); l(-1.4f, 150f); l(-5f, 116f); z() }
    p.line(Color.White.copy(alpha = 0.10f), 1f, 6f, 1.2f, 160f, 0.8f)
}

private fun theGherkin(p: Pen, f: Frame, c: Color) {
    p.fill(c) { m(-7f, 0f); c(-16f, 18f, -14f, 50f, 0f, 74f); c(14f, 50f, 16f, 18f, 7f, 0f); z() }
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
}

private fun tokyoTower(p: Pen, f: Frame, c: Color) {
    val col = if (f.lit) Color(0xFFFF8A4A).copy(alpha = 0.92f) else c
    fun w(y: Float) = 17f - 14.5f * y / 100f
    p.line(col, -17f, 0f, -2.5f, 100f, 2.2f); p.line(col, 17f, 0f, 2.5f, 100f, 2.2f)
    for (i in 0 until 6) {
        val y0 = i * 16.6f; val y1 = (i + 1) * 16.6f
        p.line(col, -w(y0), y0, w(y1), y1, 0.9f); p.line(col, w(y0), y0, -w(y1), y1, 0.9f)
    }
    p.rect(col, -w(46f) - 3.5f, 44f, w(46f) + 3.5f, 49f)
    p.rect(col, -w(72f) - 2.5f, 72f, w(72f) + 2.5f, 76f)
    p.line(col, 0f, 100f, 0f, 138f, 1.6f)
    p.line(col, 0f, 126f, 0f, 150f, 0.9f)
}

private fun tokyoSkytree(p: Pen, f: Frame, c: Color) {
    p.fill(c) { m(-10f, 0f); l(10f, 0f); l(3f, 112f); l(-3f, 112f); z() }
    p.rect(c, -3f, 110f, 3f, 120f)
    p.rect(c, -10.5f, 120f, 10.5f, 126f)
    p.rect(c, -8f, 136f, 8f, 141f)
    p.fill(c) { m(-2f, 141f); l(2f, 141f); l(0.5f, 196f); l(-0.5f, 196f); z() }
    if (f.lit) { p.dot(Color(0xFF9FD8FF).copy(alpha = 0.8f), 0f, 123f, 1.4f); p.dot(Beacon.copy(alpha = 0.8f), 0f, 196f, 1.4f) }
}

private fun empireState(p: Pen, f: Frame, c: Color) {
    p.rect(c, -22f, 0f, 22f, 48f); p.rect(c, -17f, 48f, 17f, 72f); p.rect(c, -12f, 72f, 12f, 92f); p.rect(c, -7f, 92f, 7f, 104f)
    p.fill(c) { m(-4f, 104f); l(4f, 104f); l(0.8f, 124f); l(-0.8f, 124f); z() }
    p.line(c, 0f, 122f, 0f, 142f, 1.5f)
    if (f.lit) p.rect(Color(0xFFFFB27A).copy(alpha = 0.6f), -5f, 94f, 5f, 103f)
}

private fun oneWorldTrade(p: Pen, f: Frame, c: Color) {
    p.fill(c) { m(-13f, 0f); l(13f, 0f); l(10f, 134f); l(0f, 152f); l(-10f, 134f); z() }
    p.line(c, 0f, 150f, 0f, 194f, 1.5f)
    if (f.lit) p.dot(Color(0xFFFFFFFF).copy(alpha = 0.8f), 0f, 194f, 1.5f)
}

private fun chryslerBuilding(p: Pen, f: Frame, c: Color) {
    p.rect(c, -11f, 0f, 11f, 82f)
    p.fill(c) { m(-11f, 82f); l(11f, 82f); l(11f, 96f); q(8f, 114f, 0f, 130f); q(-8f, 114f, -11f, 96f); z() }
    p.line(c, 0f, 128f, 0f, 152f, 1.4f)
    if (f.lit) p.fill(Color(0xFFDDE8FF).copy(alpha = 0.55f)) { m(-9f, 98f); q(0f, 80f, 9f, 98f); q(5f, 112f, 0f, 124f); q(-5f, 112f, -9f, 98f); z() }
}

private fun eiffelTower(p: Pen, f: Frame, c: Color) {
    p.fill(c) {
        m(-25f, 0f); c(-16f, 36f, -9.5f, 72f, -4.8f, 108f); l(-1.5f, 130f); l(-0.6f, 152f)
        l(0.6f, 152f); l(1.5f, 130f); l(4.8f, 108f); c(9.5f, 72f, 16f, 36f, 25f, 0f)
        l(16f, 0f); q(0f, 27f, -16f, 0f); z()
    }
    p.rect(c, -19.5f, 36f, 19.5f, 40.5f); p.rect(c, -11.5f, 75f, 11.5f, 79f); p.rect(c, -6.5f, 104f, 6.5f, 107f)
    if (f.lit) {
        val tw = 0.55f + 0.45f * (0.5f + 0.5f * sin(f.t * 3.1f))
        for (k in 0..9) p.dot(WindowGold.copy(alpha = 0.55f * tw), -10f + k * 2.2f, 24f + (k % 3) * 18f, 0.7f)
        p.dot(WindowGold.copy(alpha = 0.9f), 0f, 152f, 1.6f)
    }
}

private fun sacreCoeur(p: Pen, f: Frame, c: Color) {
    p.fill(c) { m(-78f, 0f); q(-30f, 28f, 0f, 26f); q(30f, 24f, 78f, 0f); z() }
    p.rect(c, -38f, 22f, 38f, 36f)
    p.fill(c) { m(-14f, 36f); q(-14f, 70f, 0f, 74f); q(14f, 70f, 14f, 36f); z() }
    p.rect(c, -2.4f, 72f, 2.4f, 84f); p.fill(c) { m(-3f, 84f); q(0f, 92f, 3f, 84f); z() }
    for (sx in listOf(-27f, 27f)) p.fill(c) { m(sx - 8f, 34f); q(sx - 8f, 54f, sx, 56f); q(sx + 8f, 54f, sx + 8f, 34f); z() }
}

private fun operaHouse(p: Pen, f: Frame, c: Color) {
    fun shell(x0: Float, w: Float, h: Float) = p.fill(c) { m(x0, 0f); q(x0 + w * 0.02f, h * 0.82f, x0 + w, h); q(x0 + w * 0.62f, h * 0.42f, x0 + w * 0.96f, 0f); z() }
    p.rect(c, -42f, 0f, 52f, 6f)
    shell(-36f, 26f, 48f); shell(-20f, 23f, 39f); shell(-5f, 20f, 31f)
    shell(18f, 26f, 32f); shell(32f, 20f, 25f)
    if (f.lit) p.rect(WindowGold.copy(alpha = 0.35f), -42f, 0f, 52f, 2.2f)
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
}

private fun sydneyTower(p: Pen, f: Frame, c: Color) {
    p.rect(c, -2.6f, 0f, 2.6f, 120f)
    p.fill(c) { m(-12f, 120f); l(12f, 120f); l(9f, 138f); l(-9f, 138f); z() }
    p.line(c, 0f, 138f, 0f, 174f, 1.3f)
    if (f.lit) p.rect(WindowGold.copy(alpha = 0.7f), -10f, 124f, 10f, 128f)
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
        p.line(g, x, 52f, x, 57f, 0.8f)
    }
    // the fluted, lotus-shaped dome
    p.rect(g, -17f, 38f, 17f, 41f)
    p.fill(g) { m(-16f, 41f); c(-22f, 46f, -17f, 56f, 0f, 61f); c(17f, 56f, 22f, 46f, 16f, 41f); z() }
    for (k in listOf(-10f, -5f, 0f, 5f, 10f)) p.line(fl, k, 42f, k * 0.45f, 58f, 0.7f)
    p.line(g, 0f, 60f, 0f, 70f, 1.3f); p.dot(g, 0f, 71f, 1.8f)
    if (f.lit) p.rect(WindowGold.copy(alpha = 0.6f), -18f, 8f, 18f, 11f)
}

private fun babaAtal(p: Pen, f: Frame, c: Color) {
    p.rect(c, -10f, 0f, 10f, 20f); p.rect(c, -9f, 20f, 9f, 34f); p.rect(c, -8f, 34f, 8f, 46f)
    p.rect(c, -7f, 46f, 7f, 56f); p.rect(c, -6f, 56f, 6f, 64f)
    p.fill(goldTint(f, c)) { m(-6f, 64f); q(0f, 82f, 6f, 64f); z() }
    p.line(c, 0f, 76f, 0f, 88f, 1.1f)
}

private fun indiaGate(p: Pen, f: Frame, c: Color) {
    p.rect(c, -24f, 0f, -9f, 40f); p.rect(c, 9f, 0f, 24f, 40f)
    p.rect(c, -26f, 38f, 26f, 50f); p.rect(c, -22f, 50f, 22f, 55f)
    p.fill(c) { m(-9f, 40f); q(0f, 52f, 9f, 40f); l(9f, 38f); l(-9f, 38f); z() }
    if (f.lit) p.dot(Color(0xFFFFB27A).copy(alpha = 0.8f), 0f, 22f, 2.6f)
}

private fun qutubMinar(p: Pen, f: Frame, c: Color) {
    for (i in 0..4) {
        val y0 = i * 15f; val w0 = 9f - i * 1.5f; val w1 = w0 - 1.2f
        p.fill(c) { m(-w0, y0); l(w0, y0); l(w1, y0 + 15f); l(-w1, y0 + 15f); z() }
        p.rect(c, -(w1 + 1.8f), y0 + 14f, w1 + 1.8f, y0 + 16.8f)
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
    p.line(c, 0f, 50f, 0f, 58f, 1.1f)
    if (f.lit) p.fill(Color.Black.copy(alpha = 0.35f)) { m(-8f, 0f); l(-8f, 14f); q(0f, 24f, 8f, 14f); l(8f, 0f); z() }
}

private fun seaLink(p: Pen, f: Frame, c: Color) {
    p.rect(c, -110f, 10f, 110f, 14f)
    p.line(c, -6f, 10f, 0f, 96f, 2.6f); p.line(c, 6f, 10f, 0f, 96f, 2.6f)
    for (k in 1..7) {
        p.line(c, 0f, 96f - k * 8f, -k * 14f, 14f, 0.6f)
        p.line(c, 0f, 96f - k * 8f, k * 14f, 14f, 0.6f)
    }
    if (f.lit) p.dot(Beacon.copy(alpha = 0.8f), 0f, 97f, 1.6f)
}

// ---- Gulf, East and South-East Asia -----------------------------------------------------------

private fun burjKhalifa(p: Pen, f: Frame, c: Color) {
    p.sym(c, 0f, listOf(10f to 0f, 10f to 50f, 7.5f to 50f, 7.5f to 90f, 5.5f to 90f, 5.5f to 130f, 3.8f to 130f, 3.8f to 170f, 2f to 170f, 0.8f to 226f))
    if (f.lit) p.dot(WindowGold.copy(alpha = 0.8f), 0f, 226f, 1.3f)
}

private fun burjAlArab(p: Pen, f: Frame, c: Color) {
    p.rect(c, -30f, 0f, 16f, 4f)
    p.fill(c) { m(-16f, 4f); c(-19f, 34f, -9f, 72f, -2f, 98f); l(1f, 98f); c(10f, 70f, 18f, 32f, 16f, 4f); z() }
    p.line(c, -0.5f, 98f, -0.5f, 112f, 1.1f)
}

private fun iccTower(p: Pen, f: Frame, c: Color) {
    p.rect(c, -14f, 0f, 14f, 116f); p.rect(c, -10f, 116f, 10f, 124f)
    p.line(c, -3f, 124f, -3f, 140f, 0.9f); p.line(c, 3f, 124f, 3f, 136f, 0.9f)
    if (f.lit) for (k in 0..4) p.rect(WindowGold.copy(alpha = 0.3f), -12f, 20f + k * 20f, 12f, 21.4f + k * 20f)
}

private fun bankOfChina(p: Pen, f: Frame, c: Color) {
    p.rect(c, -13f, 0f, 13f, 52f)
    p.fill(c) { m(-13f, 52f); l(13f, 52f); l(13f, 76f); z() }
    p.fill(c) { m(-13f, 52f); l(-13f, 92f); l(0f, 52f); z() }
    p.line(c, -13f, 92f, -13f, 112f, 1f); p.line(c, 13f, 76f, 13f, 98f, 1f)
}

private fun petronas(p: Pen, f: Frame, c: Color) {
    val prof = listOf(11f to 0f, 11f to 92f, 9f to 100f, 9f to 120f, 6.5f to 128f, 6.5f to 142f, 4f to 150f, 3f to 166f, 0.8f to 190f)
    p.sym(c, -15f, prof); p.sym(c, 15f, prof)
    p.rect(c, -6f, 78f, 6f, 84f)
    if (f.lit) { p.dot(WindowGold.copy(alpha = 0.7f), -15f, 190f, 1.2f); p.dot(WindowGold.copy(alpha = 0.7f), 15f, 190f, 1.2f) }
}

private fun menaraKl(p: Pen, f: Frame, c: Color) {
    p.sym(c, 0f, listOf(3.4f to 0f, 1.6f to 92f))
    p.oval(c, 0f, 98f, 7.5f, 4.6f)
    p.line(c, 0f, 102f, 0f, 142f, 1.1f)
    if (f.lit) p.dot(Beacon.copy(alpha = 0.8f), 0f, 142f, 1.3f)
}

private fun orientalPearl(p: Pen, f: Frame, c: Color) {
    val glow = if (f.lit) Color(0xFFFF8AC8).copy(alpha = 0.85f) else c
    p.line(c, -14f, 0f, -2f, 48f, 2.2f); p.line(c, 14f, 0f, 2f, 48f, 2.2f); p.line(c, 0f, 0f, 0f, 48f, 2.2f)
    p.dot(glow, 0f, 54f, 11f)
    p.rect(c, -1.6f, 62f, 1.6f, 96f)
    p.dot(glow, 0f, 100f, 7.5f)
    p.line(c, 0f, 106f, 0f, 142f, 1.2f); p.dot(glow, 0f, 126f, 2.6f)
}

private fun shanghaiTower(p: Pen, f: Frame, c: Color) {
    p.sym(c, 0f, listOf(11f to 0f, 10f to 60f, 8f to 120f, 5f to 170f, 2f to 208f, 0.5f to 222f))
    if (f.lit) p.line(Color(0xFF9FD8FF).copy(alpha = 0.35f), -2f, 40f, 0.5f, 200f, 0.9f)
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
}

private fun galataTower(p: Pen, f: Frame, c: Color) {
    p.rect(c, -8f, 0f, 8f, 56f); p.rect(c, -10.5f, 54f, 10.5f, 60f)
    p.rect(c, -8.5f, 60f, 8.5f, 68f)
    p.fill(c) { m(-9.5f, 68f); l(9.5f, 68f); l(0f, 92f); z() }
    if (f.lit) p.rect(WindowGold.copy(alpha = 0.7f), -6f, 61f, 6f, 66f)
}

private fun goldenGate(p: Pen, f: Frame, c: Color) {
    val red = if (f.lit) c else lerp(c, Color(0xFFC0392B), 0.45f)
    for (x in listOf(-50f, 50f)) {
        p.rect(red, x - 4f, 0f, x - 1.2f, 112f); p.rect(red, x + 1.2f, 0f, x + 4f, 112f)
        for (y in listOf(38f, 68f, 98f)) p.rect(red, x - 4f, y, x + 4f, y + 3f)
    }
    p.rect(red, -128f, 22f, 128f, 25.5f)
    p.stroke(red, 1.3f) { m(-50f, 112f); q(0f, -52f, 50f, 112f) }
    p.stroke(red, 1.3f) { m(-128f, 26f); q(-85f, 56f, -50f, 112f) }
    p.stroke(red, 1.3f) { m(128f, 26f); q(85f, 56f, 50f, 112f) }
    for (k in -9..9) {
        val x = k * 5.2f; val t = (x + 50f) / 100f
        val y = 112f * (1 - t) * (1 - t) + 2f * -52f * t * (1 - t) + 112f * t * t
        p.line(red, x, 25.5f, x, y, 0.5f)
    }
}

private fun transamerica(p: Pen, f: Frame, c: Color) {
    p.sym(c, 0f, listOf(14f to 0f, 1.8f to 130f))
    p.rect(c, -20f, 60f, -14f, 96f); p.rect(c, 14f, 60f, 20f, 96f)
    p.line(c, 0f, 130f, 0f, 152f, 1.1f)
}

private fun cnTower(p: Pen, f: Frame, c: Color) {
    p.sym(c, 0f, listOf(4.6f to 0f, 2f to 112f))
    p.oval(c, 0f, 118f, 10f, 4.8f)
    p.oval(c, 0f, 132f, 3.4f, 3f)
    p.line(c, 0f, 134f, 0f, 200f, 1.3f)
    if (f.lit) p.dot(Beacon.copy(alpha = 0.85f), 0f, 200f, 1.5f)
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
    private val SingaporeBay: Skyline = Composed(
        "singapore-bay",
        Look(24f, 52f, listOf(Roof.Slant, Roof.Spire, Roof.Setback, Roof.Flat, Roof.Flat)), 40f..92f,
        Look(26f, 58f, listOf(Roof.Flat, Roof.Setback)), 24f..66f,
        listOf(
            0.13f to ::singaporeFlyer,
            0.37f to ::artScienceLotus,
            0.47f to { p, f, c -> superTree(p, f, c, -8f, 52f); superTree(p, f, c, 14f, 40f) },
            0.68f to ::marinaBaySands,
        ),
    )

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
        listOf(0.30f to ::tokyoTower, 0.74f to ::tokyoSkytree),
    )

    private val London: Skyline = Composed(
        "london",
        Look(26f, 54f, listOf(Roof.Flat, Roof.Mansard, Roof.Setback, Roof.Flat)), 44f..92f,
        Look(26f, 56f, listOf(Roof.Mansard, Roof.Flat)), 20f..52f,
        listOf(
            0.14f to ::elizabethTower, 0.32f to ::parliament, 0.52f to ::theGherkin, 0.66f to ::theShard, 0.88f to ::londonEye,
        ),
    )

    private val NewYork: Skyline = Composed(
        "new-york",
        Look(24f, 50f, listOf(Roof.Setback, Roof.Tank, Roof.Flat, Roof.Slant)), 70f..140f,
        Look(26f, 54f, listOf(Roof.Tank, Roof.Flat, Roof.Tank)), 26f..70f,
        listOf(0.22f to ::oneWorldTrade, 0.50f to ::chryslerBuilding, 0.76f to ::empireState),
    )

    private val Paris: Skyline = Composed(
        "paris",
        Look(30f, 58f, listOf(Roof.Mansard)), 40f..70f,
        Look(30f, 62f, listOf(Roof.Mansard, Roof.Mansard, Roof.Flat)), 18f..44f,
        listOf(0.18f to ::sacreCoeur, 0.70f to ::eiffelTower),
    )

    private val Sydney: Skyline = Composed(
        "sydney",
        Look(22f, 48f, listOf(Roof.Flat, Roof.Slant, Roof.Setback)), 30f..72f,
        Look(26f, 56f, listOf(Roof.Flat)), 8f..24f,
        listOf(0.22f to ::harbourBridge, 0.46f to ::sydneyTower, 0.76f to ::operaHouse),
    )

    private val Amritsar: Skyline = Composed(
        "amritsar",
        Look(22f, 46f, listOf(Roof.Flat, Roof.Mansard, Roof.Tank, Roof.Flat)), 30f..70f,
        Look(24f, 50f, listOf(Roof.Flat, Roof.Mansard, Roof.Tank)), 4f..18f,
        listOf(0.14f to scaled(1.5f, ::babaAtal), 0.60f to scaled(1.5f, ::harmandirSahib)),
    )

    private val Delhi: Skyline = Composed(
        "delhi",
        Look(24f, 52f, listOf(Roof.Flat, Roof.Tank, Roof.Setback, Roof.Flat)), 36f..82f,
        Look(26f, 54f, listOf(Roof.Flat, Roof.Tank)), 4f..18f,
        listOf(0.24f to scaled(1.7f, ::qutubMinar), 0.60f to scaled(1.7f, ::indiaGate)),
    )

    private val Mumbai: Skyline = Composed(
        "mumbai",
        Look(26f, 54f, listOf(Roof.Slab, Roof.Setback, Roof.Flat, Roof.Tank)), 22f..56f,
        Look(26f, 56f, listOf(Roof.Flat, Roof.Tank, Roof.Slab)), 8f..30f,
        listOf(0.30f to ::seaLink, 0.66f to scaled(1.5f, ::gatewayOfIndia)),
    )

    private val Dubai: Skyline = Composed(
        "dubai",
        Look(20f, 40f, listOf(Roof.Spire, Roof.Slant, Roof.Setback, Roof.Flat)), 46f..108f,
        Look(24f, 50f, listOf(Roof.Flat, Roof.Slant)), 12f..40f,
        listOf(0.28f to ::burjAlArab, 0.60f to ::burjKhalifa),
    )

    private val HongKong: Skyline = Composed(
        "hong-kong",
        Look(20f, 40f, listOf(Roof.Slab, Roof.Flat, Roof.Setback, Roof.Spire)), 70f..132f,
        Look(24f, 48f, listOf(Roof.Slab, Roof.Flat)), 24f..70f,
        listOf(0.22f to ::bankOfChina, 0.50f to ::iccTower),
    )

    private val KualaLumpur: Skyline = Composed(
        "kuala-lumpur",
        Look(20f, 42f, listOf(Roof.Spire, Roof.Setback, Roof.Flat, Roof.Slant)), 46f..108f,
        Look(24f, 50f, listOf(Roof.Flat, Roof.Slab)), 14f..44f,
        listOf(0.18f to ::menaraKl, 0.55f to ::petronas),
    )

    private val Shanghai: Skyline = Composed(
        "shanghai",
        Look(20f, 42f, listOf(Roof.Spire, Roof.Setback, Roof.Flat, Roof.Slant)), 50f..112f,
        Look(24f, 50f, listOf(Roof.Flat, Roof.Slab)), 14f..44f,
        listOf(0.26f to ::orientalPearl, 0.62f to ::shanghaiTower),
    )

    private val Istanbul: Skyline = Composed(
        "istanbul",
        Look(26f, 52f, listOf(Roof.Flat, Roof.Mansard, Roof.Tank)), 28f..58f,
        Look(26f, 54f, listOf(Roof.Mansard, Roof.Flat)), 4f..16f,
        listOf(0.20f to scaled(1.6f, ::galataTower), 0.56f to scaled(1.5f, ::blueMosque)),
    )

    private val SanFrancisco: Skyline = Composed(
        "san-francisco",
        Look(24f, 50f, listOf(Roof.Flat, Roof.Mansard, Roof.Slant)), 26f..62f,
        Look(26f, 54f, listOf(Roof.Mansard, Roof.Flat)), 10f..30f,
        listOf(0.34f to ::goldenGate, 0.74f to ::transamerica),
    )

    private val Toronto: Skyline = Composed(
        "toronto",
        Look(22f, 46f, listOf(Roof.Flat, Roof.Setback, Roof.Spire, Roof.Slab)), 46f..106f,
        Look(24f, 52f, listOf(Roof.Flat, Roof.Setback)), 14f..44f,
        listOf(0.30f to ::cnTower),
    )
    private val all = listOf(Generic, SingaporeBay, SingaporeHeartland, Tokyo, London, NewYork, Paris, Sydney, Amritsar, Delhi, Mumbai, Dubai, HongKong, KualaLumpur, Shanghai, Istanbul, SanFrancisco, Toronto).associateBy { it.id }

    fun byId(id: String?): Skyline? = id?.let { all[it] }
    val ids: List<String> get() = all.keys.toList()

    /** A city a place can belong to: anything within [radiusKm] of its centre takes that skyline. */
    private class Anchor(val lat: Double, val lon: Double, val radiusKm: Double, val skyline: Skyline)

    private val anchors = listOf(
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

    fun forPlace(p: Place): Skyline = forLocation(p.lat, p.lon)
}
