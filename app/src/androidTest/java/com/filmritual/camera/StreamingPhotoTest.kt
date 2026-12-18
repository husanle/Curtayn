package com.filmritual.camera

import android.graphics.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class StreamingPhotoTest {
    @Test fun camera2ExifNormalPreservesAnAlreadyUprightJpegInTheRealRenderer() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val source=Bitmap.createBitmap(240,320,Bitmap.Config.ARGB_8888)
        Canvas(source).apply { drawColor(Color.BLUE);drawRect(0f,0f,240f,160f,Paint().apply{color=Color.RED}) }
        val original=File.createTempFile("orientation-source-",".jpg",context.cacheDir)
        original.outputStream().use{source.compress(Bitmap.CompressFormat.JPEG,100,it)};source.recycle()
        val exif=androidx.exifinterface.media.ExifInterface(original).apply {
            setAttribute(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,"1");saveAttributes()
        }
        val identity=Cube.fromLook(FilmLook(1f,1f,0f,0f,0f))
        val renderer=LutRenderer({identity},{_,e->throw AssertionError(e)},{})
        try {
            for(requested in listOf(90,270)) {
                val output=File.createTempFile("orientation-result-",".jpg",context.cacheDir)
                try {
                    val latch=CountDownLatch(1);var outcome:Result<EncodedPhoto>?=null
                    renderer.renderToFile(original.readBytes(),PhotoTransform.from(requested,exif.getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,0)),
                        FilmRender(Film.EKTAR,100,grainAmount=0f),null,null,output){outcome=it;latch.countDown()}
                    assertTrue(latch.await(60,TimeUnit.SECONDS));outcome!!.getOrThrow()
                    val bitmap=BitmapFactory.decodeFile(output.path)
                    try {
                        assertEquals(240,bitmap.width);assertEquals(320,bitmap.height)
                        assertTrue(Color.red(bitmap.getPixel(120,50))>200)
                        assertTrue(Color.blue(bitmap.getPixel(120,270))>200)
                    }finally{bitmap.recycle()}
                }finally{output.delete()}
            }
        }finally{renderer.close();original.delete()}
    }
    @Test fun yuvCaptureUsesPlaneStridesAndLimitedRangeColour() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val reader=android.media.ImageReader.newInstance(64,48,ImageFormat.YUV_420_888,2)
        val writer=android.media.ImageWriter.newInstance(reader.surface,2)
        val file=File.createTempFile("native-yuv-",".jpg",context.cacheDir)
        try {
            val input=writer.dequeueInputImage()
            if(android.os.Build.VERSION.SDK_INT>=33)input.dataSpace=android.hardware.DataSpace.DATASPACE_BT601_625
            for(channel in 0..2) {
                val plane=input.planes[channel];val width=if(channel==0)64 else 32;val height=if(channel==0)48 else 24
                for(y in 0 until height)for(x in 0 until width)
                    plane.buffer.put(y*plane.rowStride+x*plane.pixelStride,listOf(82,90,240)[channel].toByte())
            }
            writer.queueInputImage(input)
            var received:android.media.Image?=null
            for(attempt in 0..100) {received=reader.acquireNextImage();if(received!=null)break;Thread.sleep(10)}
            checkNotNull(received).use{StreamingJpeg.encodeYuv(it,file)}
            val photo=BitmapFactory.decodeFile(file.path)
            try {
                assertEquals(64,photo.width);assertEquals(48,photo.height)
                val pixel=photo.getPixel(32,24)
                assertTrue("red=${Color.red(pixel)} green=${Color.green(pixel)} blue=${Color.blue(pixel)}",Color.red(pixel)>245 && Color.green(pixel)<8 && Color.blue(pixel)<8)
            }finally{photo.recycle()}
        }finally{writer.close();reader.close();file.delete()}
    }
    @Test fun photographicGrainSamples() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        val bytes=instrumentation.context.assets.open("grain-reference.jpg").use{it.readBytes()}
        val renderer=LutRenderer({Cube.fromLook(FilmLook(1f,1f,0f,0f,0f))},{_,e->throw AssertionError(e)},{})
        try {
            for(iso in listOf(0,100,400,1600)) {
                val file=File(context.getExternalFilesDir(null),"photographic-grain-$iso.jpg")
                val latch=CountDownLatch(1);var outcome:Result<EncodedPhoto>?=null
                renderer.renderToFile(bytes,PhotoTransform(),FilmRender(Film.EKTAR,maxOf(iso,100),grainAmount=if(iso==0)0f else 1f,grainSeed=31415),null,null,file){outcome=it;latch.countDown()}
                assertTrue(latch.await(60,TimeUnit.SECONDS));val result=outcome!!.getOrThrow()
                assertTrue(result.width>500 && result.height>300)
            }
        }finally{renderer.close()}
    }
    @Test fun encodesTwoHundredMegapixelsWithoutAnImageSizedBitmap() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File.createTempFile("native-200mp-",".jpg",context.cacheDir)
        val band=Bitmap.createBitmap(20000,64,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.rgb(94,117,146))}
        try {
            StreamingJpeg(file,20000,10000).use { encoder ->
                for(top in 0 until 10000 step 64) encoder.write(band,minOf(64,10000-top))
                encoder.finish()
            }
            val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
            BitmapFactory.decodeFile(file.path,bounds)
            assertEquals(20000,bounds.outWidth);assertEquals(10000,bounds.outHeight)
        }finally{band.recycle();file.delete()}
    }
    @Test fun tiledRendererPreservesCornerColoursInEveryRotationAndMirror() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val source=Bitmap.createBitmap(320,240,Bitmap.Config.ARGB_8888)
        val c=Canvas(source);val p=Paint()
        val colours=listOf(Color.RED,Color.GREEN,Color.BLUE,Color.YELLOW)
        listOf(Rect(0,0,160,120),Rect(160,0,320,120),Rect(0,120,160,240),Rect(160,120,320,240)).forEachIndexed{i,r->p.color=colours[i];c.drawRect(r,p)}
        val bytes=ByteArrayOutputStream().apply{source.compress(Bitmap.CompressFormat.JPEG,100,this)}.toByteArray();source.recycle()
        val identity=Cube.fromLook(FilmLook(1f,1f,0f,0f,0f))
        val renderer=LutRenderer({identity},{_,e->throw AssertionError(e)},{})
        try {
            for(rotation in listOf(0,90,180,270))for(reflected in listOf(false,true)) {
                val file=File.createTempFile("rotated-",".jpg",context.cacheDir)
                val latch=CountDownLatch(1);var outcome:Result<EncodedPhoto>?=null
                val transform=PhotoTransform(rotation,reflected)
                renderer.renderToFile(bytes,transform,FilmRender(Film.EKTAR,100,grainAmount=0f),null,null,file){outcome=it;latch.countDown()}
                assertTrue(latch.await(60,TimeUnit.SECONDS));outcome!!.getOrThrow()
                val output=BitmapFactory.decodeFile(file.path)
                try {
                    assertEquals(if(rotation%180==0)320 else 240,output.width)
                    val corners=when(rotation){90->listOf(2,0,3,1);180->listOf(3,2,1,0);270->listOf(1,3,0,2);else->listOf(0,1,2,3)}
                    val expected=if(reflected)listOf(corners[1],corners[0],corners[3],corners[2])else corners
                    val points=floatArrayOf(output.width*.2f,output.height*.2f,output.width*.8f,output.height*.2f,
                        output.width*.2f,output.height*.8f,output.width*.8f,output.height*.8f)
                    for(i in 0..3) {
                        val actual=output.getPixel(points[i*2].toInt(),points[i*2+1].toInt())
                        assertTrue("rotation=$rotation reflected=$reflected corner=$i", kotlin.math.abs(Color.red(actual)-Color.red(colours[expected[i]]))<25 &&
                            kotlin.math.abs(Color.green(actual)-Color.green(colours[expected[i]]))<25 && kotlin.math.abs(Color.blue(actual)-Color.blue(colours[expected[i]]))<25)
                    }
                }finally{output.recycle();file.delete()}
            }
        }finally{renderer.close()}
    }
    @Test fun isoGrainChangesAreVisibleWithoutChangingTheMeanTone() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val source=Bitmap.createBitmap(1024,768,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.rgb(128,128,128))}
        val bytes=ByteArrayOutputStream().apply{source.compress(Bitmap.CompressFormat.JPEG,100,this)}.toByteArray();source.recycle()
        val renderer=LutRenderer({Cube.fromLook(FilmLook(1f,1f,0f,0f,0f))},{_,e->throw AssertionError(e)},{})
        val deviations=mutableListOf<Double>()
        try {
            for(iso in listOf(100,400,800,1600,3200)) {
                val file=File(context.getExternalFilesDir(null),"grain-$iso.jpg")
                val latch=CountDownLatch(1);var outcome:Result<EncodedPhoto>?=null
                renderer.renderToFile(bytes,PhotoTransform(),FilmRender(Film.EKTAR,iso,grainSeed=31415),null,null,file){outcome=it;latch.countDown()}
                assertTrue(latch.await(60,TimeUnit.SECONDS));outcome!!.getOrThrow()
                val image=BitmapFactory.decodeFile(file.path)
                try {
                    var sum=0.0;var square=0.0;var count=0
                    for(y in 16 until image.height-16 step 2)for(x in 16 until image.width-16 step 2){val value=Color.green(image.getPixel(x,y)).toDouble();sum+=value;square+=value*value;count++}
                    val mean=sum/count;val deviation=kotlin.math.sqrt(square/count-mean*mean)
                    assertEquals("ISO $iso must preserve brightness",128.0,mean,1.5)
                    deviations+=deviation
                }finally{image.recycle()}
            }
            deviations.zipWithNext().forEach{(a,b)->assertTrue("ISO deviations=$deviations",b>a*1.20)}
            assertTrue(deviations.last()>deviations.first()*3.5)
        }finally{renderer.close()}
    }
    @Test fun presetsCropOnceAtNativeScaleAndLeaveTheOriginalViewIntact() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = Bitmap.createBitmap(1400, 1000, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(source)
        val paint = Paint().apply { color = Color.WHITE }
        canvas.drawColor(Color.BLACK)
        // The size of this asymmetric mark must not change in either crop.
        canvas.drawRect(700f, 450f, 800f, 550f, paint)
        val bytes = ByteArrayOutputStream().apply { source.compress(Bitmap.CompressFormat.JPEG, 100, this) }.toByteArray()
        source.recycle()
        val renderer = LutRenderer({ Cube.fromLook(FilmLook(1f, 1f, 0f, 0f, 0f)) }, { _, e -> throw AssertionError(e) }, {})
        try {
            for (rotation in listOf(0, 90, 180, 270)) for (mm in listOf(35, 50, 24)) {
                val look = FilmRender(Film.EKTAR, 100, grainAmount = 0f)
                val file = File.createTempFile("lens-frame-", ".jpg", context.cacheDir)
                val latch = CountDownLatch(1)
                var outcome: Result<EncodedPhoto>? = null
                renderer.renderToFile(bytes, PhotoTransform(rotation), look, null, null, file, 24.0/mm) {
                    outcome = it
                    latch.countDown()
                }
                assertTrue(latch.await(30, TimeUnit.SECONDS))
                outcome!!.getOrThrow()
                val output = BitmapFactory.decodeFile(file.path)
                try {
                    val w = if (rotation % 180 == 0) 1400 else 1000
                    val h = if (rotation % 180 == 0) 1000 else 1400
                    assertEquals(Math.round(w * 24f / mm), output.width)
                    assertEquals(Math.round(h * 24f / mm), output.height)
                    val count = if (rotation % 180 == 0)
                        (0 until output.width).count { Color.red(output.getPixel(it, output.height / 2)) > 128 }
                    else (0 until output.height).count { Color.red(output.getPixel(output.width / 2, it)) > 128 }
                    assertEquals(100, count)
                } finally { output.recycle(); file.delete() }
            }
        } finally { renderer.close() }
    }

    @Test fun filmEdgesAndInstantPaperMatchTheExistingPhotoPlacement() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val source=Bitmap.createBitmap(800,600,Bitmap.Config.ARGB_8888)
        val c=Canvas(source);val p=Paint()
        for(y in 0 until 600){p.color=Color.rgb(y*255/600,90,170);c.drawLine(0f,y.toFloat(),800f,y.toFloat(),p)}
        val bytes=ByteArrayOutputStream().apply{source.compress(Bitmap.CompressFormat.JPEG,100,this)}.toByteArray();source.recycle()
        val renderer=LutRenderer({Cube.fromLook(FilmLook(1f,1f,0f,0f,0f))},{_,e->throw AssertionError(e)},{})
        try {
            val formats=listOf<InstantFormat?>(null)+InstantFormat.entries
            for(format in formats)for(rotation in listOf(0,90,180,270)) {
                val look=FilmRender(Film.EKTAR,400,grainAmount=.7f,instantFrame=format!=null,instantFormat=format ?: InstantFormat.POLAROID,instantRotation=rotation,grainSeed=7142)
                val edge=if(format==null)FilmEdge(Film.EKTAR,3)else null
                val file=File.createTempFile("frame-",".jpg",context.cacheDir)
                val latch=CountDownLatch(2);var streamed:Result<EncodedPhoto>?=null;var golden:Result<Bitmap>?=null
                renderer.renderToFile(bytes,PhotoTransform(rotation),look,edge,null,file){streamed=it;latch.countDown()}
                renderer.render(bytes,rotation,look,edge,null){golden=it;latch.countDown()}
                assertTrue(latch.await(60,TimeUnit.SECONDS));streamed!!.getOrThrow()
                val reference=golden!!.getOrThrow();val output=BitmapFactory.decodeFile(file.path)
                try {
                    assertEquals(reference.width,output.width);assertEquals(reference.height,output.height)
                    var error=0.0;var count=0
                    for(y in 4 until output.height-4 step 11)for(x in 4 until output.width-4 step 11) {
                        val a=reference.getPixel(x,y);val b=output.getPixel(x,y)
                        error+=kotlin.math.abs(Color.red(a)-Color.red(b))+kotlin.math.abs(Color.green(a)-Color.green(b))+kotlin.math.abs(Color.blue(a)-Color.blue(b));count+=3
                    }
                    assertTrue("format=$format rotation=$rotation mean error=${error/count}",error/count<5.0)
                }finally{reference.recycle();output.recycle();file.delete()}
            }
        }finally{renderer.close()}
    }
}
