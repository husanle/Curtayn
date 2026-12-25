package com.filmritual.camera

import android.graphics.Color
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MovieExportTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun inspect(uri: Uri, audio: Boolean): Int {
        val reader = MediaExtractor()
        try {
            reader.setDataSource(context, uri, null)
            val index = requireNotNull(reader.track("video/"))
            assertEquals(audio, reader.track("audio/") != null)
            val format = reader.getTrackFormat(index)
            assertEquals(AVC, format.getString(MediaFormat.KEY_MIME))
            assertEquals(320, format.getInteger(MediaFormat.KEY_WIDTH))
            assertEquals(240, format.getInteger(MediaFormat.KEY_HEIGHT))
            reader.selectTrack(index)
            var pts = -1L
            var count = 0
            while (reader.sampleTime >= 0L) {
                // The original contains B-frames, so packet PTS are ordered only after decoding.
                if (uri.scheme != "file") assertTrue(reader.sampleTime > pts)
                pts = maxOf(pts, reader.sampleTime)
                count++
                if (!reader.advance()) break
            }
            assertEquals(18, count)
            assertTrue(pts in 1_395_000..1_440_000)
            if (audio) {
                reader.unselectTrack(index)
                reader.selectTrack(requireNotNull(reader.track("audio/")))
                reader.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                var end = 0L
                do { end = reader.sampleTime } while (reader.advance())
                assertTrue("audio end $end", end in 1_410_000..1_550_000)
            }
            return format.number(MediaFormat.KEY_ROTATION)
        } finally { reader.release() }
    }

    @Test fun gradedMovie() = runBlocking<Unit> {
        val file = File.createTempFile("test", ".mp4", context.cacheDir)
        val renderer = LutRenderer({ Cube(2, ByteArray(24) { if (it % 3 == 0) 255.toByte() else 0 }) },
            { _, e -> throw AssertionError(e) }, {})
        try {
            instrumentation.context.assets.open("video-fixture.mp4").use { input ->
                file.outputStream().use { input.copyTo(it) }
            }
            val source = Uri.fromFile(file)
            val rotation = inspect(source, true)
            assertTrue(rotation in listOf(90, 270))
            val look = FilmRender(Film.EKTAR, 100, grainAmount = 0f)
            for (audio in listOf(true, false)) {
                val saved = renderer.exportMovie(context, source, look, audio) {}
                try {
                    assertEquals(rotation, inspect(saved, audio))
                    assertTrue(saved.isAlbumMovie)
                    assertTrue(readOwnAlbum(context).any { it.uri.lastPathSegment == saved.lastPathSegment && it.uri.isAlbumMovie })
                    val reader = MediaMetadataRetriever()
                    try {
                        reader.setDataSource(context, saved)
                        val frame = requireNotNull(reader.getFrameAtTime(600000, MediaMetadataRetriever.OPTION_CLOSEST))
                        assertEquals(240, frame.width)
                        assertEquals(320, frame.height)
                        for (x in listOf(40, 120, 200)) {
                            val pixel = frame.getPixel(x, 160)
                            assertTrue("red LUT $pixel", Color.red(pixel) > 200 && Color.green(pixel) < 40 && Color.blue(pixel) < 40)
                        }
                        frame.recycle()
                    } finally { reader.release() }
                } finally { context.contentResolver.delete(saved, null, null) }
            }
            // Locked glow must stay on the displayed left even for a rotated source.
            val defects = LabFinish(leak = LabLeak.GLOW, fixed = 315)
                .update(LabFault.LEAK, LabSetting(100, LabSide.LEFT, LabCount.SINGLE))
            val gray = LutRenderer({ Cube(2, ByteArray(24) { 90 }) }, { _, e -> throw AssertionError(e) }, {})
            try {
                val styled = gray.exportMovie(context, source, look.copy(movieFrame = FrameType.FILM, finish = defects), false) {}
                val reader = MediaMetadataRetriever()
                try {
                    reader.setDataSource(context, styled)
                    val peaks = (1..2).map { i ->
                        val frame = requireNotNull(reader.getFrameAtTime(i * 480000L, MediaMetadataRetriever.OPTION_CLOSEST))
                        val rail = (20 until 300).map { Color.red(frame.getPixel(12, it)) }.average()
                        assertTrue("missing edge ($rail)", rail < 65)
                        fun peak(x: Int) = (18..300).maxOf {
                            val p = frame.getPixel(x, it)
                            maxOf(Color.red(p), Color.green(p), Color.blue(p))
                        }
                        val left = peak(30)
                        val right = peak(210)
                        assertTrue("rotated glow $left vs $right", left > right + 15)
                        frame.recycle()
                        left
                    }
                    assertTrue(kotlin.math.abs(peaks.first() - peaks.last()) < 12)
                } finally {
                    reader.release()
                    context.contentResolver.delete(styled, null, null)
                }
                // Same stock and aspect: overrides must replace a cached dark rail and keep the gate clear.
                for (override in listOf(
                    look.copy(movieFrame = FrameType.FILM, edgeStyle = EdgeStyle.SLIDE),
                    look.copy(movieFrame = FrameType.INSTANT, printStock = PrintStock.PEARL)
                )) {
                    val uri = gray.exportMovie(context, source, override, false) {}
                    val check = MediaMetadataRetriever()
                    try {
                        check.setDataSource(context, uri)
                        val frame = requireNotNull(check.getFrameAtTime(600000, MediaMetadataRetriever.OPTION_CLOSEST))
                        // Sample the centre line of the perforations, within the paper's side margin.
                        val bright = (10..309).count { Color.red(frame.getPixel(13, it)) > 175 }
                        assertTrue("cached border ${override.movieFrame} count=$bright",
                            if (override.movieFrame == FrameType.FILM) bright in 50..192 else bright > 230)
                        assertTrue(Color.red(frame.getPixel(120, 160)) in 75..108)
                        frame.recycle()
                    } finally {
                        check.release()
                        context.contentResolver.delete(uri, null, null)
                    }
                }
            } finally { gray.close() }
            val before = readOwnAlbum(context)
            val aborted = launch {
                val token = coroutineContext.job
                renderer.exportMovie(context, source, look, true) { if (it > 0) token.cancel() }
            }
            aborted.join()
            assertTrue(aborted.isCancelled)
            assertEquals(before, readOwnAlbum(context))
        } finally { renderer.close(); file.delete() }
    }
}
