package com.filmritual.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.util.LruCache

internal const val MAX_IMPORT = 12

internal data class ImportStyle(val look: FilmRender, val perforated: Boolean) {
    init { require(!perforated || !look.instantFrame) }
    fun edge(index: Int) = if (perforated) FilmEdge(look.film, index + 1, look.edgeStyle) else null
}

internal data class BatchResult(val saved: List<SavedFrame>, val failed: List<Int>, val stopped: Boolean)

internal suspend fun processBatch(
    photos: List<Uri>,
    stop: () -> Boolean,
    progress: (Int) -> Unit,
    save: suspend (Int, Uri) -> SavedFrame
): BatchResult {
    require(photos.size in 1..MAX_IMPORT && photos.distinct().size == photos.size)
    val saved = mutableListOf<SavedFrame>()
    val failed = mutableListOf<Int>()
    for ((i, uri) in photos.withIndex()) {
        currentCoroutineContext().ensureActive()
        if (stop()) break
        progress(i + 1)
        try {
            saved += save(i, uri)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failed += i + 1
        } catch (_: OutOfMemoryError) {
            failed += i + 1
            break
        }
    }
    return BatchResult(saved, failed, saved.size + failed.size < photos.size)
}

/** A cloud provider may return a non-seekable pipe. Stage one item only and never write to the source. */
internal class PhotoImport(private val context: Context, private val renderer: LutRenderer) : AutoCloseable {
    // Keep only the selected, downsampled source. Changing strength or paper never reopens a cloud URI.
    // The GL worker alone replaces and reads this cache.
    @Volatile private var previewSource: Pair<Uri, PhotoPixels>? = null

    // A contact sheet always compares the same source, at full LUT strength and without borders.
    fun setMovieFrame(key: Uri, frame: Bitmap) {
        previewSource = key to PhotoPixels.movieFrame(frame)
    }
    private val thumbnailLock = Mutex()
    private val thumbnails = LruCache<Pair<Uri, String>, Bitmap>(32)

    suspend fun thumbnail(uri: Uri, film: Film): Bitmap = thumbnailLock.withLock {
        val key = uri to film.key
        thumbnails.get(key) ?: render(uri, ImportStyle(FilmRender(film, film.iso, grainAmount = 0f), false),
            0, preview = true, thumbnail = true) { output, _ ->
            checkNotNull(BitmapFactory.decodeFile(output.file.path))
        }.also { thumbnails.put(key, it) }
    }

    // A session owns its random sequence. Preview, retries and export share the same index.
    private val sessionSeed = LabFinish.freshSeed()
    fun frameSeed(index: Int) = (sessionSeed + index) and Int.MAX_VALUE

    suspend fun preview(uri: Uri, style: ImportStyle, index: Int): Bitmap =
        render(uri, style, index, true) { output, _ -> checkNotNull(BitmapFactory.decodeFile(output.file.path)) }

    suspend fun save(uri: Uri, style: ImportStyle, index: Int): SavedFrame =
        render(uri, style, index, false) { output, exif ->
            publishPhoto(context, output, exif, null, null, style.look)
        }

    private suspend fun <T> render(uri: Uri, style: ImportStyle, index: Int, preview: Boolean, thumbnail: Boolean = false,
        finish: (EncodedPhoto, ExifInterface?) -> T): T = withContext(Dispatchers.IO) {
        val input = File.createTempFile("photo-in-", ".img", context.cacheDir)
        try {
            val cached = if (preview) previewSource?.takeIf { it.first == uri }?.second else null
            if (cached == null) checkNotNull(context.contentResolver.openInputStream(uri)).use { source ->
                input.outputStream().use { dest ->
                    val buffer = ByteArray(128 * 1024)
                    var size = 0L
                    while (true) {
                        ensureActive()
                        val n = source.read(buffer)
                        if (n < 0) break
                        size += n
                        require(size <= 512L * 1024 * 1024)
                        dest.write(buffer, 0, n)
                    }
                }
            }
            val exif = if (preview) null else runCatching { ExifInterface(input) }.getOrNull()
            val output = File.createTempFile("photo-out-", ".jpg", context.cacheDir)
            try {
                ensureActive()
                // Keep both files alive until the GPU thread is finished, even on cancellation.
                val photo = suspendCoroutine<EncodedPhoto> { continuation ->
                    renderer.renderImport({
                        if (preview) {
                            val pixels = cached ?: PhotoPixels.open(input, null, true)
                            previewSource = uri to pixels
                            if (thumbnail) pixels.thumbnail() else pixels.borrowed()
                        } else {
                            previewSource = null
                            PhotoPixels.open(input, exif, false)
                        }
                    },
                        style.look.copy(grainSeed = frameSeed(index)),
                        style.edge(index), output, continuation::resumeWith)
                }
                ensureActive()
                finish(photo, exif)
            } finally { output.delete() }
        } finally { input.delete() }
    }

    override fun close() {
        thumbnails.evictAll()
        previewSource = null
        renderer.close()
    }
}
