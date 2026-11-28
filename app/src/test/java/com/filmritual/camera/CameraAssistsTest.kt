package com.filmritual.camera

import org.junit.Assert.*
import org.junit.Test

class CameraAssistsTest {
    @Test fun switchingToManualRequiresARealWindBeforeEveryExposure() {
        val automatic = Roll(Film.EKTAR).forAdvanceMode(true)
        val manual = automatic.switchAdvanceMode(false)
        assertEquals(Phase.NEEDS_WIND, manual.phase)
        assertEquals(manual, manual.press())
        val first = manual.wind().press().complete(true, false)
        assertEquals(1, first.frames)
        assertEquals(Phase.NEEDS_WIND, first.phase)
        assertEquals(first, first.press())
        assertEquals(Phase.ARMED, first.switchAdvanceMode(true).phase)
        assertEquals(2, first.switchAdvanceMode(true).press().complete(true, true).frames)
    }
    @Test fun autoAdvanceArmsOnLoadAndAfterExactlyOneSuccessfulExposure() {
        var roll = Roll(Film.EKTAR).forAdvanceMode(true)
        assertEquals(Phase.ARMED, roll.phase)
        assertEquals(0, roll.frames)
        roll = roll.press()
        assertEquals(roll, roll.forAdvanceMode(true))
        assertEquals(roll, roll.press())
        roll = roll.complete(true, true)
        assertEquals(1, roll.frames)
        assertEquals(Phase.ARMED, roll.phase)
        assertEquals(roll, roll.complete(true, true))
        assertEquals(roll, roll.forAdvanceMode(false))
        assertEquals(Phase.NEEDS_WIND, roll.press().complete(true, false).phase)
        assertEquals(roll, roll.press().complete(false, true))
    }
    @Test fun horizontalGuideHandlesPortraitLandscapeAndFlatPhone() {
        for ((x, y) in listOf(0f to 9.8f, 9.8f to 0f, 0f to -9.8f, -9.8f to 0f)) {
            assertTrue(horizonReading(x, y)!!.aligned)
            for (rotation in 0..3) assertTrue(horizonReading(x, y, rotation)!!.aligned)
        }
        assertEquals(45f, horizonReading(6f, 6f)!!.angle, .01f)
        assertFalse(horizonReading(6f, 6f)!!.aligned)
        assertNull(horizonReading(0f, 0f))
        assertNull(horizonReading(Float.NaN, 9.8f))
        assertTrue(horizonReading(.08f, 9.8f)!!.aligned)
    }
}
