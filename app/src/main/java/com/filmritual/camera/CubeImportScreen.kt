package com.filmritual.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

@Composable
internal fun CubeImportDialog(app: MainActivity) {
    val report = app.cubeImportReport ?: return
    Dialog(app::dismissCubeImport) {
        Column(Modifier.fillMaxWidth().heightIn(max = 540.dp).clip(shape).background(deck).padding(18.dp)) {
            FilmText("CUBE 导入结果", color = paper, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                for ((label, count) in listOf("新增" to report.added.size, "重复" to report.duplicates, "跳过" to report.ignored)) {
                    Column { FilmText(count.toString(), color = brass, fontSize = 22.sp); FilmText(label, color = muted, fontSize = 12.sp) }
                }
            }
            FilmText("在选卷页的「我的 CUBE」中选择，装卷后拍摄。", color = paper, fontSize = 12.sp)
            FilmText("Log 或专用输入需要转换后才能使用。", color = muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 8.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                report.errors.forEach { FilmText(it, color = muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 4.dp)) }
            }
            TextButton(app::dismissCubeImport, Modifier.align(Alignment.End)) { FilmText("完成") }
        }
    }
}

@Composable
internal fun CubeInputHelpDialog(app: MainActivity) {
    val film = app.cubeInputHelp ?: return
    AlertDialog(onDismissRequest = app::dismissCubeInputHelp,
        title = { FilmText("输入适配说明") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FilmText(film.label, fontWeight = FontWeight.Bold)
            FilmText(app.cubeInput(film)?.description.orEmpty(), fontSize = 12.sp)
            FilmText("此 CUBE 需要对应的 Log 或 HDR 输入，当前手机照片不能直接匹配。", fontSize = 12.sp)
        } },
        confirmButton = { TextButton(app::dismissCubeInputHelp) { FilmText("明白") } })
}
