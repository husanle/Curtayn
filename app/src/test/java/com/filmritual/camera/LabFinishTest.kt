package com.filmritual.camera

import org.junit.Assert.*
import org.junit.Test

class LabFinishTest {
    @Test fun existingInstallsHaveNoDefects() {
        for (invalid in listOf(null,"","oops","1,50,5,0,1,100,0|bad")) {
            assertEquals(LabFinish(), LabFinish.decode(invalid))
        }
        assertFalse(LabFinish().active)
        assertTrue(LabFinish().marks(99).isEmpty())
    }

    @Test fun fixedExposureSurvivesPersistenceAndSeparateRerolls() {
        val lab = LabFinish(fixed=47, grainKey=12, grainSize=147, leak=LabLeak.CORNER)
            .update(LabFault.LEAK, LabSetting(75,LabSide.RIGHT, LabCount.SINGLE))
            .update(LabFault.SCRATCH, LabSetting(49,LabSide.TOP,LabCount.SEVERAL,109))
        val saved = LabFinish.decode(lab.encode())
        assertEquals(lab,saved)
        assertArrayEquals(lab.marks(47),saved.marks(835),0f)
        assertEquals(lab.grain(47),saved.grain(835))
        assertEquals(lab.grain(47),lab.copy(pattern=35).grain(47))
        assertArrayEquals(lab.marks(47),lab.copy(grainKey=35).marks(47),0f)
        assertNotEquals(lab.grain(47),lab.copy(grainKey=35).grain(47))
        assertFalse(lab.marks(47).contentEquals(lab.copy(pattern=35).marks(47)))
        assertArrayEquals(lab.marks(47).take(12).toFloatArray(),
            lab.copy(manual=lab.manual-LabFault.SCRATCH).marks(47),0f)
    }

    @Test fun automaticMixIsSparseAndChangesAcrossExposures() {
        val lab=LabFinish(automatic=true)
        val choices=(0..999).map { lab.chosen(it) }
        assertEquals(LabFault.entries.toSet(),choices.flatten().toSet())
        assertTrue(choices.all { it.size in 1..2 && it.toSet().size==it.size })
        assertTrue(choices.count { it.size==1 } in 690..830)
        for(i in 0..50){
            assertFalse(lab.marks(i).contentEquals(lab.marks(i+1)))
            assertArrayEquals(lab.marks(i),lab.marks(i),0f)
            assertNotEquals(lab.grain(i), lab.grain(i+1))
        }
    }

    @Test fun allMarksFitGlesUniformsAndRespectTuning() {
        val lab=LabFinish(manual=LabFault.entries.associateWith { LabSetting(75,LabSide.BOTTOM,LabCount.SEVERAL) })
        for(i in 0..99){
            val marks=lab.marks(i)
            assertTrue(marks.size in (16*12)..(24*12))
            for(j in marks.indices step 12) {
                assertTrue(marks[j] in 0f..9f)
                assertEquals(3f,marks[j+1],0f)
                assertTrue(marks[j+6]>0f && marks[j+7]>0f)
            }
        }
        assertTrue(LabFinish().update(LabFault.LEAK,LabSetting(0)).marks(1).isEmpty())
    }
}
