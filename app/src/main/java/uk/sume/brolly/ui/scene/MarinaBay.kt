package uk.sume.brolly.ui.scene

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Across the water from Merlion Park. Heights are measured up from the shoreline. */
internal object MarinaBay : Skyline {
    override val id = "singapore-bay"

    override fun draw(s: DrawScope, f: Frame) {
        val shore = f.baseY - 31f * f.d
        val stone = lerp(f.far, Color.White, if (f.lit) 0.51f else 0.73f)
        val glass = lerp(f.far, Color(0xFF83CBD7), if (f.lit) 0.12f else 0.46f)
        val light = if (f.lit) Color(0xFFFFD99D) else stone
        val city = Pen(s, f.shift * 14f * f.d, shore, f.d)
        with(city) {
            // Distant layers along the shore, kept low behind the wheel.
            for (i in -2..22) {
                val x = i * 19f
                val h = 11f + hash(i, 47) * (if (x > 305f || x < 20f) 72f else 25f)
                rect(f.far, x, 0f, x + 18f, h)
                rect(f.far, x + 3f, h, x + 15f, h + 3f)
                rect(f.near.copy(alpha = 0.44f), x, 0f, x + 4f, h)
                for (j in 1 until (h / 5).toInt()) {
                    val y = j * 5f
                    val tint = if (f.lit && hash(i, j) > 0.7f) light else stone
                    line(tint.copy(alpha = 0.38f), x + 6f, y, x + 15f, y, 1f)
                }
            }
            flyer(f, stone)
            for (i in 0..2) {
                val x = 164f + i * 58f
                val top = 138f - i * 3f
                // Curved outer leg, recessed glass edge and pale vertical fins.
                fill(stone) {
                    m(x - 15f, 0f); q(x + 2f, 53f, x, top)
                    l(x + 37f, top); l(x + 42f, 0f); z()
                }
                fill(glass) {
                    m(x - 10f, 0f); q(x + 4f, 60f, x + 2f, top)
                    l(x + 8f, top); l(x + 5f, 0f); z()
                }
                fill(f.far) {
                    m(x + 8f, 0f); l(x + 10f, top); l(x + 35f, top)
                    l(x + 39f, 0f); z()
                }
                for (col in 0..5) {
                    val a = x + 10f + col * 4.8f
                    val b = x + 8f + col * 6f
                    line(glass, b, 0f, a, top, 3.6f)
                    for (row in 5..32) {
                        val t = row / 34f
                        val center = b + (a - b) * t + 1f
                        val n = hash(row + i * 101, col)
                        val tint = if (f.lit && n > 0.6f) light else f.near
                        rect(tint.copy(alpha = 0.3f + n * 0.6f), center - 1.5f, top * t, center + 1.5f, top * t + 2f)
                    }
                }
                line(light, x + 8f, 12f, x + 10f, top, 1.25f)
                line(stone, x + 39f, 10f, x + 35f, top, 1.6f)
            }
            // The projecting north end of the SkyPark curves up over the museum.
            fill(f.far) {
                m(117f, 153f); q(129f, 138f, 158f, 136f)
                l(324f, 128f); l(331f, 140f); l(154f, 149f); z()
            }
            stroke(stone, 2f) { m(118f, 153f); q(131f, 141f, 158f, 140f); l(325f, 132f) }
            line(light, 118f, 153f, 331f, 141f, 2f)
            for (i in 0..48) {
                val x = 143f + i * 3.7f
                val y = 151f - i * 0.21f
                val h = 1f + hash(i, 44) * 5f
                if (i in 7..42) oval(f.far, x, y + h * 0.6f, 3f, h)
                if (f.lit) dot(light, x, y - 3f, 0.72f)
            }
            // The Shoppes' long glazed, undulating roof.
            fill(glass) {
                m(108f, 0f); l(108f, 16f); q(153f, 39f, 216f, 23f)
                q(276f, 9f, 361f, 25f); l(361f, 0f); z()
            }
            stroke(stone, 1.5f) {
                m(108f, 16f); q(153f, 39f, 216f, 23f); q(276f, 9f, 361f, 25f)
            }
            for (i in 0..52) line(f.far, 120f + i * 4.5f, 4f, 124f + i * 4.5f, 17f, 1.5f)
            museum(stone, glass)
        }
        val water = Pen(s, f.shift * 24f * f.d, shore, f.d)
        water.waterfront(f, light, glass)
    }

    private fun Pen.flyer(f: Frame, stone: Color) {
        val rim = if (f.lit) Color(0xFFFFA3AD) else stone
        ring(rim, 61f, 63f, 44f, 1.2f)
        ring(stone, 61f, 63f, 42f, 0.7f)
        for (i in 0 until 28) {
            val angle = i * PI.toFloat() / 14f
            val x = 61f + cos(angle) * 44f
            val y = 63f + sin(angle) * 44f
            line(stone.copy(alpha = 0.66f), 61f, 63f, x, y, 0.55f)
            oval(rim, x, y, 2.3f, 1.3f)
        }
        line(stone, 42f, 0f, 61f, 63f, 3f)
        line(stone, 81f, 0f, 61f, 63f, 3f)
        dot(rim, 61f, 63f, 3.2f)
    }

    private fun Pen.museum(stone: Color, glass: Color) {
        rect(glass, 98f, 0f, 127f, 22f)
        // Asymmetric, overlapping petals, with a skylight at each fingertip.
        fun petal(x: Float, y: Float, width: Float, shade: Float) {
            fill(lerp(stone, glass, shade)) {
                m(101f, 14f); q(x - width, 25f, x - width, y)
                l(x + width, y + 3f); q(x + width, 26f, 124f, 14f); z()
            }
            line(glass, x - width + 1f, y, x + width - 1f, y + 3f, 1.4f)
        }
        petal(103f, 59f, 7f, 0.32f)
        petal(128f, 53f, 8f, 0.22f)
        petal(80f, 49f, 9f, 0.1f)
        petal(146f, 38f, 9f, 0.06f)
        petal(110f, 40f, 12f, 0.01f)
    }

    private fun Pen.waterfront(f: Frame, light: Color, glass: Color) {
        rect(f.near, -32f, -32f, 422f, 7f)
        for (i in -4..53) {
            val x = i * 8f
            val h = 2f + hash(i, 62) * 7f
            oval(f.near, x, 6f + h * 0.5f, 6f, h * 0.65f)
            oval(f.near, x + 4f, 8f, 6f, h * 0.6f)
        }
        rect(lerp(f.far, glass, 0.5f), -32f, -32f, 422f, 0f)
        line(light.copy(alpha = 0.55f), -32f, 1f, 422f, 1f, 0.9f)
        for (i in -3..35) {
            val x = i * 12f
            val color = if (i % 4 == 0) glass else light
            if (f.lit) dot(color, x, 4f, 1.1f)
            for (j in 1..10) {
                val n = hash(i, j + 80)
                val y = -j * 3f + n
                val dx = x + (n - 0.5f) * j
                val alpha = (1f - j / 12f) * n * (if (f.lit) 0.85f else 0.55f)
                line(color.copy(alpha = alpha), dx - n * 5f, y, dx + n * 5f, y, 1.35f)
            }
        }
    }
}
