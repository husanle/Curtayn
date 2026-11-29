package com.filmritual.camera

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class K80ProbeTest {
    private val mainOnly = CameraState(ready = true, current = 25, available = setOf(25),
        visibility = CameraVisibility(true, setOf("0", "1"), setOf("0"), emptySet(), 25))

    @Test fun suppliedK80VisibilityDoesNotPretendThereIsAnUltrawide() {
        assertNull(k80WideCandidate(mainOnly))
        assertEquals(K80ProbeResult.MAIN_ONLY, k80ProbeResult(mainOnly))
        assertEquals(K80ProbeResult.WAITING, k80ProbeResult(CameraState()))
        assertTrue(k80ShortReport(mainOnly, "org.codeaurora.snapcam").contains("Camera2=0, 1"))
    }

    @Test fun newlyExposedWideIsACandidateUntilChosenAndPreviewIsReady() {
        val wide = mainOnly.copy(available = setOf(16, 25),
            visibility = mainOnly.visibility.copy(publicIds = setOf("0", "1", "3"), rearIds = setOf("0", "3")))
        assertEquals(16, k80WideCandidate(wide))
        assertEquals(K80ProbeResult.WIDE_CANDIDATE, k80ProbeResult(wide))
        assertEquals(K80ProbeResult.WIDE_CANDIDATE, k80ProbeResult(wide.copy(current = 16, ready = false)))
        assertEquals(K80ProbeResult.WIDE_SELECTED, k80ProbeResult(wide.copy(current = 16)))
        assertNull(k80WideCandidate(wide.copy(available = setOf(24, 25))))
    }

    @Test fun extraMetadataAloneDoesNotEnableAnUnselectableWideLens() {
        val extra = mainOnly.copy(visibility = mainOnly.visibility.copy(physicalIds = setOf("wide")))
        assertEquals(K80ProbeResult.METADATA_ONLY, k80ProbeResult(extra))
        assertNull(k80WideCandidate(extra))
    }

    @Test fun testBuildIdentityIsSeparateFromCube() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("org.codeaurora.snapcam", context.packageName)
        assertEquals("Curtayn K80 Test", context.getString(R.string.app_name))
        assertEquals("0.3.10-k80.1", context.packageManager.getPackageInfo(context.packageName, 0).versionName)
    }

    @Test fun sharingContainsTheCapturedReportAndLetsTheUserChooseTheTarget() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val report = k80FullReport(context, mainOnly, false)
        assertTrue(report.contains("current=25 available=[25]"))
        assertTrue(report.contains("org.codeaurora.snapcam"))
        val intent = k80ReportShareIntent(report)
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("text/plain", intent.type)
        assertEquals(report, intent.getStringExtra(Intent.EXTRA_TEXT))
        assertFalse(intent.hasExtra(Intent.EXTRA_STREAM))
        assertNull(intent.component)
        assertNull(intent.`package`)
    }
}
