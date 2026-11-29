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
    private fun render(style: ImprintStyle, background: Int, rotation: Int = 0, brightness: Float = 1f,
        offsetX: Float = DEFAULT_IMPRINT_OFFSET, offsetY: Float = DEFAULT_IMPRINT_OFFSET): Bitmap =
        Bitmap.createBitmap(1600, 1000, Bitmap.Config.ARGB_8888).apply {
            eraseColor(background)
            Canvas(this).drawFilmDateImprint(stamp(style).copy(brightness = brightness, offsetX = offsetX, offsetY = offsetY), RectF(0f, 0f, 1600f, 1000f), rotation)
        }

    @Test fun brightnessChangesExposureAcrossAllStylesAndKeepsDefaultAppearance() {
        fun energy(bitmap: Bitmap): Long {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            return pixels.sumOf { (Color.red(it) + Color.green(it) + Color.blue(it)).toLong() }.also { bitmap.recycle() }
        }
        for (style in ImprintStyle.entries.filter { it != ImprintStyle.OFF }) {
            val dim = energy(render(style, Color.BLACK, brightness = .35f))
            val normal = energy(render(style, Color.BLACK))
            val bright = energy(render(style, Color.BLACK, brightness = 2f))
            assertTrue(style.name, dim > 0 && dim < normal && normal < bright)
            assertEquals(0L, energy(render(style, Color.BLACK, brightness = 0f)))
        }
        val original = render(ImprintStyle.SOFT_DOT, Color.BLACK)
        assertTrue(original.sameAs(render(ImprintStyle.SOFT_DOT, Color.BLACK, brightness = Float.NaN)))
        assertTrue(original.sameAs(render(ImprintStyle.SOFT_DOT, Color.BLACK, brightness = Float.POSITIVE_INFINITY)))
        assertTrue(render(ImprintStyle.SOFT_DOT, Color.BLACK, brightness = 2f)
            .sameAs(render(ImprintStyle.SOFT_DOT, Color.BLACK, brightness = 9f)))
        assertEquals(0f, normalizedImprintBrightness(-1f), 0f)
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
                        0 -> assertTrue(x > 1050 && y > 850)
                        90 -> assertTrue(x < 150 && y > 600)
                        180 -> assertTrue(x < 550 && y < 150)
                        270 -> assertTrue(x > 1450 && y < 400)
                    }
                }
            }
            assertTrue(changed > 100)
        }
    }

    @Test fun positionNudgesFollowThePhysicalFilmInEveryOrientation() {
        fun center(bitmap: Bitmap): Pair<Double, Double> {
            var weight = 0.0; var xSum = 0.0; var ySum = 0.0
            for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
                val light = Color.red(bitmap.getPixel(x, y)).toDouble()
                weight += light; xSum += x * light; ySum += y * light
            }
            bitmap.recycle()
            assertTrue(weight > 0)
            return xSum / weight to ySum / weight
        }
        val shifts = mapOf(0 to (-20.0 to -20.0), 90 to (20.0 to -20.0),
            180 to (20.0 to 20.0), 270 to (-20.0 to 20.0))
        for ((rotation, shift) in shifts) {
            val old = center(render(ImprintStyle.SOFT_DOT, Color.BLACK, rotation, offsetX = 0f, offsetY = 0f))
            val moved = center(render(ImprintStyle.SOFT_DOT, Color.BLACK, rotation))
            assertEquals(shift.first, moved.first - old.first, .5)
            assertEquals(shift.second, moved.second - old.second, .5)
        }
        assertEquals(DEFAULT_IMPRINT_OFFSET, normalizedImprintOffset(Float.NaN), 0f)
        assertEquals(.1f, normalizedImprintOffset(1f), 0f)
        assertEquals(-.1f, normalizedImprintOffset(-1f), 0f)
    }
}
