package com.filmritual.camera

import android.content.Context
import android.graphics.*
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InstantExperienceTest {
    @Test fun materialsStayAlignedOnEveryFormatAndRotation() {
        InstantPaperRenderer.load(ApplicationProvider.getApplicationContext<Context>().assets)
        for (format in InstantFormat.entries) for (turn in listOf(0, 90, 180, 270)) {
            val frame = format.frame(6f, turn)
            val sheet = Bitmap.createBitmap(frame.width.toInt(), frame.height.toInt(), Bitmap.Config.ARGB_8888)
            val samples = PrintStock.entries.map { stock ->
                sheet.eraseColor(Color.MAGENTA)
                InstantPaperRenderer.draw(Canvas(sheet), frame, format, turn, stock)
                assertEquals(Color.MAGENTA, sheet.getPixel(sheet.width / 2, sheet.height / 2))
                val values = (3..18).map { Color.red(sheet.getPixel(it, 7)) }
                assertTrue(values.distinct().size > 1)
                values.average()
            }
            assertTrue(samples[0] > 215 && samples[1] < 80 && samples[2] > 200 && samples[3] in 81.0..200.0)
            sheet.recycle()
        }
    }

    @Test fun paperAperturesAndTurnsPreserveCirclesWithoutStretching() {
        val source = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.rgb(98, 127, 132))
        Canvas(source).drawCircle(320f, 240f, 50f, Paint().apply { color = Color.MAGENTA })
        val folder = File("build/instant-ui").apply { mkdirs() }
        for (format in InstantFormat.entries) for (turn in listOf(0, 90, 180, 270)) {
            val orientation = PhotoOrientation(640, 480, turn)
            val layout = InstantPrintLayout(orientation.width, orientation.height, format, turn)
            val result = Bitmap.createBitmap(layout.width, layout.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(result)
            InstantPaperRenderer.draw(canvas, layout.frame, format, turn)
            val saved = canvas.beginPhotoPlacement(orientation, layout, layout.photoLeft, layout.photoTop)
            canvas.drawBitmap(source, 0f, 0f, null); canvas.restoreToCount(saved)
            var minX = result.width; var minY = result.height; var maxX = -1; var maxY = -1
            val pixels = IntArray(result.width * result.height)
            result.getPixels(pixels, 0, result.width, 0, 0, result.width, result.height)
            for (i in pixels.indices) if (pixels[i] == Color.MAGENTA) {
                val x = i % result.width; val y = i / result.width
                minX = minOf(minX, x); maxX = maxOf(maxX, x); minY = minOf(minY, y); maxY = maxOf(maxY, y)
            }
            assertTrue(maxX >= minX && maxY >= minY)
            // Pixel coverage at a translated circular edge can vary by two pixels between axes.
            assertEquals("round subject stays round: $format $turn", (maxX - minX).toFloat(), (maxY - minY).toFloat(), 2f)
            assertEquals(100f, (maxX - minX).toFloat(), 3f)
            assertTrue(Color.red(result.getPixel(1, 1)) > 220)
            if (turn == 0) {
                canvas.drawDateImprint(DateImprint(ImprintStyle.SOFT_DOT, false, Instant.parse("2026-11-28T12:00:00Z"), ZoneId.of("UTC")),
                    RectF(layout.photoLeft.toFloat(), layout.photoTop.toFloat(), (layout.photoLeft + layout.photoWidth).toFloat(), (layout.photoTop + layout.photoHeight).toFloat()))
                File(folder, "paper-${format.name.lowercase()}.png").outputStream().use { result.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            result.recycle()
        }
        source.recycle()
    }

    @Test fun polaroidSupplementIsBundledOnceAndMatchesOriginalCubes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val library = LutLibrary(context)
        val presets = library.load()
        val keys = listOf("690", "690-warm", "690-cold", "669-cold", "665", "px100uv-warm",
            "px100uv-cold", "time-zero-cold", "664", "667", "672")
        for (key in keys) {
            val item = presets.single { it.film.key == "instant-open-$key" }
            val look = ImportLook(item.film, item)
            assertEquals("Polaroid", look.brand)
            assertTrue(look.matches(ImportShelf.INSTANT, "宝丽来"))
            assertTrue(look.matches(ImportShelf.INSTANT, "宝丽莱"))
            assertFalse(look.matches(ImportShelf.FILM, ""))
            assertFalse(look.matches(ImportShelf.DIGITAL, ""))
            val original = context.assets.open("duo/instant-open/cubes/$key.cube").use { it.readBytes() }
            val sha = MessageDigest.getInstance("SHA-256").digest(original).joinToString("") { "%02x".format(it.toInt() and 255) }
            assertEquals(sha, item.hash)
            assertEquals(item.film.key, library.resolveKey("user-$sha"))
            assertArrayEquals(Cube.parse(original.inputStream().reader()).rgb, library.cube(item.film).rgb)
        }
        val polaroid = presets.filter { it.medium == RecordingMedium.INSTANT && it.film.brand == "Polaroid" }
        for ((id, count) in mapOf("690" to 3, "669" to 2, "time-zero" to 2, "px100uv-cold" to 2)) {
            val family = polaroid.single { it.film.key == "instant-open-$id" }.group
            assertEquals(count, polaroid.count { it.group == family })
        }
    }

    @Test fun openInstantLooksHavePinnedSourcesAndValidPackedData() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val library = LutLibrary(context)
        val presets = library.load()
        val manifest = context.assets.open("duo/instant-open/looks.json").bufferedReader().use { JSONArray(it.readText()) }
        assertEquals(21, manifest.length())
        for (n in 0 until manifest.length()) {
            val j = manifest.getJSONObject(n)
            val preset = presets.single { it.film.key == j.getString("id") }
            assertEquals(RecordingMedium.INSTANT, preset.medium)
            assertFalse(preset.needsAdapter); assertFalse(preset.imported)
            assertEquals(13, library.cube(preset.film).size)
            assertTrue(preset.film.source.contains("af957b631a304e6be94778b96cb3395de3438e9f"))
            val bytes = context.assets.open(preset.asset!!).use { it.readBytes() }
            val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
            assertEquals(j.getString("packedSha256"), sha)
            assertFalse(library.delete(preset.film.key))
        }
        val base = library.cube(presets.single { it.film.key == "instant-open-px70" }.film)
        val warm = library.cube(presets.single { it.film.key == "instant-open-px70-warm" }.film)
        assertNotEquals(base.sample(.4f, .5f, .6f), warm.sample(.4f, .5f, .6f))
        for (model in InstantCamera.entries) {
            context.assets.open(model.artwork).use { assertTrue(it.read() >= 0) }
            context.assets.open(model.controlsArtwork).use { assertTrue(it.read() >= 0) }
            assertTrue(presets.any { it.film.key == model.defaultLook })
        }
    }
}
