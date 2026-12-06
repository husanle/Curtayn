package com.filmritual.camera

import androidx.exifinterface.media.ExifInterface
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoTransformTest {
    @Test fun camera2AlreadyRotatedJpegIsNotRotatedTwiceAndRawYuvStillRotates() {
        assertEquals(PhotoTransform(0),PhotoTransform.from(90,ExifInterface.ORIENTATION_NORMAL))
        assertEquals(PhotoTransform(0),PhotoTransform.from(270,ExifInterface.ORIENTATION_NORMAL))
        assertEquals(PhotoTransform(270),PhotoTransform.from(270,ExifInterface.ORIENTATION_UNDEFINED))
        assertEquals(PhotoTransform(90),PhotoTransform.from(90,ExifInterface.ORIENTATION_NORMAL,normalIsUpright=false))
    }
    @Test fun exifRotationReplacesCaptureRotationRatherThanAddingIt() {
        assertEquals(PhotoTransform(90),PhotoTransform.from(90,ExifInterface.ORIENTATION_ROTATE_90))
        assertEquals(PhotoTransform(270,true),PhotoTransform.from(90,ExifInterface.ORIENTATION_TRANSVERSE))
    }
    @Test fun transposeAndTransverseMapTheActualCorners() {
        val transpose=PhotoTransform.from(0,ExifInterface.ORIENTATION_TRANSPOSE).matrix(400,300)
        val a=floatArrayOf(0f,0f,400f,300f);transpose.mapPoints(a)
        assertArrayEquals(floatArrayOf(0f,0f,300f,400f),a,.001f)
        val b=floatArrayOf(0f,0f,400f,300f)
        PhotoTransform.from(0,ExifInterface.ORIENTATION_TRANSVERSE).matrix(400,300).mapPoints(b)
        assertArrayEquals(floatArrayOf(300f,400f,0f,0f),b,.001f)
    }
}
