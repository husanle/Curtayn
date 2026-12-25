package com.filmritual.camera

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.camera.video.*
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import java.util.Locale

internal fun movieDirectory(context: Context) = curtaynPhotoDirectory(context).replaceFirst("Pictures/", "Movies/")
internal fun movieValues(context: Context, imported: Boolean) = ContentValues().apply {
    val prefix = if (imported) "LUT_" else "Film_"
    put(MediaStore.Video.Media.DISPLAY_NAME, prefix + System.currentTimeMillis() + ".mp4")
    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
    put(MediaStore.Video.Media.RELATIVE_PATH, movieDirectory(context))
}

internal fun movieCapture(reduced: Boolean): VideoCapture<Recorder> {
    val order = if (reduced) listOf(Quality.HD, Quality.SD) else listOf(Quality.FHD, Quality.HD, Quality.SD)
    val recorder = Recorder.Builder().setQualitySelector(QualitySelector.fromOrderedList(
        order, FallbackStrategy.lowerQualityOrHigherThan(order.last()))).build()
    return VideoCapture.withOutput(recorder)
}

internal fun movieTime(millis: Long): String {
    val seconds = millis.coerceAtLeast(0) / 1000
    return String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60)
}

internal class MovieCapture(private val app: MainActivity) {
    var enabled by mutableStateOf(false)
        private set
    var mic by mutableStateOf(false)
    var elapsed by mutableLongStateOf(0L)
        private set
    var stopping by mutableStateOf(false)
        private set
    var last by mutableStateOf<Uri?>(null)
    private var active by mutableStateOf<Recording?>(null)
    val busy get() = active != null
    var look by mutableStateOf<FilmRender?>(null)
        private set

    fun mode(value: Boolean, pipeline: CameraPipeline?) {
        if (busy || pipeline == null || value == enabled) return
        enabled = value
        look = if (value) app.currentRender().copy(instantFrame = false,
            movieEdges = app.filmEdges, grainSeed = LabFinish.freshSeed()) else null
        pipeline.setFilm(look ?: app.currentRender())
        pipeline.setMovieMode(value)
    }

    fun select(film: Film, pipeline: CameraPipeline?) {
        if (busy || !enabled) return
        val base = app.currentRender()
        update((look ?: return).copy(film = film, iso = if (film == base.film) base.iso else film.iso), pipeline)
    }

    fun update(value: FilmRender, pipeline: CameraPipeline?) {
        if (busy || !enabled) return
        look = value
        pipeline?.setFilm(value)
    }

    fun stop() {
        val recording = active ?: return
        if (!stopping) {
            stopping = true
            recording.stop()
        }
    }

    private fun toast(zh: String, en: String) {
        if (!app.isDestroyed) Toast.makeText(app, if (app.uiLanguage == UiLanguage.ZH) zh else en, Toast.LENGTH_SHORT).show()
    }

    fun toggle(pipeline: CameraPipeline?) {
        if (busy) { stop(); return }
        if (!enabled || !app.camera.ready) return
        val output = pipeline?.recordingOutput() ?: return
        val resolver = app.contentResolver
        val options = MediaStoreOutputOptions.Builder(resolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            .setContentValues(movieValues(app, false)).build()
        elapsed = 0L
        val film = look?.film ?: return
        try {
            val request = output.prepareRecording(app, options)
            if (mic) {
                if (ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    mic = false
                    toast("麦克风权限已关闭，请重新选择录音或静音", "Microphone unavailable. Choose audio or silence again.")
                    return
                }
                request.withAudioEnabled()
            }
            active = request.start(ContextCompat.getMainExecutor(app)) { event ->
                elapsed = event.recordingStats.recordedDurationNanos / 1_000_000
                if (event is VideoRecordEvent.Finalize) {
                    active = null
                    stopping = false
                    val uri = event.outputResults.outputUri
                    val usable = uri != Uri.EMPTY && event.recordingStats.numBytesRecorded > 0 &&
                        (!event.hasError() || event.error == VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE ||
                            event.error == VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE ||
                            event.error == VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED)
                    if (usable) {
                        last = uri
                        if (!app.isDestroyed) look?.let { update(it.copy(grainSeed = LabFinish.freshSeed()), pipeline) }
                        app.lookArrangement.used(film.key)
                        toast(if (event.hasError()) "录像提前结束，已保存片段" else "视频已保存",
                            if (event.hasError()) "Recording ended early. Clip saved." else "Video saved")
                    } else {
                        if (uri != Uri.EMPTY) runCatching { resolver.delete(uri, null, null) }
                        toast("录像未保存，请检查可用空间并重试", "Video not saved. Check storage and retry.")
                    }
                }
            }
        } catch (_: Exception) {
            toast("录像启动失败，请切换镜头或关闭录音重试", "Cannot start. Try another lens or disable the mic.")
        }
    }
}
