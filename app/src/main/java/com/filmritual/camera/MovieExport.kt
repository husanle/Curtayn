package com.filmritual.camera

import android.content.ContentValues
import android.content.Context
import android.media.*
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import android.view.Surface
import java.nio.ByteBuffer
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlin.math.roundToInt

internal data class ClipSize(val width: Int, val height: Int)

internal fun fitMovie(width: Int, height: Int, longLimit: Int = 1920, shortLimit: Int = 1080,
    alignW: Int = 2, alignH: Int = 2): ClipSize {
    require(width > 0 && height > 0)
    val ratio = minOf(1.0, longLimit.toDouble() / maxOf(width, height), shortLimit.toDouble() / minOf(width, height))
    fun fit(px: Int, align: Int) = ((px * ratio).roundToInt().coerceAtMost(px) / align * align).also { require(it > 0) }
    return ClipSize(fit(width, alignW), fit(height, alignH))
}

internal const val AVC = MediaFormat.MIMETYPE_VIDEO_AVC
internal fun MediaExtractor.track(prefix: String) = (0 until trackCount).firstOrNull {
    getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith(prefix) == true
}

internal fun MediaFormat.number(key: String) =
    if (!containsKey(key)) 0 else runCatching { getNumber(key)?.toInt() ?: 0 }.getOrDefault(0)

internal data class MovieTarget(val size: ClipSize, val turn: Boolean)

// Check both encoder orientations before sacrificing pixels on phones with a short height limit.
internal fun movieTarget(w: Int, h: Int, alignW: Int, alignH: Int, supported: (Int, Int) -> Boolean): MovieTarget {
    for ((long, short) in listOf(1920 to 1080, 1280 to 720, 854 to 480, 640 to 360)) {
        for (turn in listOf(false, true)) {
            val size = fitMovie(if (turn) h else w, if (turn) w else h, long, short, alignW, alignH)
            if (supported(size.width, size.height)) return MovieTarget(size, turn)
        }
    }
    error("No compatible AVC resolution")
}

private fun encoderFormat(codec: MediaCodec, src: MediaFormat): Pair<MediaFormat, Boolean> {
    val caps = codec.codecInfo.getCapabilitiesForType(AVC).videoCapabilities!!
    val w = src.getInteger(MediaFormat.KEY_WIDTH)
    val h = src.getInteger(MediaFormat.KEY_HEIGHT)
    val (size, turn) = movieTarget(w, h, maxOf(2, caps.widthAlignment), maxOf(2, caps.heightAlignment), caps::isSizeSupported)
    val fps = src.number(MediaFormat.KEY_FRAME_RATE).takeIf { it > 0 }?.coerceAtMost(60) ?: 30
    return MediaFormat.createVideoFormat(AVC, size.width, size.height).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        setInteger(MediaFormat.KEY_BIT_RATE, caps.bitrateRange.clamp((size.width * size.height * 7).coerceIn(2_000_000, 18_000_000)))
        setInteger(MediaFormat.KEY_FRAME_RATE, fps)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
    } to turn
}

// Some CameraX profiles record AMR instead of AAC. These tracks can be copied into an MP4.
internal fun movieAudioSupported(mime: String?) = mime == MediaFormat.MIMETYPE_AUDIO_AAC ||
    mime == MediaFormat.MIMETYPE_AUDIO_AMR_NB || mime == MediaFormat.MIMETYPE_AUDIO_AMR_WB

/** Copy audio without decoding it or losing its timestamps. */
private class MovieSound(private val source: MediaExtractor, enabled: Boolean) {
    private val track = if (enabled) source.track("audio/") else null
    private val format = track?.let { source.selectTrack(it); source.getTrackFormat(it) }
    private var index = -1
    private var bytes = ByteBuffer.allocateDirect(64 * 1024)
    private val info = MediaCodec.BufferInfo()
    fun addTo(mux: MediaMuxer) {
        if (format == null) return
        require(movieAudioSupported(format.getString(MediaFormat.KEY_MIME)))
        index = mux.addTrack(format)
    }
    fun through(mux: MediaMuxer, endUs: Long, job: Job) {
        if (index < 0) return
        // AAC priming packets may have a negative PTS. Only an absent sample means EOF.
        while (source.sampleTrackIndex >= 0 && source.sampleTime <= endUs) {
            job.ensureActive()
            if (source.sampleTime < 0L) {
                if (!source.advance()) break
                continue
            }
            val n = source.sampleSize
            require(n in 1..4_194_304L)
            if (n > bytes.capacity()) bytes = ByteBuffer.allocateDirect(n.toInt())
            bytes.clear()
            val size = source.readSampleData(bytes, 0)
            if (size < 0) break
            info.set(0, size, source.sampleTime, MediaCodec.BUFFER_FLAG_KEY_FRAME)
            mux.writeSampleData(index, bytes, info)
            if (!source.advance()) break
        }
    }
}

/** Publish only after the video encoder has sent EOS and the muxer has finalized the MP4. */
internal fun transcodeMovie(context: Context, uri: Uri, keepAudio: Boolean, job: Job,
    progress: (Int) -> Unit, decoderSurface: Surface, attach: (Surface) -> Unit,
    drawFrame: (Int, Int, Long, Int, Boolean) -> Unit, detach: () -> Unit): Uri {
    val resolver = context.contentResolver
    val video = MediaExtractor()
    val audio = MediaExtractor()
    var pending: Uri? = null
    try {
        video.setDataSource(context, uri, null)
        val track = requireNotNull(video.track("video/"))
        video.selectTrack(track)
        val format = video.getTrackFormat(track)
        val rotation = format.number(MediaFormat.KEY_ROTATION)
        // The muxer carries orientation. Prevent a second, baked-in rotation by the decoder.
        format.setInteger(MediaFormat.KEY_ROTATION, 0)
        if (format.number(MediaFormat.KEY_COLOR_TRANSFER) in listOf(
                MediaFormat.COLOR_TRANSFER_ST2084, MediaFormat.COLOR_TRANSFER_HLG)) {
            throw IllegalArgumentException("HDR")
        }
        if (keepAudio) audio.setDataSource(context, uri, null)
        val sound = MovieSound(audio, keepAudio)
        val values = movieValues(context, true).apply { put(MediaStore.Video.Media.IS_PENDING, 1) }
        job.ensureActive()
        val dest = checkNotNull(resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values))
        pending = dest
        checkNotNull(resolver.openFileDescriptor(dest, "rw")).use { fd ->
            val mux = MediaMuxer(fd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            try {
                val encoder = MediaCodec.createEncoderByType(AVC)
                try {
                    val (target, turn) = encoderFormat(encoder, format)
                    val displayRotation = (rotation + if (turn) 90 else 0) % 360
                    if (displayRotation in listOf(90, 180, 270)) mux.setOrientationHint(displayRotation)
                    encoder.configure(target, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    val input = encoder.createInputSurface()
                    try {
                        attach(input)
                        encoder.start()
                        val decoder = MediaCodec.createDecoderByType(requireNotNull(format.getString(MediaFormat.KEY_MIME)))
                        try {
                            decoder.configure(format, decoderSurface, null, 0)
                            decoder.start()
                            pumpVideo(video, format, decoder, encoder, target, mux, sound, job,
                                { w, h, us -> drawFrame(w, h, us, displayRotation, turn) }, progress)
                        } finally { decoder.release() }
                    } finally {
                        try { detach() } finally { input.release() }
                    }
                } finally { encoder.release() }
                mux.stop()
            } finally { mux.release() }
        }
        job.ensureActive()
        check(resolver.update(dest, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null) == 1)
        pending = null
        return dest
    } finally {
        video.release()
        audio.release()
        pending?.let { runCatching { resolver.delete(it, null, null) } }
    }
}

private fun pumpVideo(source: MediaExtractor, format: MediaFormat, decoder: MediaCodec, encoder: MediaCodec,
    target: MediaFormat, mux: MediaMuxer, sound: MovieSound, job: Job, draw: (Int, Int, Long) -> Unit, progress: (Int) -> Unit) {
    val width = target.getInteger(MediaFormat.KEY_WIDTH)
    val height = target.getInteger(MediaFormat.KEY_HEIGHT)
    val duration = format.getLong(MediaFormat.KEY_DURATION, 0L)
    val decoded = MediaCodec.BufferInfo()
    val encoded = MediaCodec.BufferInfo()
    var inputDone = false
    var decoderDone = false
    var track = -1
    var written = 0
    var lastPts = -1L
    var lastPercent = -1
    var heartbeat = SystemClock.elapsedRealtime()
    while (true) {
        job.ensureActive()
        check(SystemClock.elapsedRealtime() - heartbeat < 20_000) { "Codec timed out" }
        // Drain before swapping a new frame to avoid back-pressure on the EGL producer.
        val out = encoder.dequeueOutputBuffer(encoded, if (decoderDone) 10_000L else 0L)
        if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            check(track < 0)
            track = mux.addTrack(encoder.outputFormat)
            sound.addTo(mux)
            mux.start()
            continue
        }
        if (out >= 0) {
            if (encoded.size > 0 && encoded.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                check(track >= 0)
                sound.through(mux, encoded.presentationTimeUs, job)
                mux.writeSampleData(track, checkNotNull(encoder.getOutputBuffer(out)), encoded)
                written++
                heartbeat = SystemClock.elapsedRealtime()
                val percent = if (duration > 0) (encoded.presentationTimeUs * 100 / duration).toInt().coerceIn(0, 99) else 0
                if (percent != lastPercent) { progress(percent); lastPercent = percent }
            }
            encoder.releaseOutputBuffer(out, false)
            if (encoded.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                check(written > 0)
                sound.through(mux, maxOf(duration, lastPts + 33_333), job)
                return
            }
            continue
        }
        if (decoderDone) continue
        if (!inputDone) {
            val slot = decoder.dequeueInputBuffer(1_000)
            if (slot >= 0) {
                val input = checkNotNull(decoder.getInputBuffer(slot))
                val size = source.readSampleData(input, 0)
                if (size < 0) {
                    decoder.queueInputBuffer(slot, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    inputDone = true
                } else {
                    decoder.queueInputBuffer(slot, 0, size, source.sampleTime, 0)
                    source.advance()
                }
            }
        }
        val slot = decoder.dequeueOutputBuffer(decoded, 5_000)
        if (slot < 0) continue
        heartbeat = SystemClock.elapsedRealtime()
        val show = decoded.size > 0 && decoded.presentationTimeUs > lastPts
        decoder.releaseOutputBuffer(slot, show)
        if (show) {
            lastPts = decoded.presentationTimeUs
            draw(width, height, lastPts)
        }
        if (decoded.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
            decoderDone = true
            encoder.signalEndOfInputStream()
        }
    }
}
