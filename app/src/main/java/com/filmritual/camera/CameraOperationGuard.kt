package com.filmritual.camera

import android.os.Handler
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.Executor
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean

/** Settles once even when a camera-control future never returns or completes after recovery. */
internal class CameraOperationGuard<T>(private val handler: Handler, private val executor: Executor,
    private val timeoutMs: Long, private val current: () -> Boolean, private val result: (Result<T>) -> Unit) {
    private val settled = AtomicBoolean(false)
    private val timeout = Runnable { finish(Result.failure(TimeoutException("变焦等待超时"))) }
    fun watch(future: ListenableFuture<T>) {
        handler.postDelayed(timeout, timeoutMs)
        future.addListener({ finish(runCatching { future.get() }) }, executor)
    }
    private fun finish(value: Result<T>) {
        if (!settled.compareAndSet(false, true)) return
        handler.removeCallbacks(timeout)
        if (current()) result(value)
    }
    fun cancel() { settled.set(true); handler.removeCallbacks(timeout) }
}

internal data class PreviewPulse(val generation: Int, val frames: Long, val lastAt: Long)

/** Counts actual presented preview frames, not metadata callbacks or pixel changes. */
internal class PreviewHeartbeat {
    private var pulse = PreviewPulse(-1, 0, 0)
    @Synchronized fun begin(generation: Int, now: Long) { pulse = PreviewPulse(generation, 0, now) }
    @Synchronized fun frame(generation: Int, now: Long): Long? {
        if (pulse.generation != generation) return null
        pulse = PreviewPulse(generation, pulse.frames + 1, now)
        return pulse.frames
    }
    @Synchronized fun snapshot(): PreviewPulse = pulse
    @Synchronized fun stop() { pulse = PreviewPulse(-1, 0, 0) }
}

internal class PreviewWatchdog(private val handler: Handler, private val now: () -> Long,
    private val enabled: () -> Boolean, private val lastFrameAt: () -> Long, private val onStall: () -> Unit) {
    private var running = false
    private var notified = false
    private var graceUntil = 0L
    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            val time = now()
            if (!enabled()) graceUntil = time + 3000
            else if (!notified && time >= graceUntil && time - lastFrameAt() >= 2500) {
                notified = true
                onStall()
            }
            if (running) handler.postDelayed(this, 500)
        }
    }
    fun start() { if (!running) { running = true; resume(); handler.postDelayed(tick, 500) } }
    fun resume() { graceUntil = now() + 3000; notified = false }
    fun stop() { running = false; handler.removeCallbacks(tick) }
}
