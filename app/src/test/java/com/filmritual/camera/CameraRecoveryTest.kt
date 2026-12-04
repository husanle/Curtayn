package com.filmritual.camera

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Size
import androidx.concurrent.futures.CallbackToFutureAdapter
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.util.concurrent.Executor
import java.util.concurrent.TimeoutException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CameraRecoveryTest {
    private val handler = Handler(Looper.getMainLooper())
    private val direct = Executor { it.run() }
    private fun advance(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Test fun neverReturningZoomTimesOutOnceAndLateCompletionCannotRestoreIt() {
        lateinit var completer: CallbackToFutureAdapter.Completer<String>
        val future = CallbackToFutureAdapter.getFuture<String> { completer = it; "stalled zoom" }
        val results = mutableListOf<Result<String>>()
        val guard = CameraOperationGuard(handler, direct, 1800, { true }, results::add)
        guard.watch(future)
        advance(1799); assertTrue(results.isEmpty())
        advance(1); assertEquals(1, results.size)
        assertTrue(results.single().exceptionOrNull() is TimeoutException)
        completer.set("late success"); advance(10000)
        assertEquals(1, results.size)
    }
    @Test fun cancelledAndSupersededRequestsCannotAffectTheNewLens() {
        lateinit var old: CallbackToFutureAdapter.Completer<String>
        lateinit var next: CallbackToFutureAdapter.Completer<String>
        var request = 1
        val results = mutableListOf<String>()
        val first = CameraOperationGuard<String>(handler, direct, 1800, { request == 1 }) { results += "old" }
        first.watch(CallbackToFutureAdapter.getFuture { old = it; "old" })
        request = 2; first.cancel()
        val second = CameraOperationGuard<String>(handler, direct, 1800, { request == 2 }) { results += it.getOrThrow() }
        second.watch(CallbackToFutureAdapter.getFuture { next = it; "new" })
        old.set("old"); next.set("new"); advance(5000)
        assertEquals(listOf("new"), results)
    }
    @Test fun obsoleteSessionIsIgnoredEvenWithoutExplicitCancellation() {
        lateinit var completer: CallbackToFutureAdapter.Completer<String>
        var current = true
        var calls = 0
        CameraOperationGuard<String>(handler, direct, 1800, { current }) { calls++ }
            .watch(CallbackToFutureAdapter.getFuture { completer = it; "obsolete" })
        current = false; completer.set("ignored"); advance(2000)
        assertEquals(0, calls)
    }
    @Test fun oldPreviewFramesCannotMakeTheReplacementSessionReady() {
        val heartbeat = PreviewHeartbeat()
        heartbeat.begin(1, 100); heartbeat.frame(1, 101)
        heartbeat.begin(2, 200)
        assertNull(heartbeat.frame(1, 201))
        assertEquals(0, heartbeat.snapshot().frames)
        assertEquals(1L, heartbeat.frame(2, 202))
        assertEquals(202L, heartbeat.snapshot().lastAt)
        heartbeat.stop(); assertNull(heartbeat.frame(2, 203))
    }
    @Test fun frozenPreviewIsDetectedOnceButBackgroundAndCaptureHaveGrace() {
        var enabled = true
        var frameAt = SystemClock.elapsedRealtime()
        var recoveries = 0
        val watchdog = PreviewWatchdog(handler, SystemClock::elapsedRealtime, { enabled }, { frameAt }) { recoveries++ }
        watchdog.start()
        advance(2999); assertEquals(0, recoveries)
        advance(501); assertEquals(1, recoveries)
        advance(5000); assertEquals(1, recoveries)
        enabled = false; watchdog.resume(); advance(10000); assertEquals(1, recoveries)
        enabled = true; frameAt = SystemClock.elapsedRealtime(); watchdog.resume()
        advance(2500); assertEquals(1, recoveries)
        frameAt = SystemClock.elapsedRealtime(); advance(1500); assertEquals(1, recoveries)
        watchdog.stop(); advance(10000); assertEquals(1, recoveries)
    }
    @Test fun auxiliaryAndRecoveryReducePreviewWithoutReducingTheJpeg() {
        val huge = Size(16384, 12288)
        val normal = Size(4000, 3000)
        val small = Size(1920, 1440)
        assertEquals(LensCaptureProfile.FULL, initialLensProfile(false, false))
        assertEquals(LensCaptureProfile.NORMAL_PREVIEW, initialLensProfile(true, false))
        assertEquals(LensCaptureProfile.NORMAL_PREVIEW, initialLensProfile(false, true))
        assertEquals(listOf(huge), compatibleStillSizes(listOf(huge, normal, small), null, LensCaptureProfile.NORMAL_PREVIEW))
        assertEquals(listOf(huge), compatibleStillSizes(listOf(huge, normal, small), null, LensCaptureProfile.SMALL_PREVIEW))
        assertEquals(listOf(huge), compatibleStillSizes(listOf(huge), null, LensCaptureProfile.NORMAL_PREVIEW))
        assertEquals(listOf(small), compatibleStillSizes(listOf(normal, small), setOf(small), LensCaptureProfile.NORMAL_PREVIEW))
    }
}
