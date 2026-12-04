package com.filmritual.camera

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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

@Composable
internal fun QuickSetupSlots(app: MainActivity) {
    var editing by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).testTag("quick-setup-slots")) {
        FilmText("常用配置", color = paper, fontSize = 17.sp)
        FilmText("在拍摄设置中保存，点这里直接进入", color = muted, fontSize = 11.sp)
        for (row in 0..1) Row(Modifier.fillMaxWidth().padding(top = 7.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (index in row * 2..row * 2 + 1) {
                val setup = app.quickSetups.slots[index]
                Column(Modifier.weight(1f).heightIn(min = 88.dp).clip(shape).background(deck).border(1.dp, line, shape)
                    .testTag("quick-setup:$index").clickable(enabled = app.libraryReady && setup != null, role = Role.Button) { app.loadQuickSetup(index) }.padding(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilmText(setup?.name ?: "C${index + 1}", color = brass, fontSize = 13.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (setup != null) TextButton({ editing = index }, Modifier.size(36.dp), contentPadding = PaddingValues(0.dp)) { FilmText("编辑", fontSize = 10.sp) }
                    }
                    FilmText(setup?.let { app.quickSetupSummary(it) } ?: "尚未保存", color = muted, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
    TextButton({ choosing = true }, enabled = app.libraryReady && !app.busy, modifier = Modifier.testTag("save-quick-setup")) { FilmText("保存到常用配置") }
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
