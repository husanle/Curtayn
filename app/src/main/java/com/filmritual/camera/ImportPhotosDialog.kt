package com.filmritual.camera

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
internal fun ImportPhotosDialog(app: MainActivity, sources: List<Uri>, cancel: () -> Unit,
    complete: (BatchResult, Film) -> Unit) {
    val session = remember { PhotoImport(app.applicationContext, app.importRenderer()) }
    DisposableEffect(session) { onDispose { session.close() } }
    val original = remember { app.currentRender().copy(instantRotation = 0) }
    val choices = remember { app.importLooks() }
    var film by remember { mutableStateOf(original.film) }
    var strength by remember { mutableFloatStateOf(original.strength) }
    var stock by remember { mutableStateOf(original.printStock) }
    var paperFrame by remember { mutableStateOf(original.instantFrame) }
    var edges by remember { mutableStateOf(app.medium == RecordingMedium.FILM && app.filmEdges) }
    var index by remember { mutableIntStateOf(0) }
    var choosing by remember { mutableStateOf(false) }
    var compare by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var stopping by remember { mutableStateOf(false) }
    val running = progress > 0
    val scope = rememberCoroutineScope()
    val style = ImportStyle(original.copy(film = film, strength = strength, instantFrame = paperFrame, printStock = stock,
        iso = if (film == original.film || app.medium == RecordingMedium.SD) original.iso else film.iso), edges)
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf(false) }
    LaunchedEffect(style, index, running) {
        if (running) return@LaunchedEffect
        error = false
        preview = null
        delay(180)
        try {
            preview = session.preview(sources[index], style, index)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = true
        } catch (_: OutOfMemoryError) {
            error = true
        }
    }
    fun back() {
        if (choosing) choosing = false
        else if (!running) cancel()
    }
    Dialog(::back, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Column(Modifier.fillMaxSize().background(ink).safeDrawingPadding().padding(12.dp).testTag("photo-import"),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Control(if (choosing) "返回" else "取消", ::back, enabled = !running)
                Spacer(Modifier.width(10.dp))
                FilmText("套用 LUT", Modifier.weight(1f), color = paper, fontSize = 17.sp)
                FilmText("${if (running) progress else index + 1} / ${sources.size}", color = brass, fontSize = 14.sp)
            }
            if (choosing) {
                var query by remember { mutableStateOf("") }
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { FilmText("搜索滤镜", color = muted) })
                val filtered = remember(query) { choices.filter { (it.brand + " " + it.label).contains(query.trim(), true) } }
                LazyColumn(Modifier.weight(1f)) {
                    items(filtered, key = { it.key }) { candidate ->
                        Choice(candidate.label, candidate.brand, candidate == film) {
                            film = candidate
                            compare = false
                            choosing = false
                        }
                    }
                }
            } else {
                Box(Modifier.fillMaxWidth().weight(1f).background(deck), contentAlignment = Alignment.Center) {
                    val bitmap = preview
                    when {
                        compare -> AlbumImage(sources[index], true, Modifier.fillMaxSize())
                        bitmap != null -> Image(bitmap.asImageBitmap(), app.text("预览"), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        error -> FilmText("无法预览，请检查照片格式", color = paper)
                        else -> FilmText("正在处理…", color = brass)
                    }
                }
                if (running) {
                    LinearProgressIndicator(progress = { (progress - 1f) / sources.size }, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        FilmText(app.text("正在另存") + "  " + progress + " / " + sources.size, Modifier.weight(1f), color = paper)
                        Control(if (stopping) "正在停止…" else "处理完这张后停止", { stopping = true }, enabled = !stopping)
                    }
                } else {
                    if (sources.size > 1) LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        itemsIndexed(sources) { i, uri ->
                            Box(Modifier.size(56.dp).clickable { index = i; compare = false }
                                .border(if (index == i) 2.dp else 0.dp, brass).padding(3.dp)) {
                                AlbumImage(uri, false, Modifier.fillMaxSize())
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable { choosing = true }.padding(vertical = 6.dp)) {
                            FilmText(film.brand, color = muted, fontSize = 12.sp, maxLines = 1)
                            FilmText(film.label + "  ▾", color = brass, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Control("原图", { compare = !compare }, selected = compare)
                        Spacer(Modifier.width(6.dp))
                        Control("换滤镜", { choosing = true })
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        FilmText("${(strength * 100).roundToInt()}%", Modifier.width(54.dp), color = paper)
                        Slider(strength, { strength = it; compare = false }, Modifier.weight(1f))
                    }
                    if (original.instantFrame) {
                        Toggle("拍立得相纸", paperFrame) { paperFrame = it; compare = false }
                        if (paperFrame) PrintStockPicker(stock) { stock = it; compare = false }
                    }
                    else Toggle("35mm 胶片齿孔", edges) { edges = it; compare = false }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        FilmText("仅保存 JPEG 副本，保留原图", Modifier.weight(1f), color = muted, fontSize = 12.sp)
                        Control(app.text("另存副本") + " (${sources.size})", {
                            val snapshot = style
                            progress = 1
                            compare = false
                            scope.launch {
                                val result = processBatch(sources, { stopping }, { progress = it }) { i, uri ->
                                    session.save(uri, snapshot, i)
                                }
                                complete(result, snapshot.look.film)
                            }
                        }, selected = true, enabled = preview != null || sources.size > 1 || error)
                    }
                }
            }
        }
    }
}
