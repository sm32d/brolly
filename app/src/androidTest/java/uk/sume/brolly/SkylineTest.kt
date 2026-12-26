package uk.sume.brolly

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.platform.app.InstrumentationRegistry
import uk.sume.brolly.ui.scene.Frame
import uk.sume.brolly.ui.scene.Skylines
import org.junit.Test
import java.io.File

class SkylineTest {
    @Test fun renderAtlas() {
        val ids = Skylines.ids
        val atlas = Bitmap.createBitmap(390 * 4, 240 * ((ids.size + 3) / 4), Bitmap.Config.ARGB_8888)
        val sheet = android.graphics.Canvas(atlas)
        val label = Paint().apply { color = android.graphics.Color.WHITE; textSize = 15f }
        val tile = Bitmap.createBitmap(390, 240, Bitmap.Config.ARGB_8888)
        val scope = CanvasDrawScope()
        for (lit in listOf(false, true)) {
            ids.forEachIndexed { i, id ->
                tile.eraseColor(if (lit) 0xff263450.toInt() else 0xff90c1db.toInt())
                scope.draw(Density(1f), LayoutDirection.Ltr, Canvas(tile.asImageBitmap()), Size(390f, 240f)) {
                    Skylines.byId(id)!!.draw(this, Frame(1f, 238f, 0f, 0f,
                        if (lit) Color(0xff18213a) else Color(0xff446181),
                        if (lit) Color(0xff0c1420) else Color(0xff273f58), lit))
                }
                val x = (i % 4) * 390f
                val y = (i / 4) * 240f
                sheet.drawBitmap(tile, x, y, null)
                sheet.drawText(id, x + 6f, y + 18f, label)
            }
            val dir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
            File(dir, "skyline-$lit.png").outputStream().use { atlas.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
