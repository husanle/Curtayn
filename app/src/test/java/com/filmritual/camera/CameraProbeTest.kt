package com.filmritual.camera

import android.content.Intent
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CameraProbeTest {
    private fun camera(vararg focals: Int) = CameraState(ready = true, current = 24, available = focals.toSet(),
        visibility = CameraVisibility(true, setOf("0", "1"), setOf("0"), emptySet(), 24))
    @Test fun k80OnlyMainCameraDoesNotInventWideOrTeleCandidates() {
        val onlyMain = camera(24)
        assertNull(cameraWideCandidate(onlyMain)); assertNull(cameraTeleCandidate(onlyMain))
        assertEquals(CameraProbeResult.MAIN_ONLY, cameraProbeResult(onlyMain))
        assertTrue(cameraShortReport(onlyMain, "com.filmritual.camera.cube").contains("Camera2=0, 1"))
    }
    @Test fun discoveredPhysicalMetadataAloneIsNotACameraSuccess() {
        val metadata = camera(24).let { it.copy(visibility = it.visibility.copy(physicalIds = setOf("wide"))) }
        assertEquals(CameraProbeResult.METADATA_ONLY, cameraProbeResult(metadata))
        assertNull(cameraWideCandidate(metadata))
        val all = camera(14, 24, 85)
        assertEquals(14, cameraWideCandidate(all)); assertEquals(85, cameraTeleCandidate(all))
        assertEquals(CameraProbeResult.CANDIDATE, cameraProbeResult(all.copy(current = 85, ready = false)))
        assertEquals(CameraProbeResult.SELECTED, cameraProbeResult(all.copy(current = 85)))
    }
    @Test fun frontCameraDoesNotPretendToHaveRearAuxiliaries() {
        val front = camera(14, 24, 85).let { it.copy(visibility = it.visibility.copy(front = true)) }
        assertNull(cameraWideCandidate(front)); assertNull(cameraTeleCandidate(front))
        assertEquals(CameraProbeResult.FRONT, cameraProbeResult(front))
    }
    @Test fun reportCanBeSharedAsTextWithoutFilesOrPhotoPermissions() {
        val report = cameraShortReport(camera(24), "org.codeaurora.snapcam")
        val intent = cameraReportShareIntent(report)
        assertEquals(Intent.ACTION_SEND, intent.action); assertEquals("text/plain", intent.type)
        assertEquals(report, intent.getStringExtra(Intent.EXTRA_TEXT))
        assertFalse(intent.hasExtra(Intent.EXTRA_STREAM)); assertNull(intent.clipData)
    }
}
