package com.filmritual.camera

import org.junit.Assert.*
import org.junit.Test

class LensMetadataFallbackTest {
    @Test fun xiaomi13UltraMissingGeometryCanUseItsMeasuredOpticsAndAperture() {
        assertEquals(75.0,missingLensEquivalent("Xiaomi","2304FPN6DC","ishtar",12.4f,floatArrayOf(1.8f),8.72f)!!,0.0)
        assertEquals(120.0,missingLensEquivalent("Xiaomi","2304FPN6DG","ishtar",19.9f,floatArrayOf(3f),8.72f)!!,0.0)
        assertEquals(12.0,missingLensEquivalent("Xiaomi","Xiaomi 13 Ultra","ishtar",2.2f,floatArrayOf(1.8f),8.72f)!!,0.0)
        assertNull(missingLensEquivalent("Xiaomi","2304FPN6DC","ishtar",8.72f,floatArrayOf(1.9f,4f),8.72f))
    }
    @Test fun unknownDevicesAndInsufficientEvidenceDoNotInventTelephotoViews() {
        assertNull(missingLensEquivalent("Xiaomi","Redmi K80","zorn",12.4f,floatArrayOf(1.8f),8.72f))
        assertNull(missingLensEquivalent("Xiaomi","2304FPN6DG","ishtar",12.4f,null,8.72f))
        assertNull(missingLensEquivalent("vivo","2304FPN6DG","ishtar",12.4f,floatArrayOf(1.8f),8.72f))
        assertNull(missingLensEquivalent("Xiaomi","2304FPN6DG","ishtar",Float.NaN,floatArrayOf(1.8f),8.72f))
        assertEquals(75.0,intrinsicLensEquivalent(23.0,75f/23,1f)!!,.0001)
        assertNull(intrinsicLensEquivalent(23.0,1f,1f))
        assertNull(intrinsicLensEquivalent(Double.NaN,3f,1f))
    }
    @Test fun anAdvertisedRgbModuleWithoutFovStaysSelectableWithoutFakeMillimetres() {
        val main=CameraPath("0",null,23.0,8.72f)
        val tele=CameraPath("0","tele-physical",Double.NaN,12.4f)
        val paths=lensPaths(listOf(main,tele))
        assertEquals(2,paths.size)
        val unknown=paths.entries.single{tele in it.value}.key
        assertTrue(unknown<0);assertTrue(paths[unknown]!!.first().equivalent.isNaN())
        assertTrue(nativeLensLabels(paths.keys,23,equivalents=paths.mapValues{it.value.first().equivalent}).getValue(unknown).startsWith("镜头"))
        val state=CameraState(ready=true,current=23,available=paths.keys,lensEquivalents=paths.mapValues{it.value.first().equivalent},
            visibility=CameraVisibility(true,setOf("0"),setOf("0"),setOf("tele-physical"),23))
        assertEquals(unknown,cameraUnclassifiedCandidate(state));assertEquals(CameraProbeResult.CANDIDATE,cameraProbeResult(state))
    }
}
