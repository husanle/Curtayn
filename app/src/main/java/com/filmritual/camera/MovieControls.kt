package com.filmritual.camera

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat

private val tally = Color(0xffed574a)

@Composable
internal fun MovieModeButton(app: MainActivity, blocked: Boolean) {
    val video = app.movie
    val enabled = !video.busy && app.picker == null && app.roll.phase != Phase.CAPTURING &&
        (video.enabled || app.camera.ready) && !blocked
    val zh = app.uiLanguage == UiLanguage.ZH
    Row(Modifier.height(44.dp).clip(shape).background(ink.copy(alpha = .85f))
        .border(1.dp, line, shape).testTag("movie-mode")
        .clickable(enabled = enabled, role = Role.Button) { app.changeMovieMode(!video.enabled) }
        .padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(if (video.enabled) paper else tally, CircleShape))
        Spacer(Modifier.width(5.dp))
        FilmText(if (video.enabled) (if (zh) "照片" else "Photo") else (if (zh) "录像" else "Video"),
            color = if (enabled) paper else muted, fontSize = 13.sp)
    }
}

@Composable
internal fun MovieHeader(app: MainActivity, modifier: Modifier) {
    val clip = app.movie
    val zh = app.uiLanguage == UiLanguage.ZH
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (clip.busy) Box(Modifier.padding(end = 6.dp).size(9.dp).background(tally, CircleShape))
        FilmText(when {
            clip.stopping -> if (zh) "保存中…" else "Saving…"
            clip.busy -> movieTime(clip.elapsed)
            else -> if (zh) "录像" else "Video"
        }, color = paper, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
internal fun MovieDeck(app: MainActivity) {
    val movie = app.movie
    val zh = app.uiLanguage == UiLanguage.ZH
    val film = movie.look?.film ?: return
    var choosing by remember { mutableStateOf(false) }
    val micRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        movie.mic = allowed
        if (!allowed) Toast.makeText(app, if (zh) "未授权麦克风，将静音录像" else "Mic unavailable. Recording silently.", Toast.LENGTH_SHORT).show()
    }
    Column(Modifier.fillMaxWidth().clip(shape).background(deck).padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickable(enabled = !movie.busy) { choosing = true }.padding(vertical = 4.dp)) {
                FilmText(film.brand, color = muted, fontSize = 11.sp, maxLines = 1)
                FilmText(film.label + "  ▾", color = brass, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            MovieFinishButton(app, movie.look ?: return, !movie.busy, app.captureFrame(), app::developMovie)
            Spacer(Modifier.width(6.dp))
            Control("换滤镜", { choosing = true }, enabled = !movie.busy)
        }
        LensBar(app)
        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp)) {
            Box(Modifier.align(Alignment.CenterStart)) { GalleryButton(app::openClips, enabled = !movie.busy) }
            val ready = !movie.stopping && (movie.busy || app.camera.ready)
            val label = if (movie.busy) (if (zh) "停止录像" else "Stop video") else (if (zh) "开始录像" else "Record video")
            Box(Modifier.align(Alignment.Center).size(72.dp).clip(CircleShape)
                .border(2.dp, if (ready) paper else muted, CircleShape)
                .testTag("movie-record").semantics { contentDescription = label }
                .clickable(enabled = ready, role = Role.Button, onClick = app::recordMovie),
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(if (movie.busy) 28.dp else 58.dp)
                    .background(if (ready) tally else muted, if (movie.busy) RoundedCornerShape(6.dp) else CircleShape))
            }
            Box(Modifier.align(Alignment.CenterEnd)) {
                Control(if (movie.mic) (if (zh) "收音开" else "Mic on") else (if (zh) "静音" else "Muted"), {
                    if (movie.mic) movie.mic = false
                    else if (ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                        movie.mic = true
                    else micRequest.launch(Manifest.permission.RECORD_AUDIO)
                }, selected = movie.mic, enabled = !movie.busy)
            }
        }
    }
    if (choosing) Dialog({ choosing = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(ink).safeDrawingPadding().padding(12.dp)) {
            Control("返回", { choosing = false })
            Spacer(Modifier.height(8.dp))
            ImportLookPicker(app, remember { app.importLooks() }, film, Modifier.weight(1f), null, null) {
                app.selectMovieLook(it)
                choosing = false
            }
        }
    }
}

// Separate controls for the current take/export. Do not change the photographer's still settings.
@Composable
internal fun MovieFinishButton(app: MainActivity, look: FilmRender, enabled: Boolean, automatic: FrameType, change: (FilmRender) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val zh = app.uiLanguage == UiLanguage.ZH
    Control(if (zh) "冲洗" else "Lab", { open = true }, selected = look.finish.active || look.hasMovieBorder, enabled = enabled)
    if (!open) return
    Dialog({ open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val host = androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider
        SideEffect { host?.window?.setDimAmount(0f) }
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.BottomCenter) {
            Spacer(Modifier.matchParentSize().clickable { open = false })
            Column(Modifier.fillMaxWidth().fillMaxHeight(.52f).clip(shape).background(deck)
                .padding(horizontal = 12.dp, vertical = 6.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    FilmText(if (zh) "视频边框" else "Video frame", color = paper, fontSize = 15.sp)
                    Spacer(Modifier.weight(1f))
                    Control(if (zh) "完成" else "Done", { open = false }, selected = true)
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                    FramePicker(app.uiLanguage, look.manualFrame, look.movieFrame) {
                        change(look.movieBorder(it, automatic))
                    }
                    if (look.movieFrame == FrameType.FILM) {
                        EdgePicker(app.uiLanguage, look.film, look.edgeStyle) { change(look.copy(edgeStyle = it)) }
                    } else if (look.movieFrame == FrameType.INSTANT) {
                        PrintStockPicker(look.printStock) { change(look.copy(printStock = it)) }
                    }
                    LabPanel(app.uiLanguage, look.finish, look.grainSeed ?: 1,
                        { change(look.copy(finish = it)) }, look.grainAmount,
                        { change(look.copy(grainAmount = it)) }, movie = true)
                }
            }
        }
    }
}
