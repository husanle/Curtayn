package com.filmritual.camera

import android.graphics.*
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class LabRenderTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private fun renderer() = LutRenderer({ Cube.fromLook(FilmLook(1f,1f,0f,0f,0f)) }, {_,e->throw AssertionError(e)}, {})
    private val leak = LabFinish(leak=LabLeak.GLOW)
        .update(LabFault.LEAK, LabSetting(90,LabSide.LEFT,LabCount.SINGLE))

    private fun save(renderer: LutRenderer, bytes: ByteArray, look: FilmRender, name: String,
                     transform: PhotoTransform = PhotoTransform(), fraction: Double = 1.0): File {
        val file=File(context.getExternalFilesDir(null),"lab-"+name+".jpg")
        val latch=CountDownLatch(1)
        var outcome: Result<EncodedPhoto>?=null
        renderer.renderToFile(bytes,transform,look,null,null,file,fraction) { outcome=it; latch.countDown() }
        assertTrue(latch.await(60,TimeUnit.SECONDS))
        outcome!!.getOrThrow()
        return file
    }

    @Test fun exposedEdgeStaysAtLeftAcrossTilesRotationsMirrorsAndCrops() {
        val source=Bitmap.createBitmap(2400,1700,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(90,90,90)) }
        val bytes=ByteArrayOutputStream().apply { source.compress(Bitmap.CompressFormat.JPEG,100,this) }.toByteArray()
        source.recycle()
        val renderer=renderer()
        try {
            val look=FilmRender(Film.EKTAR,100,grainAmount=0f,grainSeed=315,finish=leak)
            for (rotation in listOf(0,90,180,270)) {
                val file=save(renderer,bytes,look,"orientation",PhotoTransform(rotation,rotation>90),if(rotation==0)1.0 else .72)
                val image=BitmapFactory.decodeFile(file.path)
                try {
                    fun peak(x: Int)=(0 until image.height step 12).maxOf {
                        val c=image.getPixel(x,it)
                        maxOf(Color.red(c),Color.blue(c))
                    }
                    assertTrue("left edge "+rotation,peak(5)>160)
                    assertTrue("right edge "+rotation,peak(image.width-6)<115)
                    var largestStep=0
                    for(x in 8 until image.width step 37) {
                        var prev=Color.red(image.getPixel(x,0))
                        for(y in 1 until image.height) {
                            val value=Color.red(image.getPixel(x,y))
                            largestStep=maxOf(largestStep,kotlin.math.abs(value-prev)); prev=value
                        }
                    }
                    assertTrue("discontinuous edge "+largestStep,largestStep<14)
                } finally { image.recycle() }
            }
        } finally { renderer.close() }
    }

    @Test fun samePhotoChangesPerIndexAndReimportButCanBeLocked() {
        val file=File.createTempFile("lab-source",".jpg",context.cacheDir)
        try {
            instrumentation.context.assets.open("grain-reference.jpg").use { src->file.outputStream().use { src.copyTo(it) } }
            val uri=Uri.fromFile(file)
            val look=FilmRender(Film.EKTAR,800,finish=leak)
            val style=ImportStyle(look,false)
            val fixed=ImportStyle(look.copy(finish=leak.copy(fixed=987)),false)
            runBlocking {
                val session=PhotoImport(context,renderer())
                val next=PhotoImport(context,renderer())
                val rendererForSave=renderer()
                try {
                    assertEquals(12,(0 until 12).map { session.frameSeed(it) }.distinct().size)
                    val a=session.preview(uri,style,0)
                    assertTrue(a.sameAs(session.preview(uri,style,0)))
                    assertFalse(a.sameAs(session.preview(uri,style,1)))
                    assertFalse(a.sameAs(next.preview(uri,style,0)))
                    assertTrue(session.preview(uri,fixed,0).sameAs(next.preview(uri,fixed,11)))
                    val f=save(rendererForSave, file.readBytes(),look.copy(grainSeed=session.frameSeed(0)),"check")
                    val b=BitmapFactory.decodeFile(f.path)
                    if(a.width==b.width && a.height==b.height) assertTrue(a.sameAs(b))
                    b.recycle()
                } finally { session.close(); next.close(); rendererForSave.close() }
            }
        } finally { file.delete() }
    }

    @Test fun writeLabProofsAndVerifyEveryFaultIsVisible() {
        val bytes=instrumentation.context.assets.open("grain-reference.jpg").use { it.readBytes() }
        val renderer=renderer()
        try {
            val look=FilmRender(Film.EKTAR,400,grainAmount=0f,grainSeed=7123)
            val clean=save(renderer,bytes,look,"clean").readBytes()
            for(f in LabFault.entries) {
                val finish=LabFinish().update(f,LabSetting(78,LabSide.RIGHT,LabCount.SEVERAL))
                assertFalse(f.name,clean.contentEquals(save(renderer,bytes,look.copy(finish=finish),f.name).readBytes()))
            }
            val mix=LabFinish(automatic=true,intensity=72)
            for (seed in 21..25) {
                save(renderer,bytes,look.copy(iso=800,grainAmount=1f,grainSeed=seed,finish=mix),seed.toString())
            }
            val fixed=look.copy(grainAmount=1f,finish=leak.copy(fixed=11))
            val a=save(renderer,bytes,fixed,"first").readBytes()
            assertArrayEquals(a,save(renderer,bytes,fixed.copy(grainSeed=888),"second").readBytes())
            assertFalse(a.contentEquals(save(renderer,bytes,fixed.copy(finish=leak),"different").readBytes()))
        } finally { renderer.close() }
    }
}
