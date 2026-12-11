package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PhotoImportNativeTest {
    @Test fun thumbnailAndFourInstantFormatsUseTheCurrentPhoto() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        InstantPaperRenderer.load(context.assets)
        val file = File.createTempFile("photo-proof-", ".png", context.cacheDir)
        val session = PhotoImport(context, LutRenderer({ film ->
            Cube.fromLook(FilmLook(saturation = if (film.monochrome) 0f else 1f, contrast = 1f, fade = 0f, warmth = 0f, green = 0f))
        }, { _, _ -> }, {}))
        val copies = mutableListOf<Uri>()
        try {
            val source = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
            source.eraseColor(Color.rgb(205, 132, 72))
            file.outputStream().use { check(source.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            source.recycle()
            val uri = Uri.fromFile(file)
            val color = session.thumbnail(uri, Film.EKTAR)
            val mono = session.thumbnail(uri, Film.DELTA100)
            assertSame(color, session.thumbnail(uri, Film.EKTAR))
            assertEquals(256, color.width)
            assertTrue(Color.red(color.getPixel(20, 20)) - Color.blue(color.getPixel(20, 20)) > 80)
            assertTrue(kotlin.math.abs(Color.red(mono.getPixel(20, 20)) - Color.blue(mono.getPixel(20, 20))) < 5)
            for (format in InstantFormat.entries) {
                val style = ImportStyle(FilmRender(Film.EKTAR, 100, instantFrame = true, instantFormat = format,
                    printStock = PrintStock.entries[format.ordinal]), false)
                val preview = session.preview(uri, style, 0)
                val frame = session.save(uri, style, 0)
                copies += frame.uri
                val layout = InstantPrintLayout(640, 480, format)
                assertEquals(layout.width, frame.width)
                assertEquals(layout.height, frame.height)
                assertEquals(frame.width, preview.width)
                assertEquals(frame.height, preview.height)
                assertTrue(Color.red(preview.getPixel(preview.width / 2, preview.height / 2)) > 155)
                preview.recycle()
            }
        } finally {
            session.close()
            copies.forEach { context.contentResolver.delete(it, null, null) }
            file.delete()
        }
    }

    @Test fun batchRoundTripAndPerforationPreview() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val files = mutableListOf<File>()
        val copies = mutableListOf<Uri>()
        InstantPaperRenderer.load(context.assets)
        val session = PhotoImport(context, LutRenderer({ Cube.fromLook(FilmLook(1f, 1f, 0f, 0f, 0f)) }, { _, _ -> }, {}))
        val style = ImportStyle(FilmRender(Film.EKTAR.copy(format = "CUBE"), 100, grainAmount = 0f), true)
        try {
            val source = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
            source.eraseColor(Color.rgb(205, 132, 112))
            val formats = listOf(Bitmap.CompressFormat.JPEG, Bitmap.CompressFormat.PNG, Bitmap.CompressFormat.WEBP_LOSSLESS)
            repeat(12) { i ->
                val file = File.createTempFile("test-import-", ".image", context.cacheDir)
                files += file
                file.outputStream().use { check(source.compress(formats[i % 3], 96, it)) }
                if (i % 3 == 0) ExifInterface(file).apply {
                    setAttribute(ExifInterface.TAG_ORIENTATION, "6")
                    saveAttributes()
                }
            }
            source.recycle()
            val originals = files.map { it.readBytes() }
            val uris = files.map(Uri::fromFile)
            val result = processBatch(uris, { false }, {}) { i, uri ->
                session.save(uri, style, i).also { copies += it.uri }
            }
            assertEquals("failed items " + result.failed, 12, copies.size)
            result.saved.forEachIndexed { i, saved ->
                assertArrayEquals(originals[i], files[i].readBytes())
                val expected = if (i % 3 == 0) FilmStripLayout(240, 320) else FilmStripLayout(320, 240)
                assertEquals(expected.width, saved.width)
                assertEquals(expected.height, saved.height)
                val image = context.contentResolver.openInputStream(saved.uri)!!.use { BitmapFactory.decodeStream(it) }
                assertEquals(expected.width, image.width)
                assertEquals(expected.height, image.height)
                assertTrue(Color.red(image.getPixel(image.width / 2, image.height / 2)) > 150)
                image.recycle()
            }
            val sample = File.createTempFile("fixture-", ".jpg", context.cacheDir)
            files += sample
            instrumentation.context.assets.open("grain-reference.jpg").use { src -> sample.outputStream().use { src.copyTo(it) } }
            val preview = session.preview(Uri.fromFile(sample), style, 5)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(sample.path, bounds)
            val strip = FilmStripLayout(bounds.outWidth, bounds.outHeight)
            assertEquals(strip.width, preview.width)
            for (i in 0..7) {
                val x = strip.holeCenter(i).toInt()
                val y = (3.39f * strip.mm).toInt()
                for (line in listOf(y, preview.height - y)) {
                    assertTrue("missing hole at $x, $line", Color.red(preview.getPixel(x, line)) + 6 < Color.red(preview.getPixel(x + (strip.pitch * .4f).toInt(), line)))
                }
            }
            File(context.filesDir, "duo21-film.jpg").outputStream().use { preview.compress(Bitmap.CompressFormat.JPEG, 98, it) }
            preview.recycle()
            val backgrounds = mutableSetOf<Int>()
            for (stock in PrintStock.entries) {
                val sheet = session.preview(Uri.fromFile(sample), ImportStyle(style.look.copy(instantFrame = true,
                    instantFormat = InstantFormat.POLAROID, printStock = stock), false), 0)
                backgrounds.add(sheet.getPixel(10, sheet.height - 20))
                File(context.filesDir, "paper-$stock.jpg").outputStream().use { sheet.compress(Bitmap.CompressFormat.JPEG, 98, it) }
                sheet.recycle()
            }
            assertEquals(4, backgrounds.size)
        } finally {
            session.close()
            copies.forEach { context.contentResolver.delete(it, null, null) }
            files.forEach { it.delete() }
        }
    }
}
