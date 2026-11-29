package com.filmritual.camera

import android.util.Size
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CameraCompatibilityTest {
    private val primary = CameraPath("main", null, 24.0, 6f)
    private val wide = CameraPath("main", "wide-only", 14.0, 2f)
    private val tele = CameraPath("tele", null, 85.0, 15f)

    @Test fun directAndLogicalRoutesCanRecoverTheSameDetectedModule() {
        assertEquals(listOf(CameraRoute(wide), CameraRoute(primary, true)), cameraRoutes(listOf(wide), primary, true, false))
        assertEquals(listOf(CameraRoute(primary, true), CameraRoute(wide)), cameraRoutes(listOf(wide), primary, true, true))
        assertEquals(listOf(CameraRoute(tele)), cameraRoutes(listOf(tele), primary, false, true))
        assertEquals(listOf(CameraRoute(primary)), cameraRoutes(listOf(primary), primary, true, true))
        assertTrue(cameraRoutes(emptyList(), null, false, true).isEmpty())
    }

    @Test fun intrinsicGeometryRecoversMissingSensorSizeWithoutBorrowingTheMainLens() {
        val fromCalibration = cameraEquivalent(null, null, null, 2000f, 2000f, 4000, 3000)
        assertEquals(17.30664, fromCalibration!!, .0001)
        assertEquals(43.2666 * 6 / 10, cameraEquivalent(6f, 8f, 6f, null, null, null, null)!!, .0001)
        assertNull(cameraEquivalent(null, 8f, 6f, 0f, 2000f, 4000, 3000))
        assertNull(cameraEquivalent(6f, 0f, Float.NaN, null, null, null, null))
    }

    @Test fun physicalJpegSizesAndRegularResolutionAreRespected() {
        val huge = Size(8192, 6144)
        val normal = Size(4000, 3000)
        val small = Size(1920, 1440)
        val offered = listOf(huge, normal, small)
        assertEquals(offered, compatibleStillSizes(offered, null, LensCaptureProfile.FULL))
        assertEquals(listOf(normal, small), compatibleStillSizes(offered, null, LensCaptureProfile.COMPATIBLE))
        assertEquals(listOf(small), compatibleStillSizes(offered, setOf(small), LensCaptureProfile.FULL))
        assertTrue(compatibleStillSizes(offered, emptySet(), LensCaptureProfile.COMPATIBLE).isEmpty())
        assertTrue(compatibleStillSizes(listOf(huge), null, LensCaptureProfile.COMPATIBLE).isEmpty())
    }

    @Test fun physicalOnlyIdsStaySelectableAndRealHardwareAliasesDoNotDuplicate() {
        val standaloneWide = CameraPath("wide-only", null, 15.6, 2f)
        val result = lensPaths(listOf(primary, wide, tele, standaloneWide))
        assertEquals(3, result.size)
        assertTrue(result.values.any { wide in it && standaloneWide in it })
        assertTrue(result.values.flatten().contains(tele))
    }
}
