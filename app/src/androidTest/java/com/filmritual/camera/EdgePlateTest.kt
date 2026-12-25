package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class EdgePlateTest {
    @Test fun samplesAndMoviePlatesUseTheSameFilmAndKeepTheImageGateClear() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val catalog = context.assets.open("films/catalog.tsv").reader().use(Film::readCatalog).associateBy(Film::key)
        val keys = listOf("kodak-portra-400", "fuji-c200", "delta-100", "fuji-provia-100f", "kodak-5219-open")
        val layout = FilmStripLayout(1140, 760)
        val sheet = Bitmap.createBitmap(layout.width, 180 * keys.size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        for ((i, key) in keys.withIndex()) {
            val film = catalog.getValue(key)
            canvas.save()
            canvas.translate(0f, 180f * i)
            canvas.clipRect(0, 0, layout.width, layout.rail)
            canvas.drawFilmStrip(layout, FilmEdge(film, i + 1))
            canvas.restore()
            val look = FilmRender(film, film.iso, movieFrame = FrameType.FILM)
            for (aspect in listOf(1f, 16f / 9f, 9f / 16f)) {
                val plate = movieStrip(look, aspect)
                try {
                    assertEquals(aspect, plate.width.toFloat() / plate.height, .005f)
                    assertEquals(0, Color.alpha(plate.getPixel(plate.width / 2, plate.height / 2)))
                    assertEquals(255, Color.alpha(plate.getPixel(1, 1)))
                } finally { plate.recycle() }
            }
        }
        val x = layout.holeCenter(0).toInt()
        val y = (layout.mm * 3.39f).toInt()
        assertTrue(Color.red(sheet.getPixel(x, y)) < 20)
        assertTrue(Color.red(sheet.getPixel(x, 540 + y)) > 200)
        assertTrue(Color.green(sheet.getPixel(20, 180 + y)) > Color.red(sheet.getPixel(20, 180 + y)))
        val file = File(context.cacheDir, "edge-samples.png")
        file.outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        sheet.recycle()
        for (paper in PrintStock.entries) {
            val instant = FilmRender(Film.EKTAR, 100, printStock = paper, movieFrame = FrameType.INSTANT)
            val plate = movieStrip(instant, 9f / 16f)
            assertEquals(0, Color.alpha(plate.getPixel(plate.width / 2, plate.height / 2)))
            assertEquals(255, Color.alpha(plate.getPixel(2, 50)))
            plate.recycle()
        }
    }
}
