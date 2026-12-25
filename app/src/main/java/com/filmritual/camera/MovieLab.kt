package com.filmritual.camera

import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.*
import kotlin.math.roundToInt

internal val movieTranslations = mapOf(
    "1–12 张照片或 1 段视频" to "1–12 photos or one video", "导入视频" to "Import video",
    "已另存视频副本" to "Video copy saved", "删除所选文件" to "Delete selected files",
    "请选择一段视频，或单独选择照片" to "Pick one video or a separate batch of photos",
    "视频暗房" to "Video lab", "导出 MP4" to "Export MP4", "保留原声" to "Keep audio",
    "移除原声" to "Mute", "停止导出" to "Cancel export", "视频不含音轨" to "No audio track",
    "正在导出" to "Exporting", "正在读取视频…" to "Opening video…",
    "无法读取视频，请尝试本地 MP4 文件" to "Cannot open video. Try a local MP4.",
    "暂不支持 HDR，请先转换为 SDR" to "Convert HDR to SDR before importing",
    "暂不支持此音轨，导出时将静音" to "Unsupported audio. Export will be silent.",
    "导出失败，请检查剩余空间和视频格式" to "Export failed. Check free space and video format.",
    "播放" to "Play", "正在停止…" to "Stopping…"
)
internal val Uri.isAlbumMovie get() = authority == "media" &&
    pathSegments.drop(1).take(2) == listOf("video","media")

@Composable
internal fun MoviePlayer(uri: Uri, modifier: Modifier) = key(uri) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var playing by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var position by remember { mutableFloatStateOf(0f) }
    var scrubbing by remember { mutableStateOf(false) }
    var aspect by remember { mutableFloatStateOf(9f / 16f) }
    var surface by remember { mutableStateOf<android.view.Surface?>(null) }
    val player = remember { android.media.MediaPlayer() }
    DisposableEffect(player) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) playing = false
        }
        owner.lifecycle.addObserver(observer)
        player.setOnPreparedListener {
            if (it.videoHeight > 0) aspect = it.videoWidth.toFloat() / it.videoHeight
            ready = true
            it.seekTo(0)
        }
        player.setOnCompletionListener { playing = false; position = 0f; it.seekTo(0) }
        player.setOnErrorListener { _, _, _ -> error = true; ready = false; playing = false; true }
        runCatching { player.setDataSource(context, uri); player.prepareAsync() }.onFailure { error = true }
        onDispose {
            owner.lifecycle.removeObserver(observer)
            player.release()
            surface?.release()
            surface = null
        }
    }
    LaunchedEffect(playing, ready, surface) {
        if (!ready) return@LaunchedEffect
        if (!playing || surface == null) {
            if (player.isPlaying) player.pause()
            return@LaunchedEffect
        }
        player.start()
        while (isActive && playing) {
            if (!scrubbing && player.duration > 0) position = player.currentPosition.toFloat() / player.duration
            delay(180)
        }
    }
    Box(modifier.background(androidx.compose.ui.graphics.Color.Black), contentAlignment = Alignment.Center) {
        // TextureView stays within this dialog's layout and does not punch through its toolbar.
        AndroidView(factory = { host ->
            android.view.TextureView(host).apply {
                surfaceTextureListener = object : android.view.TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(texture: android.graphics.SurfaceTexture, w: Int, h: Int) {
                        val target = android.view.Surface(texture)
                        surface = target
                        player.setSurface(target)
                        if (ready) player.seekTo(player.currentPosition)
                    }
                    override fun onSurfaceTextureDestroyed(texture: android.graphics.SurfaceTexture): Boolean {
                        if (surface != null) {
                            player.setSurface(null)
                            surface?.release()
                            surface = null
                        }
                        return true
                    }
                    override fun onSurfaceTextureUpdated(texture: android.graphics.SurfaceTexture) = Unit
                    override fun onSurfaceTextureSizeChanged(texture: android.graphics.SurfaceTexture, w: Int, h: Int) = Unit
                }
            }
        }, modifier = Modifier.aspectRatio(aspect))
        if (error) FilmText("无法读取视频，请尝试本地 MP4 文件", color = paper)
        else if (ready) {
            if (playing) Spacer(Modifier.matchParentSize().clickable { playing = false })
            else Control("播放", { playing = true }, selected = true)
            Slider(position, { scrubbing = true; position = it },
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp),
                onValueChangeFinished = {
                    player.seekTo((position * player.duration).toLong().coerceAtLeast(0), android.media.MediaPlayer.SEEK_CLOSEST)
                    scrubbing = false
                })
        }
    }
}

private data class MovieInfo(val millis: Long, val audioMime: String?, val hdr: Boolean)
private fun inspectMovie(context: android.content.Context, uri: Uri): MovieInfo {
    val source = MediaExtractor()
    try {
        source.setDataSource(context, uri, null)
        val format = source.getTrackFormat(requireNotNull(source.track("video/")))
        val audio = source.track("audio/")?.let { source.getTrackFormat(it).getString(MediaFormat.KEY_MIME) }
        val hdr = format.number(MediaFormat.KEY_COLOR_TRANSFER) in listOf(
            MediaFormat.COLOR_TRANSFER_ST2084, MediaFormat.COLOR_TRANSFER_HLG)
        return MovieInfo(format.getLong(MediaFormat.KEY_DURATION, 0) / 1000, audio, hdr)
    } finally { source.release() }
}

@Composable
internal fun MovieLab(app: MainActivity, uri: Uri, close: () -> Unit, done: (Uri, Film) -> Unit) {
    val renderer = remember { app.importRenderer() }
    val session = remember { PhotoImport(app.applicationContext, renderer) }
    DisposableEffect(session) { onDispose { session.close() } }
    val scope = rememberCoroutineScope()
    val base = remember { (app.movie.look ?: app.currentRender()).copy(instantFrame = false, grainSeed = session.frameSeed(0)) }
    var style by remember { mutableStateOf(base) }
    val choices = remember { app.importLooks() }
    var film by remember { mutableStateOf(base.film) }
    var strength by remember { mutableFloatStateOf(base.strength) }
    var choosing by remember { mutableStateOf(false) }
    var compare by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<MovieInfo?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var frame by remember { mutableStateOf<Pair<Uri, Bitmap>?>(null) }
    var position by remember { mutableFloatStateOf(0f) }
    var time by remember { mutableLongStateOf(0L) }
    var sound by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var percent by remember { mutableIntStateOf(0) }
    var export by remember { mutableStateOf<Job?>(null) }
    var canceling by remember { mutableStateOf(false) }
    val running = export != null
    val hasAudio = movieAudioSupported(info?.audioMime)
    val automatic = if (film == base.film) app.captureFrame() else app.importFrame(film)
    val look = style.movieBorder(style.manualFrame, automatic)
        .copy(film = film, strength = strength, iso = if (film == base.film) base.iso else film.iso)
    LaunchedEffect(uri) {
        try {
            info = withContext(Dispatchers.IO) { inspectMovie(app, uri) }
            if (info?.hdr == true) error = "暂不支持 HDR，请先转换为 SDR"
        } catch (_: Exception) { error = "无法读取视频，请尝试本地 MP4 文件" }
    }
    LaunchedEffect(info, time) {
        if (info == null || info?.hdr == true) return@LaunchedEffect
        preview = null
        frame = null
        try {
            val bitmap = withContext(Dispatchers.IO) {
                val reader = MediaMetadataRetriever()
                try {
                    reader.setDataSource(app, uri)
                    checkNotNull(reader.getScaledFrameAtTime(time * 1000, MediaMetadataRetriever.OPTION_CLOSEST, 960, 960))
                } finally { reader.release() }
            }
            val key = Uri.parse("frame://movie/" + time)
            session.setMovieFrame(key, bitmap)
            frame = key to bitmap
            error = null
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = "无法读取视频，请尝试本地 MP4 文件" }
    }
    LaunchedEffect(frame, look) {
        val input = frame ?: return@LaunchedEffect
        delay(100)
        try {
            val image = session.preview(input.first, ImportStyle(look.copy(movieFrame = FrameType.NONE), false), 0)
            preview = if (look.hasMovieBorder) withContext(Dispatchers.Default) { image.withMovieStrip(look) } else image
            error = null
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { preview = null; error = "无法读取视频，请尝试本地 MP4 文件" }
    }
    fun back() {
        if (choosing) choosing = false
        else if (!running) close()
    }
    Dialog(::back, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Column(Modifier.fillMaxSize().background(ink).safeDrawingPadding().padding(12.dp).testTag("movie-lab"),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Control(if (choosing) "返回" else "取消", ::back, enabled = !running)
                FilmText("视频暗房", Modifier.padding(start = 12.dp).weight(1f), color = paper, fontSize = 17.sp)
                FilmText(movieTime(info?.millis ?: 0), color = brass, fontSize = 14.sp)
            }
            if (choosing) {
                ImportLookPicker(app, choices, film, Modifier.weight(1f), session, frame?.first) {
                    film = it; compare = false; choosing = false
                }
            } else {
                Box(Modifier.fillMaxWidth().weight(1f).background(deck), contentAlignment = Alignment.Center) {
                    val bitmap = if (compare) frame?.second else preview
                    if (bitmap != null) Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    else if (error == null) FilmText("正在读取视频…", color = brass)
                }
                error?.let { FilmText(it, color = paper, fontSize = 13.sp) }
                if (running) {
                    LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        FilmText(app.text("正在导出") + "  " + percent + "%", Modifier.weight(1f), color = brass)
                        Control(if (canceling) "正在停止…" else "停止导出", {
                            canceling = true
                            export?.cancel()
                        }, enabled = !canceling)
                    }
                } else {
                    val duration = info?.millis ?: 0L
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        FilmText(movieTime((position * duration).toLong()), Modifier.width(58.dp), color = muted)
                        Slider(position, { position = it }, Modifier.weight(1f), enabled = duration > 0,
                            onValueChangeFinished = { time = (position * duration).toLong().coerceAtMost((duration - 1).coerceAtLeast(0)) })
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilmText(film.label + "  ▾", Modifier.weight(1f).clickable { choosing = true }, color = brass,
                            fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        MovieFinishButton(app, look, true, automatic) { style = it; compare = false }
                        Control("原图", { compare = !compare }, selected = compare)
                        Control("换滤镜", { choosing = true })
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        FilmText("${(strength * 100).roundToInt()}%", Modifier.width(58.dp), color = paper)
                        Slider(strength, { strength = it; compare = false }, Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (hasAudio) Control(if (sound) "保留原声" else "移除原声", { sound = !sound }, selected = sound)
                        else FilmText(if (info?.audioMime == null) "视频不含音轨" else "暂不支持此音轨，导出时将静音",
                            Modifier.weight(1f), color = muted, fontSize = 12.sp)
                        Spacer(Modifier.weight(if (hasAudio) 1f else .05f))
                        Control("导出 MP4", {
                            if (export != null) return@Control
                            error = null
                            compare = false
                            percent = 0
                            canceling = false
                            export = scope.launch {
                                try {
                                    val result = renderer.exportMovie(app.applicationContext, uri, look, hasAudio && sound) { value ->
                                        scope.launch { percent = value }
                                    }
                                    done(result, film)
                                } catch (_: CancellationException) {
                                    // Pending MediaStore row is removed before the GL worker returns.
                                } catch (_: Exception) {
                                    error = "导出失败，请检查剩余空间和视频格式"
                                } finally { export = null }
                            }
                        }, selected = true, enabled = preview != null && info?.hdr == false)
                    }
                }
            }
        }
    }
}
