package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageFormat
import android.hardware.camera2.CameraManager
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NativeSizePhotoTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun roundTripWatermarkIdentityAndProtectImports() {
        val old = PhotoIdentity.load(context)
        val source = File.createTempFile("identity-original-", ".jpg", context.cacheDir)
        val bitmap = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
        try {
            source.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 98, it)) }
            val original = ExifInterface(source).apply {
                setAttribute(ExifInterface.TAG_MAKE, "Device")
                setAttribute(ExifInterface.TAG_MODEL, "Test123")
                setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, "400")
                saveAttributes()
            }
            val lens = CameraPath("0", "3", 72.0, 12.5f)
            fun verify(path: CameraPath?, make: String, model: String) {
                val out = File.createTempFile("identity-out-", ".jpg", context.cacheDir)
                out.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 98, it)) }
                val result = publishPhoto(context,EncodedPhoto(out,320,240),original,72.0,path,FilmRender(Film.EKTAR,100))
                try {
                    context.contentResolver.openInputStream(result.uri)!!.use { input ->
                        val actual = ExifInterface(input)
                        assertEquals(make,actual.getAttribute(ExifInterface.TAG_MAKE))
                        assertEquals(model,actual.getAttribute(ExifInterface.TAG_MODEL))
                        assertEquals(400,actual.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,0))
                        if (path != null) assertEquals(72,actual.getAttributeInt(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,0))
                    }
                } finally { context.contentResolver.delete(result.uri,null,null) }
            }
            PhotoIdentity("MEIZU","MEIZU 22").save(context)
            verify(lens,"MEIZU","MEIZU 22")
            verify(null,"Device","Test123")
            PhotoIdentity("","My camera",true).save(context)
            verify(null,"Device","My camera")
            PhotoIdentity().save(context)
            verify(lens,"Device","Test123")
            assertEquals("Test123", ExifInterface(source).getAttribute(ExifInterface.TAG_MODEL))
        } finally {
            old.save(context)
            source.delete()
            bitmap.recycle()
        }
    }

    @Test fun synthetic50MpSurvivesLutRotationAndMediaStore() {
        val original = File.createTempFile("size-source-", ".jpg", context.cacheDir)
        val output = File.createTempFile("size-result-", ".jpg", context.cacheDir)
        val band = Bitmap.createBitmap(8192,64,Bitmap.Config.ARGB_8888)
        val identity = Cube.fromLook(FilmLook(1f,1f,0f,0f,0f))
        val renderer = LutRenderer({ identity },{ _,e -> throw AssertionError(e) },{})
        try {
            StreamingJpeg(original,8192,6144).use { writer ->
                repeat(96) { i ->
                    band.eraseColor(Color.rgb(48+i, 68+i, 126+i))
                    writer.write(band)
                }
                writer.finish()
            }
            val look = FilmRender(Film.EKTAR,100,grainAmount=0f)
            val latch = CountDownLatch(1)
            var rendered: Result<EncodedPhoto>? = null
            renderer.renderToFile(original.readBytes(),PhotoTransform(90),look,null,null,output) {
                rendered = it
                latch.countDown()
            }
            assertTrue(latch.await(150,TimeUnit.SECONDS))
            val saved = publishPhoto(context,rendered!!.getOrThrow(),null,72.0,CameraPath("0","3",72.0,12f),look)
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(saved.uri)!!.use { BitmapFactory.decodeStream(it,null,bounds) }
                assertEquals(6144,bounds.outWidth)
                assertEquals(8192,bounds.outHeight)
            } finally { context.contentResolver.delete(saved.uri,null,null) }
        } finally {
            band.recycle()
            renderer.close()
            original.delete()
            output.delete()
        }
    }

    @Test fun emulatedCameraCanCaptureJpegAndYuvWithMetering() {
        assumeTrue(Build.HARDWARE.startsWith("ranchu") || Build.HARDWARE.startsWith("goldfish"))
        val id = context.getSystemService(CameraManager::class.java).cameraIdList.first()
        val path = CameraPath(id,null,24.0,Float.NaN)
        val caps = CaptureCapabilities.read(context,path)
        val jpegTarget = caps.ordinary.maxByOrNull { it.width.toLong()*it.height }!!
        val yuvTarget = caps.ordinaryYuv.maxByOrNull { it.width.toLong()*it.height }!!
        for ((target,format) in listOf(jpegTarget to ImageFormat.JPEG, yuvTarget to ImageFormat.YUV_420_888)) {
            val latch = CountDownLatch(1)
            val exposed = AtomicInteger()
            var shot: Result<CaptureSource>? = null
            val request = Camera2CaptureBackend(context).capture(path,CaptureTarget(target,CapturePixelMode.DEFAULT,format),
                0,0,1f,{ exposed.incrementAndGet() }) { shot=it;latch.countDown() }
            try {
                assertTrue(latch.await(25,TimeUnit.SECONDS))
                val jpeg = shot!!.getOrThrow().bytes
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds=true }
                BitmapFactory.decodeByteArray(jpeg,0,jpeg.size,bounds)
                assertEquals(target.width,bounds.outWidth)
                assertEquals(target.height,bounds.outHeight)
                assertEquals(1,exposed.get())
            } finally { request.close() }
        }
    }
}
