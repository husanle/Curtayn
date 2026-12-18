package com.filmritual.camera

import org.junit.Assert.*
import org.junit.Test

class LensFramingTest {
    private val rear = CameraState(available = setOf(14, 24, 75, 120), current = 24,
        visibility = CameraVisibility(mainFocal = 24), lensLabels = mapOf(14 to "超广角", 24 to "主摄", 75 to "长焦 1", 120 to "长焦 2"),
        lensEquivalents = mapOf(14 to 13.6, 24 to 24.0, 75 to 75.0, 120 to 120.0))
    private val main = CameraPath("0", null, 24.0, 6.8f)
    private val tele = CameraPath("0", "3", 75.0, 15.1f)
    private val viaZoom = OpticalTarget(CameraRoute(main, true), listOf(tele), listOf(main))

    @Test fun bothPresetsAreRelativeToTheSensorNeverEachOther() {
        val choices = rear.framingOptions()
        assertEquals(listOf(35, 50), choices.map { it.mm })
        assertEquals(listOf(24, 24), choices.map { it.lens })
        assertEquals(24.0 / 35, choices.first().fraction, 1e-8)
        val frame = rear.copy(framingMm = 35, cropFraction = 24.0 / 35).framingFor(50)!!
        assertEquals(.48, frame.fraction, 1e-8)
        assertEquals(NativeWindow(2080, 1560, 3840, 2880), nativeWindow(8000, 6000, frame.fraction))
        assertEquals(NativeWindow(0, 0, 8000, 6000), nativeWindow(8000, 6000, 1.0))
        assertEquals(260f, sensorPoint(0f, 1000f, .48), .001f)
        assertEquals(740f, sensorPoint(1000f, 1000f, .48), .001f)
        val near = rear.copy(available = setOf(24), lensEquivalents = mapOf(24 to 35.7))
        assertEquals(1.0, near.framingFor(35)!!.fraction, 0.0)
        assertEquals("35.7mm · 原生", near.copy(framingMm = 35).finderLensText { it })
        assertEquals(4, rear.available.size)
        assertEquals(75, cameraTeleCandidate(rear))
    }

    @Test fun nativeOrNearestWiderModuleIsPreferredAndUnavailableLensesAreSkipped() {
        val state = rear.copy(available = rear.available + 48, lensEquivalents = rear.lensEquivalents + (48 to 48.0))
        assertEquals(48, state.framingFor(50)!!.lens)
        assertEquals(24, state.framingFor(35)!!.lens)
        assertEquals(24, state.framingFor(50, setOf(48))!!.lens)
        val native = state.copy(lensEquivalents = state.lensEquivalents + (48 to 49.8)).framingFor(50)!!
        assertEquals(1.0, native.fraction, 0.0)
        assertFalse(native.simulated)
        assertNull(state.copy(available = setOf(75, 120)).framingFor(50))
    }

    @Test fun noInventedFocalsOrSelfiePresets() {
        assertTrue(rear.copy(frontCamera = true).framingOptions().isEmpty())
        assertTrue(rear.copy(lensEquivalents = mapOf(24 to Double.NaN)).framingOptions().isEmpty())
        assertNull(rear.teleCrop(75))
        val failed = rear.copy(cropOffers = setOf(75))
        assertEquals(LensFraming(24, 75, .32), failed.teleCrop(75))
        assertEquals("13.6mm", 13.6.mmText())
        assertNull(Double.NaN.mmText())
    }

    @Test fun mainCropAndOldConfirmationCannotUnlockALogicalTelephoto() {
        assertTrue(OpticalLock(null).confirmed)
        val gate = OpticalLock(viaZoom)
        assertFalse(gate.confirmed)
        repeat(4) { gate.observe(LensReading("0", 15.1f)) }
        assertFalse(gate.confirmed)
        gate.observe(LensReading("3", 15.1f))
        assertFalse(gate.confirmed)
        gate.observe(LensReading("3", 15.1f))
        assertTrue(gate.confirmed)
        gate.observe(LensReading("0", 6.8f))
        assertFalse(gate.confirmed)
        assertFalse(OpticalLock(viaZoom).confirmed)
    }

    @Test fun missingOrAmbiguousEvidenceCannotConfirmLogicalZoom() {
        assertFalse(viaZoom.acceptsStill(null, null))
        assertFalse(viaZoom.acceptsStill(LensReading("0", 6.8f), 15.1f))
        assertFalse(viaZoom.acceptsStill(null, 6.8f))
        assertTrue(viaZoom.acceptsStill(null, 15.1f))
        assertTrue(viaZoom.acceptsStill(LensReading("3", 15.1f), null))
        val similar = main.copy(focal = 15.0f)
        assertFalse(logicalLensConfirmed(listOf(tele), null, 15.1f, listOf(similar)))
    }

    @Test fun dedicatedTelephotoOutputHasSeparateMetadata() {
        val direct = OpticalTarget(CameraRoute(tele), listOf(tele), listOf(main))
        assertTrue(direct.matches(LensReading("0", 15.1f, "3")))
        assertFalse(direct.matches(LensReading("0", 6.8f, "3")))
        assertFalse(direct.matches(LensReading("0", 6.8f)))
        val independent = OpticalTarget(CameraRoute(tele.copy(parent = "3", physical = null)), listOf(tele), listOf(main))
        assertTrue(independent.matches(LensReading(null, null)))
        assertFalse(independent.matches(LensReading(null, 6.8f)))
    }
}
