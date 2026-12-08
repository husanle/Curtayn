package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Test

class RenderTimingTest {
    @Test fun rotatedJpeg() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val source = instrumentation.context.assets.open("grain-reference.jpg").use { BitmapFactory.decodeStream(it) }
        val scaled = Bitmap.createScaledBitmap(source, 4000, 3000, true)
        val bytes = ByteArrayOutputStream().apply { scaled.compress(Bitmap.CompressFormat.JPEG, 95, this) }.toByteArray()
        scaled.recycle()
        source.recycle()
        val renderer = LutRenderer({ Cube.fromLook(FilmLook(1f, 1f, 0f, 0f, 0f)) }, { _, _ -> }, {})
        val file = File.createTempFile("timing-", ".jpg", context.cacheDir)
        try {
            repeat(4) {
                val latch = CountDownLatch(1)
                var outcome: Result<EncodedPhoto>? = null
                val start = System.nanoTime()
                renderer.renderToFile(bytes, PhotoTransform(90), FilmRender(Film.EKTAR, 100, grainSeed = 7),
                    null, null, file) { outcome = it; latch.countDown() }
                check(latch.await(90, TimeUnit.SECONDS))
                val photo = outcome!!.getOrThrow()
                check(photo.width == 3000 && photo.height == 4000)
                Log.i("DuoTiming", "12MP 90deg ms=" + (System.nanoTime() - start) / 1000000)
            }
        } finally { renderer.close(); file.delete() }
    }
}
