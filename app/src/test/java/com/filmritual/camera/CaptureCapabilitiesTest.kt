package com.filmritual.camera

import android.graphics.ImageFormat
import android.util.Size
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class CaptureCapabilitiesTest {
    @Test fun useLargestOfTheSameLensScanAndSessionEvenWhenLaterMetadataIsIncomplete() {
        val scanned = CaptureCapabilities(listOf(Size(8192, 6144), Size(0, 0)), emptyList())
        val partial = CaptureCapabilities(listOf(Size(4000, 3000)), emptyList(), ordinaryYuv = listOf(Size(4096, 3072)))
        assertEquals(Size(8192,6144), partial.merged(scanned).target!!.size)
        val ultra = partial.copy(maximumYuv = listOf(Size(16384,12288)))
        assertEquals(Size(16384,12288), ultra.merged(scanned).target!!.size)
        assertEquals(100, PHOTO_JPEG_QUALITY)
    }
    @Test fun sameLensUsesItsLargestNativePathWhileKeepingLogicalFallbackSeparate() {
        val main = CameraPath("0", null, 24.0, 6f)
        val sensor = main.copy(physical = "2")
        val binned = CaptureCapabilities(listOf(Size(4000, 3000)), emptyList())
        val full = binned.copy(maximumYuv = listOf(Size(8192, 6144)))
        val routes = listOf(CameraRoute(main), CameraRoute(sensor), CameraRoute(main, true))
        assertEquals(listOf(routes[1], routes[0], routes[2]),
            routes.preferLargestNative { if (it == main) binned else full })
        assertEquals(routes, routes.preferLargestNative { binned })
        assertEquals(full.target, binned.merged(full).target)
    }
    @Test fun higherSensorRouteBeatsBinnedLogicalUnlessUserForcesCompatibility() {
        val main = CameraPath("0", null, 24.0, 6f)
        val sensor = CameraPath("0", "3", 85.0, 14f)
        val routes = listOf(CameraRoute(main, true), CameraRoute(sensor))
        val small = CaptureCapabilities(listOf(Size(4000,3000)), emptyList())
        val full = small.copy(maximum = listOf(Size(8192,6144)))
        assertEquals(routes.reversed(), routes.preferLargestNative { if (it == main) small else full })
        assertEquals(routes, routes.preferLargestNative(false) { if (it == main) small else full })
        assertEquals(routes, routes.preferLargestNative { small })
    }
    @Test fun alternatePixelFormatNeverLowersResolution() {
        val full = Size(8192,6144)
        val caps = CaptureCapabilities(emptyList(), listOf(full), listOf(full), listOf(Size(4000,3000)))
        val jpeg = caps.target!!
        assertEquals(ImageFormat.JPEG, jpeg.format)
        assertEquals(CaptureTarget(full, CapturePixelMode.MAXIMUM, ImageFormat.YUV_420_888), caps.alternateFor(jpeg))
        assertNull(caps.copy(maximumYuv = emptyList()).alternateFor(jpeg))
    }
    @Test fun highestPixelModeWinsOverOrdinaryBinnedJpeg() {
        val caps=CaptureCapabilities(listOf(Size(4096,3072)),listOf(Size(8192,6144)))
        assertEquals(CaptureTarget(Size(8192,6144),CapturePixelMode.MAXIMUM),caps.target)
    }
    @Test fun fullResolutionYuvIsUsedWhenJpegIsOnlyBinned() {
        val caps=CaptureCapabilities(listOf(Size(4000,3000)),emptyList(),listOf(Size(16000,12000)))
        assertEquals(ImageFormat.YUV_420_888,caps.target!!.format)
        assertEquals(Size(16000,12000),caps.target!!.size)
    }
    @Test fun jpegWinsAtEqualResolutionAndNoSizesMeansUnsupported() {
        assertEquals(ImageFormat.JPEG,CaptureCapabilities(listOf(Size(8000,6000)),listOf(Size(8000,6000)),listOf(Size(8000,6000))).target!!.format)
        assertNull(CaptureCapabilities(emptyList(),emptyList()).target)
    }
}
