package uk.sume.brolly.ui.scene

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

private val lantern = Color(0xFFFFD98A)

internal fun chineseGarden(p: Pen, f: Frame, c: Color) {
    fun pagoda(x: Float, floors: Int, step: Float) {
        for (i in 0 until floors) {
            val y = 23f + step * i
            val r = step * (1.08f - i * 0.065f)
            p.rect(c, x - r, y - step, x + r, y)
            p.fill(c) {
                m(x - r - 9f, y + 4f)
                q(x - r, y, x, y + step * 0.65f)
                q(x + r, y, x + r + 9f, y + 4f)
                l(x + r, y - 2f); l(x - r, y - 2f); z()
            }
            for (k in -1..1) {
                val a = x + k * r * 0.6f
                p.line(if (f.lit) lantern else f.far, a, y - 8f, a, y - 4f, 2.5f)
            }
        }
        val tip = 23f + step * floors
        p.line(c, x, tip - step, x, tip + 10f, 1.5f)
        p.dot(c, x, tip + 6f, 2.2f)
    }
    pagoda(-78f, 7, 18f)
    pagoda(51f, 3, 15f)
    pagoda(109f, 3, 15f)
    p.stroke(c, 6f) { m(-62f, 20f); q(-11f, 58f, 42f, 20f) }
}

internal fun changi(p: Pen, f: Frame, c: Color) {
    // Jewel's curved glass shell and the flared control tower.
    p.fill(c) { m(-66f, 0f); c(-88f, 106f, 145f, 106f, 128f, 0f); z() }
    val glass = lerp(f.far, c, 0.22f)
    for (i in -3..3) {
        p.stroke(glass, 1.4f) { m(31f + 28f * i, 10f); q(31f + 24f * i, 63f, 31f + 6f * i, 78f) }
    }
    for (y in 25..55 step 15) {
        val r = 100f - (y - 25) * 0.63f
        p.stroke(glass, 1f) { m(31f - r, y.toFloat()); q(31f, y - 19f, 31f + r, y.toFloat()) }
    }
    p.sym(c, -97f, listOf(8f to 0f, 5f to 98f, 17f to 116f, 19f to 132f, 12f to 136f))
    p.rect(if (f.lit) lantern else f.far, -114f, 123f, -80f, 129f)
    p.dot(c, -97f, 142f, 9f)
    p.line(c, -97f, 148f, -97f, 161f, 1f)
    if (f.lit) p.dot(Color.Red, -97f, 161f, 1.6f)
}

internal fun skyHabitat(p: Pen, f: Frame, c: Color) {
    for (side in listOf(-1f, 1f)) {
        for (i in 0..6) {
            val x = side * (49f + 12f * i)
            val h = 159f - i * 19f
            p.rect(c, x - 7f, 0f, x + 7f, h)
            for (j in 3 until (h / 8).toInt()) {
                val y = j * 8f
                val glass = if (f.lit && hash(j, x.toInt()) > 0.74f) lantern else f.far
                p.rect(glass, x - 4f, y, x + 4f, y + 5f)
            }
        }
    }
    for (y in listOf(51f, 101f, 151f)) {
        p.rect(c, -46f, y, 46f, y + 7f)
        for (i in -4..4) p.oval(f.far, i * 9f, y + 8f, 5f, 3f + hash(i, 23) * 4f)
    }
}

internal fun nationalStadium(p: Pen, f: Frame, c: Color) {
    p.fill(c) { m(-135f, 0f); c(-132f, 139f, 132f, 139f, 135f, 0f); z() }
    val ribs = lerp(c, f.far, 0.75f)
    for (i in -5..5) {
        p.stroke(ribs, 1.4f) { m(i * 25f, 24f); q(i * 22f, 82f, i * 6f, 102f) }
    }
    p.oval(f.far, 0f, 96f, 51f, 5f)
    p.stroke(if (f.lit) Color(0xFFFF7770) else f.near, 5f) {
        m(-126f, 40f); q(0f, 15f, 126f, 40f)
    }
    for (i in -13..13) p.line(ribs, i * 9f, 16f, i * 9f + 5f, 24f, 2f)
}

internal fun sentosa(p: Pen, f: Frame, c: Color) {
    p.fill(c) { m(-220f, 0f); q(-155f, 148f, -66f, 62f); q(-14f, 8f, 70f, 32f); l(220f, 0f); z() }
    p.line(c, -101f, 68f, -110f, 146f, 4f)
    p.line(c, -119f, 68f, -110f, 146f, 4f)
    p.line(c, -122f, 146f, -98f, 146f, 5f)
    p.stroke(c, 1.5f) { m(-220f, 126f); l(-110f, 146f); q(60f, 58f, 230f, 118f) }
    for (i in 1..4) {
        val t = i / 5f
        val x = -110f + 340f * t
        val y = 146f - 176f * t + 148f * t * t
        p.line(c, x, y, x, y - 10f, 2f)
        p.oval(c, x, y - 18f, 11f, 10f)
        p.rect(if (f.lit) lantern else f.far, x - 8f, y - 19f, x + 8f, y - 13f)
        p.line(c, x, y - 20f, x, y - 12f, 2f)
    }
}

internal fun punggol(p: Pen, f: Frame, c: Color) {
    // Sunrise Bridge, with the paths climbing to meet the span.
    val arch = lerp(c, Color(0xFFE68851), 0.65f)
    p.stroke(c, 7f) { m(-186f, 12f); q(0f, 72f, 186f, 12f) }
    for (i in -9..9) {
        val x = i * 10f
        val y = 39f + kotlin.math.sqrt(10000f - x * x)
        p.line(arch, x, 42f - 30f * x * x / (186f * 186f), x, y, 1f)
        if (f.lit) p.dot(lantern, x, y, 1.6f)
    }
    p.stroke(arch, 6f) { m(-100f, 33f); c(-100f, 174f, 100f, 174f, 100f, 33f) }
}

internal fun dragonPlayground(p: Pen, f: Frame, c: Color) {
    val tiles = lerp(c, Color(0xFFDA6940), 0.68f)
    for (i in 0..14) {
        val x = -48f + i * 10f
        val y = 61f + 13f * kotlin.math.cos(i * 0.51f)
        p.ring(lerp(tiles, c, i / 16f), x, y, 18f, 4f)
        if (i % 4 == 0) p.line(c, x, 0f, x, y - 17f, 4f)
    }
    p.stroke(tiles, 10f) { m(92f, 51f); q(136f, 47f, 143f, 0f) }
    p.fill(tiles) {
        m(-98f, 0f); l(-92f, 86f); l(-138f, 94f); l(-145f, 115f)
        l(-114f, 112f); l(-94f, 136f); l(-65f, 127f); l(-43f, 145f)
        l(-53f, 112f); l(-39f, 102f); l(-56f, 89f); l(-48f, 0f); z()
    }
    p.dot(if (f.lit) lantern else Color.White, -91f, 116f, 8f)
    p.dot(f.near, -94f, 116f, 4f)
    p.line(f.near, -137f, 103f, -109f, 101f, 3f)
    p.stroke(c, 9f) { m(-84f, 71f); q(-111f, 16f, -156f, 17f) }
}
