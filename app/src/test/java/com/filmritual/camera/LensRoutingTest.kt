package com.filmritual.camera

import org.junit.Assert.*
import org.junit.Test

class LensRoutingTest {
    @Test fun logicalCropOnMainDoesNotConfirmATelephotoButPhysicalResultsDo() {
        val tele=listOf(CameraPath("0","tele",85.0,22.4f))
        assertFalse(logicalLensConfirmed(tele,"main",6.8f))
        assertFalse(logicalLensConfirmed(tele,null,null))
        assertTrue(logicalLensConfirmed(tele,"tele",null))
        assertTrue(logicalLensConfirmed(tele,null,22.4f))
        assertTrue(preferAutomaticLogicalRoute("vivo"));assertTrue(preferAutomaticLogicalRoute("iQOO"))
        assertFalse(preferAutomaticLogicalRoute("samsung"))
    }
    @Test fun teleSensorMountedOppositeMainUsesItsOwnOrientationInAllFourPoses() {
        assertEquals(listOf(270,180,90,0),(0..3).map{jpegRotationForSensor(270,it,false)})
        assertEquals(listOf(90,0,270,180),(0..3).map{jpegRotationForSensor(90,it,false)})
        assertEquals(listOf(90,180,270,0),(0..3).map{jpegRotationForSensor(90,it,true)})
    }
    @Test fun xiaomiUltraAndVivoMetadataFallbackRequiresActualOpticalEvidence() {
        assertEquals(120.0,missingLensEquivalent("Xiaomi","Xiaomi 12S Ultra","thor",20f,floatArrayOf(4.1f),8.7f)!!,0.0)
        assertEquals(75.0,missingLensEquivalent("Xiaomi","Xiaomi 14 Ultra","aurora",12.4f,floatArrayOf(1.8f),8.7f)!!,0.0)
        assertEquals(120.0,missingLensEquivalent("Xiaomi","Xiaomi 14 Ultra","aurora",20f,floatArrayOf(2.5f),8.7f)!!,0.0)
        assertEquals(70.0,missingLensEquivalent("Xiaomi","Xiaomi 15 Ultra","xuanyuan",12.4f,floatArrayOf(1.8f),8.7f)!!,0.0)
        assertEquals(100.0,missingLensEquivalent("Xiaomi","Xiaomi 15 Ultra","xuanyuan",22f,floatArrayOf(2.6f),8.7f)!!,0.0)
        assertEquals(85.0,missingLensEquivalent("vivo","vivo X200 Pro","",22.4f,floatArrayOf(2.67f),6.8f)!!,0.0)
        assertNull(missingLensEquivalent("vivo","vivo X200 Pro","",6.8f,floatArrayOf(1.57f),6.8f))
        assertNull(missingLensEquivalent("vivo","V2217A","",6f,null,6f))
    }
    @Test fun x200ProLabelsReportReal37xRatherThanCreatingA3xCrop() {
        val state=CameraState(available=setOf(23,85),lensLabels=mapOf(23 to "主摄",85 to "长焦"),
            lensEquivalents=mapOf(23 to 23.0,85 to 85.0),visibility=CameraVisibility(mainFocal=23))
        assertEquals("长焦 3.7×",state.lensLabel(85))
        assertEquals("长焦",state.lensButtonLabel(85))
        assertEquals("主摄",state.lensLabel(23));assertFalse(69 in state.available)
    }
}
