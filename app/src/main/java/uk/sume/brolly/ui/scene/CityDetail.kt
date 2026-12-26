package uk.sume.brolly.ui.scene

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.abs
import kotlin.math.sin

/** Mullions and recessed panes. The light pattern stays fixed as the pager moves. */
internal fun Pen.facade(
    f: Frame, left: Float, right: Float, bottom: Float, top: Float, columns: Int,
    seed: Int, glow: Color = Color(0xFFFFD598), pitch: Float = 5f,
) {
    val step = (right - left) / columns
    val shade = lerp(f.near, f.far, 0.3f)
    for (i in 0 until columns) {
        val x = left + step * i
        val dark = shade.copy(alpha = 0.32f + hash(i, seed) * 0.47f)
        for (j in 0 until ((top - bottom) / pitch).toInt()) {
            val n = hash(i + j * columns, seed)
            val pane = if (f.lit && n > 0.68f) glow.copy(alpha = n * 0.86f) else dark
            val y = top - j * pitch
            rect(pane, x, y - pitch * 0.64f, x + step * 0.68f, y)
        }
    }
}

internal fun Pen.arcade(f: Frame, x: Float, y: Float, count: Int, spacing: Float, height: Float) {
    val r = spacing * 0.34f
    for (i in 0 until count) {
        val a = x + i * spacing
        val tint = if (f.lit && i % 3 != 1) Color(0xFFFFDC98) else f.far
        fill(tint) {
            m(a - r, y); l(a - r, y + height - r)
            q(a, y + height + r, a + r, y + height - r)
            l(a + r, y); z()
        }
    }
}

internal fun Pen.ridge(f: Frame, seed: Int, height: Float) {
    fill(lerp(f.far, Color.White, 0.08f).copy(alpha = 0.65f)) {
        m(-32f, 0f)
        for (i in -4..54) {
            val h = 0.65f + 0.22f * sin(i * 0.15f + seed) + 0.09f * sin(i * 0.43f) + 0.06f * hash(i, seed)
            l(i * 8f, height * h)
        }
        l(432f, 0f); z()
    }
}

/** Broken reflections below the quay, with longer streaks under the main landmarks. */
internal fun Pen.waterline(
    f: Frame, depth: Float, seed: Int, accent: Color, landmarks: List<Pair<Float, (Pen, Frame, Color) -> Unit>>,
) {
    val water = lerp(f.far, Color(0xFF749FC1), if (f.lit) 0.09f else 0.36f)
    rect(water, -40f, -depth, 430f, 0f)
    rect(f.near, -40f, -1f, 430f, 3f)
    for (i in -3..42) {
        val x = i * 10f
        val underTower = landmarks.any { abs(it.first * 390f - x) < 18f }
        val lamp = if (underTower) accent else Color(0xFFFFDBA3)
        val tint = if (f.lit) lamp else lerp(water, if (underTower) accent else Color.White, 0.45f)
        if (f.lit) dot(lamp, x, 3f, 0.85f)
        val rows = if (underTower) 9 else 5
        for (j in 1..rows) {
            val n = hash(i * 13 + j, seed)
            val y = -depth * (j - n * 0.5f) / 10f
            val a = x + (n - 0.5f) * j * 1.7f
            val color = if (n < 0.35f) f.near else tint
            line(color.copy(alpha = (1f - j * 0.08f) * 0.65f), a - 4f * n, y, a + 5f * n, y, 1.15f)
        }
    }
}

internal fun Pen.garden(f: Frame, seed: Int) {
    for (i in -4..43) {
        val x = i * 10f
        val h = 7f + hash(i, seed) * 10f
        rect(f.near, x - 1f, 0f, x + 1f, h)
        for (k in -2..2) {
            val y = h - abs(k) * 2f + hash(i, k) * 4f
            oval(f.near, x + k * 4f, y, 5.5f, 5f)
        }
        if (f.lit && i % 2 == 0) dot(Color(0xFFFFD994), x, 4f, 1f)
    }
}
