package com.filmritual.camera

import org.junit.Assert.*
import org.junit.Test

class XiaomiLensesTest {
    private val main = CameraPath("0", null, 24.0, 8.7f)
    private val near = CameraPath("3", null, 75.0, 12.4f)
    private val far = CameraPath("4", null, 120.0, 19.9f)
    private val pinned = near.copy(parent = "0", physical = "3")

    @Test fun onlyXiaomiFamilyRearUsesExtraRoutes() {
        assertTrue(useXiaomiLensRouting("Xiaomi", "Redmi", false))
        assertTrue(useXiaomiLensRouting("unknown", "POCO", false))
        assertTrue(useXiaomiLensRouting("REDMI", "unknown", false))
        assertFalse(useXiaomiLensRouting("Xiaomi", "Xiaomi", true))
        assertFalse(useXiaomiLensRouting("vivo", "iQOO", false))
    }

    @Test fun extraCamera2CheckIncludesVivoAndOppoFamilyOnRearOnly() {
        for (brand in listOf("vivo", "iQOO", "OPPO", "OnePlus", "realme", "Xiaomi", "Redmi", "POCO")) {
            assertTrue(checkExtraRearIds(brand,"unknown",false))
            assertTrue(checkExtraRearIds("unknown",brand,false))
            assertFalse(checkExtraRearIds(brand,brand,true))
        }
        assertFalse(checkExtraRearIds("unknown","unknown",false))
    }

    @Test fun dualTelephotoIsRetainedWithoutInventingAThirdLens() {
        val extras = listOf(near, far, near.copy(parent = "aux"), main.copy(parent = "copy"))
        assertEquals(listOf(near, far), xiaomiTeleTargets(main, listOf(main), extras, .5f, 10f))
        assertEquals(listOf(far), xiaomiTeleTargets(main, listOf(main, pinned), extras, .5f, 10f))
        assertEquals(listOf(near), xiaomiTeleTargets(main, listOf(main), extras, .5f, 4f))
    }

    @Test fun aZoomRangeOrUnknownGeometryIsNotATelephoto() {
        assertTrue(xiaomiTeleTargets(main, listOf(main), emptyList(), .5f, 100f).isEmpty())
        val invalid = listOf(near.copy(equivalent = Double.NaN), far.copy(focal = Float.NaN),
            CameraPath("wide", null, 14.0, 2.2f))
        assertTrue(xiaomiTeleTargets(main, listOf(main), invalid, .5f, 10f).isEmpty())
        assertTrue(xiaomiTeleTargets(main, listOf(main), listOf(near), null, null).isEmpty())
        assertTrue(xiaomiTeleTargets(main, emptyList(), listOf(near), .5f, 10f).isEmpty())
    }

    @Test fun camera2OnlyIdNeverGetsPassedToCameraXAsASelector() {
        val ids = setOf("3")
        val routes = xiaomiTeleRoutes(listOf(near), main, true, ids, false)
        assertEquals(listOf(CameraRoute(main, true)), routes)
        assertTrue(xiaomiTeleRoutes(listOf(near), main, false, ids, false).isEmpty())
        assertTrue(xiaomiTeleRoutes(emptyList(), main, true, ids, true).isEmpty())
        val target = OpticalTarget(routes.single(), listOf(near), listOf(main, far))
        val lock = OpticalLock(target)
        repeat(5) { lock.observe(LensReading("0", main.focal)) }
        assertFalse(lock.confirmed)
        repeat(2) { lock.observe(LensReading("3", near.focal)) }
        assertTrue(lock.confirmed)
        assertFalse(target.acceptsStill(LensReading("0", main.focal), near.focal))
        assertFalse(target.acceptsStill(null, null))
        assertFalse(target.acceptsStill(null, far.focal))
        assertTrue(target.acceptsStill(null, near.focal))
    }

    @Test fun independentModuleFirstAndPinnedStreamStillAvailableForFallback() {
        val logical = CameraRoute(main, true)
        val pair = listOf(near, pinned)
        assertEquals(listOf(CameraRoute(near), logical, CameraRoute(pinned)),
            xiaomiTeleRoutes(pair, main, true, emptySet(), false))
        assertEquals(listOf(logical, CameraRoute(pinned)),
            xiaomiTeleRoutes(listOf(pinned), main, true, emptySet(), false))
        assertEquals(listOf(CameraRoute(pinned)),
            xiaomiTeleRoutes(listOf(pinned), main, false, emptySet(), false))
        assertEquals(listOf(logical, CameraRoute(near), CameraRoute(pinned)),
            xiaomiTeleRoutes(pair, main, true, emptySet(), true))
    }
}
