package com.filmritual.camera

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

@Composable
internal fun QuickSetupSlots(app: MainActivity) {
    var editing by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).testTag("quick-setup-slots")) {
        FilmText("配置", color = paper, fontSize = 17.sp)
        FilmText("在拍摄页保存，点这里直接进入", color = muted, fontSize = 11.sp)
        for (row in 0..1) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (index in row * 2..row * 2 + 1) {
                val setup = app.quickSetups.slots[index]
                Column(Modifier.weight(1f).heightIn(min = 176.dp).clip(shape).background(deck).border(1.dp, line, shape)
                    .testTag("quick-setup:$index").clickable(enabled = app.libraryReady && setup != null, role = Role.Button) { app.loadQuickSetup(index) }.padding(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilmText(setup?.name ?: "C${index + 1}", color = brass, fontSize = 13.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (setup != null) TextButton({ editing = index }, Modifier.size(44.dp), contentPadding = PaddingValues(0.dp)) { FilmText("编辑", fontSize = 10.sp) }
                    }
                    if (setup != null) {
                        QuickSetupArtwork(app, setup, index)
                        FilmText(app.quickSetupSummary(setup), color = paper, fontSize = 10.sp, maxLines = 2,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                    } else {
                        Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) { FilmText("＋", color = line, fontSize = 30.sp) }
                        FilmText("尚未保存", color = muted, fontSize = 11.sp)
                    }
                }
            }
        }
    }
    editing?.let { index -> QuickSetupEditDialog(app, index, false) { editing = null } }
}

@Composable
internal fun SaveQuickSetupControl(app: MainActivity) {
    var choosing by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf<Int?>(null) }
    TextButton({ choosing = true }, enabled = app.libraryReady && !app.busy && app.picker == null && !app.digitalPicker,
        modifier = Modifier.heightIn(min = 40.dp).border(1.dp, line, shape).testTag("save-quick-setup"),
        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 4.dp)) { FilmText("保存配置", fontSize = 11.sp, maxLines = 1) }
    if (choosing) Dialog({ choosing = false }) {
        Column(Modifier.fillMaxWidth().clip(shape).background(deck).padding(16.dp)) {
            FilmText("选择配置位置", color = paper, fontSize = 17.sp)
            for (index in 0..3) TextButton({ choosing = false; target = index }, Modifier.fillMaxWidth()) {
                FilmText("C${index + 1} · " + (app.quickSetups.slots[index]?.name ?: "尚未保存"), fontSize = 13.sp)
            }
            TextButton({ choosing = false }) { FilmText("取消") }
        }
    }
    target?.let { index -> QuickSetupEditDialog(app, index, true) { target = null } }
}

@Composable
private fun QuickSetupEditDialog(app: MainActivity, index: Int, saving: Boolean, dismiss: () -> Unit) {
    var name by remember { mutableStateOf(app.quickSetups.slots[index]?.name ?: "C${index + 1}") }
    Dialog(dismiss) {
        Column(Modifier.fillMaxWidth().clip(shape).background(deck).padding(16.dp)) {
            FilmText(if (saving) "保存当前拍摄配置" else "编辑配置", color = paper, fontSize = 17.sp)
            OutlinedTextField(name, { name = it.take(32) }, Modifier.fillMaxWidth().padding(vertical = 10.dp), singleLine = true, label = { FilmText("配置名称") })
            if (saving && app.quickSetups.slots[index] != null) FilmText("保存将覆盖此位置的旧配置", color = muted, fontSize = 11.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (!saving) TextButton({ app.quickSetups.clear(index); dismiss() }) { FilmText("清空") }
                TextButton(dismiss) { FilmText("取消") }
                TextButton({ if (saving) app.saveQuickSetup(index, name) else app.quickSetups.rename(index, name); dismiss() }) { FilmText("保存") }
            }
        }
    }
}

/** Saved references drive every thumbnail; browsing another camera never changes a saved card. */
@Composable
private fun QuickSetupArtwork(app: MainActivity, setup: QuickSetup, index: Int) {
    val film = app.quickSetupFilm(setup)
    val instant = InstantCamera.entries.firstOrNull { it.name == setup.model } ?: InstantCamera.MINI90
    Row(Modifier.fillMaxWidth().height(76.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.weight(1f).fillMaxHeight().testTag("setup-camera:$index"), contentAlignment = Alignment.Center) {
            when (setup.medium) {
                RecordingMedium.FILM -> {
                    val body = Shutter.entries.firstOrNull { it.name == setup.model } ?: Shutter.FM2
                    Box(Modifier.fillMaxWidth().height(52.dp).clip(shape).background(body.finish.wash)
                        .semantics { contentDescription = app.text(body.title) }) {
                        body.finish.plate?.let { Image(painterResource(it), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds) }
                        Image(painterResource(body.matchingAdvance.artwork), null, Modifier.align(Alignment.CenterStart).size(43.dp), contentScale = ContentScale.Fit)
                        Image(painterResource(body.artwork), null, Modifier.align(Alignment.CenterEnd).size(38.dp), contentScale = ContentScale.Fit)
                    }
                }
                RecordingMedium.INSTANT -> AssetArt(instant.artwork, instant.title, Modifier.fillMaxSize())
                RecordingMedium.SD -> {
                    val model = DigitalCamera.entries.firstOrNull { it.name == setup.model } ?: DigitalCamera.GR3
                    AssetArt("duo/${model.plate}", model.title, Modifier.fillMaxSize())
                }
            }
        }
        Box(Modifier.width(54.dp).fillMaxHeight().testTag("setup-medium:$index"), contentAlignment = Alignment.Center) {
            when {
                setup.medium == RecordingMedium.SD -> AssetArt("duo/sd-cf-stack.png", app.text("SD / CF"), Modifier.fillMaxSize())
                setup.medium == RecordingMedium.INSTANT && film != null -> InstantPaperSwatch(app, film, Modifier.fillMaxSize(), instant.format)
                film != null -> FilmArt(app, film, Modifier.fillMaxSize())
                else -> FilmText("滤镜已删除", color = muted, fontSize = 10.sp)
            }
        }
    }
}
