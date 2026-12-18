package com.filmritual.camera

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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

internal enum class ImportFrame(val title: String) {
    NONE("无边框"), FILM("35mm 齿孔"), INSTANT("拍立得相纸")
}

@Composable
internal fun ImportPhotosDialog(app: MainActivity, sources: List<Uri>, cancel: () -> Unit,
    complete: (BatchResult, Film) -> Unit) {
    val session = remember { PhotoImport(app.applicationContext, app.importRenderer()) }
    DisposableEffect(session) { onDispose { session.close() } }
    val original = remember { app.currentRender().copy(instantRotation = 0) }
    val choices = remember { app.importLooks() }
    var film by remember { mutableStateOf(original.film) }
    var strength by remember { mutableFloatStateOf(original.strength) }
    val pickerState = rememberSaveableStateHolder()
    var stock by remember { mutableStateOf(original.printStock) }
    var format by remember { mutableStateOf(original.instantFormat) }
    var frame by remember { mutableStateOf(when {
        original.instantFrame -> ImportFrame.INSTANT
        app.medium == RecordingMedium.FILM && app.filmEdges -> ImportFrame.FILM
        else -> ImportFrame.NONE
    }) }
    var index by remember { mutableIntStateOf(0) }
    var choosing by remember { mutableStateOf(false) }
    var compare by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var stopping by remember { mutableStateOf(false) }
    val running = progress > 0
    val scope = rememberCoroutineScope()
    var labOpen by remember { mutableStateOf(false) }
    var lab by remember { mutableStateOf(original.finish) }
    var grain by remember { mutableFloatStateOf(original.grainAmount) }
    val labTitle = if (app.uiLanguage == UiLanguage.ZH) "冲洗" else "Lab"
    val style = ImportStyle(original.copy(film = film, strength = strength, finish = lab, grainAmount = grain,
        instantFrame = frame == ImportFrame.INSTANT, printStock = stock, instantFormat = format,
        iso = if (film == original.film || app.medium == RecordingMedium.SD) original.iso else film.iso),
        perforated = frame == ImportFrame.FILM)
    var preview by remember(index) { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf(false) }
    LaunchedEffect(style, index, running) {
        if (running) return@LaunchedEffect
        error = false
        delay(if (labOpen) 100 else 180)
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
        else if (labOpen) { labOpen = false; compare = false }
        else if (!running) cancel()
    }
    Dialog(::back, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Column(Modifier.fillMaxSize().background(ink).safeDrawingPadding().padding(12.dp).testTag("photo-import"),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Control(if (choosing || labOpen) "返回" else "取消", ::back, enabled = !running)
                Spacer(Modifier.width(10.dp))
                FilmText("影像暗房", Modifier.weight(1f), color = paper, fontSize = 17.sp)
                FilmText("${if (running) progress else index + 1} / ${sources.size}", color = brass, fontSize = 14.sp)
            }
            if (choosing) {
                pickerState.SaveableStateProvider("looks") {
                    ImportLookPicker(app, choices, film, Modifier.weight(1f), session, sources[index]) { candidate ->
                        film = candidate
                        compare = false
                        choosing = false
                    }
                }
            } else {
                Box(Modifier.fillMaxWidth().weight(1f).background(deck), contentAlignment = Alignment.Center) {
                    val bitmap = if (error) null else preview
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
                } else if (labOpen) {
                    Column(Modifier.fillMaxWidth().heightIn(max=300.dp).verticalScroll(rememberScrollState())) {
                        LabPanel(app.uiLanguage, lab, session.frameSeed(index), { lab = it; compare = false },
                            grain, { grain = it; compare = false })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Control("原图", { compare = !compare }, selected = compare)
                        if (sources.size > 1) {
                            Control("‹", { index--; compare=false }, enabled=index>0)
                            Control("›", { index++; compare=false }, enabled=index<sources.lastIndex)
                        }
                        Control("完成", ::back, selected = true)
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
                        Control(labTitle, { labOpen = true; compare = false }, selected = lab.active)
                        Spacer(Modifier.width(6.dp))
                        Control("换滤镜", { choosing = true })
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        FilmText("${(strength * 100).roundToInt()}%", Modifier.width(54.dp), color = paper)
                        Slider(strength, { strength = it; compare = false }, Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ImportFrame.entries.forEach { option ->
                            Control(option.title, { frame = option; compare = false }, selected = frame == option)
                        }
                    }
                    if (frame == ImportFrame.INSTANT) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            InstantFormat.entries.forEach { size ->
                                Control(if (size == InstantFormat.POLAROID) "Polaroid" else size.title.removePrefix("instax "),
                                    { format = size; compare = false }, selected = size == format)
                            }
                        }
                        PrintStockPicker(stock) { stock = it; compare = false }
                    }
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
