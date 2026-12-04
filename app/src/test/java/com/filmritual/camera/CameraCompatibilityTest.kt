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

    @Test fun retriesKeepTheLargestExposedJpegAndNeverSilentlyDownscale() {
        val huge = Size(8192, 6144)
        val normal = Size(4000, 3000)
        val small = Size(1920, 1440)
        val offered = listOf(huge, normal, small)
        for (profile in LensCaptureProfile.entries) {
            assertEquals(listOf(huge), compatibleStillSizes(offered, null, profile))
            assertEquals(listOf(small), compatibleStillSizes(offered, setOf(small), profile))
            assertTrue(compatibleStillSizes(offered, emptySet(), profile).isEmpty())
            assertTrue(compatibleStillSizes(listOf(normal, small), setOf(huge, normal), profile).isEmpty())
        }
        assertTrue(jpegMeetsMaximum(Size(6144, 8192), huge))
        assertFalse(jpegMeetsMaximum(normal, huge))
        assertFalse(jpegMeetsMaximum(Size(-1, -1), null))
        assertFalse(jpegMeetsMaximum(Size(0, 0), small))
    }

    @Test fun differentHardwareWithTheSameRoundedFocalRemainsSelectable() {
        val a = CameraPath("vendor-tele-a", null, 70.1, 12f)
        val b = CameraPath("vendor-tele-b", null, 70.4, 12.1f)
        val result = lensPaths(listOf(primary, wide, a, b))
        assertEquals(4, result.size)
        assertEquals(setOf(primary, wide, a, b), result.values.flatten().toSet())
        val duplicateKey = result.entries.single { it.value == listOf(b) }.key
        assertTrue(duplicateKey < 0)
        val equivalents = result.mapValues { it.value.first().equivalent }
        assertTrue(duplicateKey in compatibleFocals(24.0, .5f, 4f, result.keys, equivalents))
        assertTrue(nativeLensLabels(result.keys, 24, equivalents = equivalents).getValue(duplicateKey).startsWith("长焦"))
    }

    @Test fun logicalAliasCannotHideMultipleSimilarPhysicalModules() {
        val logical = CameraPath("0", null, 24.0, 6f)
        val main = CameraPath("0", "main-physical", 24.0, 6f)
        val macro = CameraPath("0", "macro-physical", 24.4, 6f)
        val paths = lensPaths(listOf(logical, main, macro, wide))
        assertEquals(3, paths.size)
        assertTrue(paths.values.any { logical in it && main in it })
        assertTrue(paths.values.any { macro in it && main !in it })
    }

    @Test fun physicalOnlyIdsStaySelectableAndRealHardwareAliasesDoNotDuplicate() {
        val standaloneWide = CameraPath("wide-only", null, 15.6, 2f)
        val result = lensPaths(listOf(primary, wide, tele, standaloneWide))
        assertEquals(3, result.size)
        assertTrue(result.values.any { wide in it && standaloneWide in it })
        assertTrue(result.values.flatten().contains(tele))
    }
}
