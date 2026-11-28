package com.filmritual.camera

import android.graphics.*
import java.io.File
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DateBackRendererTest {
    private fun stamp(style: ImprintStyle) = DateImprint(style, false,
        Instant.parse("2026-11-25T12:30:00Z"), ZoneId.of("Asia/Shanghai"))
    private fun render(style: ImprintStyle, background: Int, rotation: Int = 0): Bitmap =
        Bitmap.createBitmap(1600, 1000, Bitmap.Config.ARGB_8888).apply {
            eraseColor(background)
            Canvas(this).drawFilmDateImprint(stamp(style), RectF(0f, 0f, 1600f, 1000f), rotation)
        }

    @Test fun opticalDotsAreWarmSoftDeterministicAndFadeOnWhite() {
        for (style in ImprintStyle.entries.filter { it != ImprintStyle.OFF }) {
            val dark = render(style, Color.BLACK)
            val pixels = IntArray(dark.width * dark.height)
            dark.getPixels(pixels, 0, dark.width, 0, 0, dark.width, dark.height)
            val lit = pixels.filter { it != Color.BLACK }
            assertTrue(style.name, lit.size > 100)
            assertTrue("warm exposure", lit.all { Color.red(it) >= Color.green(it) && Color.green(it) >= Color.blue(it) })
            assertTrue("soft coverage", lit.toSet().size > 30)
            assertTrue(dark.sameAs(render(style, Color.BLACK)))
            val white = render(style, Color.WHITE)
            assertEquals(Color.WHITE, white.getPixel(1500, 940))
            assertTrue(white.sameAs(Bitmap.createBitmap(1600, 1000, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }))
            assertEquals(Color.BLACK, dark.getPixel(100, 100))
        }
        assertTrue(render(ImprintStyle.OFF, Color.BLACK).sameAs(Bitmap.createBitmap(1600, 1000, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }))
    }

    @Test fun renderReferenceSheetAndVerifyEveryPhysicalOrientation() {
        val directory = File("build/duo-ui").apply { mkdirs() }
        val sheet = Bitmap.createBitmap(1200, (ImprintStyle.entries.size - 1) * 260, Bitmap.Config.ARGB_8888)
        sheet.eraseColor(Color.rgb(32, 35, 37))
        val canvas = Canvas(sheet)
        ImprintStyle.entries.filter { it != ImprintStyle.OFF }.forEachIndexed { row, style ->
            val photo = render(style, Color.rgb(37, 42, 46))
            File(directory, "dateback-${style.name.lowercase()}.png").outputStream().use { photo.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.LTGRAY; textSize = 24f }
            canvas.drawText(style.title, 24f, row * 260f + 32f, paint)
            canvas.drawBitmap(photo, Rect(1180, 900, 1580, 980), RectF(24f, row * 260f + 45, 1024f, row * 260f + 245), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        File(directory, "dateback-dot-matrix-sheet.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        for (rotation in listOf(0, 90, 180, 270)) {
            val photo = render(ImprintStyle.CANON, Color.BLACK, rotation)
            var changed = 0
            for (y in 0 until photo.height) for (x in 0 until photo.width) {
                if (photo.getPixel(x, y) != Color.BLACK) {
                    changed++
                    when (rotation) {
                        0 -> assertTrue(x > 1100 && y > 900)
                        90 -> assertTrue(x < 100 && y > 650)
                        180 -> assertTrue(x < 500 && y < 100)
                        270 -> assertTrue(x > 1500 && y < 350)
                    }
                }
            }
            assertTrue(changed > 100)
        }
    }
}
