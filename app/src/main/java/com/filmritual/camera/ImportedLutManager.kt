package com.filmritual.camera

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
internal fun ImportedLutManager(app: MainActivity) {
    if (!app.lutManagerOpen) return
    var query by remember { mutableStateOf("") }
    var checked by remember { mutableStateOf(emptySet<String>()) }
    val all = app.looks.filter { it.imported }
    val visible = all.filter { query.isBlank() || (it.film.label + " " + it.film.brand).contains(query, ignoreCase = true) }
    LaunchedEffect(app.looks) { checked = checked.intersect(all.mapTo(mutableSetOf()) { it.film.key }) }
    Dialog({ app.showLutManager(false) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(deck).safeDrawingPadding().padding(16.dp).testTag("imported-lut-manager")) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                FilmText("管理导入", Modifier.weight(1f), color = paper, fontSize = 20.sp)
                Control("关闭", { app.showLutManager(false) }, enabled = !app.deleteCubeBusy)
            }
            FilmText("仅管理自己导入的 LUT，内置滤镜和手机源文件会保留。", color = muted, fontSize = 12.sp)
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(vertical = 10.dp),
                singleLine = true, label = { FilmText("搜索导入的 LUT") })
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                FilmText("已选择 ${checked.size} / ${all.size}", Modifier.weight(1f), color = paper)
                val visibleKeys = visible.mapTo(mutableSetOf()) { it.film.key }
                Control(if (visibleKeys.isNotEmpty() && checked.containsAll(visibleKeys)) "取消全选" else "全选", {
                    checked = if (checked.containsAll(visibleKeys)) checked - visibleKeys else checked + visibleKeys
                }, enabled = !app.deleteCubeBusy && visible.isNotEmpty())
            }
            if (visible.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                FilmText(if (all.isEmpty()) "还没有导入的 LUT" else "没有匹配的 LUT", color = paper)
            } else LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(visible, key = { it.film.key }) { preset ->
                    val key = preset.film.key
                    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("manage-$key")
                        .clickable(enabled = !app.deleteCubeBusy) { checked = if (key in checked) checked - key else checked + key },
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(key in checked, onCheckedChange = null)
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            FilmText(preset.film.label, color = paper, fontSize = 15.sp)
                            FilmText(preset.medium.title + " · " + preset.film.brand, color = muted, fontSize = 12.sp)
                        }
                    }
                }
            }
            Control(if (app.deleteCubeBusy) "正在删除…" else "删除所选 (${checked.size})",
                { app.requestCubeDeletes(all.filter { it.film.key in checked }.map { it.film }) },
                selected = true, enabled = !app.deleteCubeBusy && checked.isNotEmpty())
        }
    }
}
