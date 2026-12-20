package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class FullPhotoTest {
    @Test fun rotatedFiftyMegapixelsSurviveLutAndPublication() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val src = File.createTempFile("input-50mp-", ".jpg", context.cacheDir)
        val out = File.createTempFile("result-50mp-", ".jpg", context.cacheDir)
        val renderer = LutRenderer({ Cube.fromLook(FilmLook(1f, 1f, 0f, 0f, 0f)) }, { _, e -> throw AssertionError(e) }, {})
        val look = FilmRender(Film.EKTAR, 100, grainAmount = 0f)
        try {
            val band = Bitmap.createBitmap(8192, 64, Bitmap.Config.ARGB_8888)
            StreamingJpeg(src,8192,6144).use { writer ->
                repeat(96) {
                    band.eraseColor(Color.rgb(it + 20, 130, 180))
                    writer.write(band)
                }
                writer.finish()
            }
            band.recycle()
            val latch = CountDownLatch(1)
            var result: Result<EncodedPhoto>? = null
            renderer.renderToFile(src.readBytes(), PhotoTransform(90), look, null, null, out) {
                result = it
                latch.countDown()
            }
            assertTrue(latch.await(150, TimeUnit.SECONDS))
            val saved = publishPhoto(context, result!!.getOrThrow(), null, 24.0,
                CameraPath("0", null, 24.0, 6f), look)
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(saved.uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
                assertEquals(6144, bounds.outWidth)
                assertEquals(8192, bounds.outHeight)
            } finally { context.contentResolver.delete(saved.uri, null, null) }
        } finally {
            renderer.close()
            src.delete()
            out.delete()
        }
    }
}
