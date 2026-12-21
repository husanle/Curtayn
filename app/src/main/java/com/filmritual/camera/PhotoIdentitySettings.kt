package com.filmritual.camera

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun PhotoIdentitySettings(app: MainActivity) {
    val zh = app.uiLanguage == UiLanguage.ZH
    var saved by remember(app) { mutableStateOf(PhotoIdentity.load(app)) }
    var open by rememberSaveable { mutableStateOf(false) }
    val title = if (zh) "水印机型" else "Watermark camera"
    Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(shape).background(ink).border(1.dp, line, shape)
        .clickable { open = true }.heightIn(min = 48.dp).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FilmText(title, color = paper, fontSize = 13.sp)
        FilmText(if (saved.custom) listOf(saved.make, saved.model).filter { it.isNotBlank() }.joinToString(" · ")
            else if (zh) "跟随设备" else "Device default",
            Modifier.weight(1f).wrapContentWidth(Alignment.End), color = brass, fontSize = 13.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        FilmText("›", color = brass, fontSize = 20.sp)
    }
    if (!open) return
    var make by rememberSaveable { mutableStateOf(saved.make) }
    var model by rememberSaveable { mutableStateOf(saved.model) }
    var imports by rememberSaveable { mutableStateOf(saved.imports) }
    val draft = PhotoIdentity(make, model, imports)
    val colors = OutlinedTextFieldDefaults.colors(focusedTextColor = paper, unfocusedTextColor = paper,
        cursorColor = brass, focusedBorderColor = brass, unfocusedBorderColor = Color(0xff898477))
    AlertDialog(onDismissRequest = { open = false }, containerColor = deck,
        title = { FilmText(if (zh) "水印机型 · EXIF" else "Camera name · EXIF", color = paper, fontSize = 19.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                FilmText(if (zh) "写入新照片的相机信息，供水印工具读取。不会在画面上印字。留空沿用原值。"
                    else "Write camera details for watermark apps. No text is drawn on the photo. Leave blank to keep original values.",
                    color = paper, fontSize = 13.sp, lineHeight = 19.sp)
                FilmText((if (zh) "当前设备  " else "Device  ") + Build.MANUFACTURER + " · " + Build.MODEL,
                    color = brass, fontSize = 12.sp)
                OutlinedTextField(make, { make = it }, Modifier.fillMaxWidth(), singleLine = true, colors = colors,
                    label = { FilmText(if (zh) "品牌 · Make" else "Make", color = paper) },
                    placeholder = { FilmText("MEIZU", color = brass) })
                OutlinedTextField(model, { model = it }, Modifier.fillMaxWidth(), singleLine = true, colors = colors,
                    label = { FilmText(if (zh) "机型 · Model" else "Model", color = paper) },
                    placeholder = { FilmText("MEIZU 22", color = brass) })
                FilmText(if (zh) "每项最多 64 个字符，支持英文字母、数字、空格和半角标点。"
                    else "Up to 64 characters each. Use English letters, numbers, spaces and ASCII punctuation.",
                    color = if (draft.valid) paper else Color(0xffffaf93), fontSize = 12.sp, lineHeight = 17.sp)
                Row(Modifier.fillMaxWidth().toggleable(imports && draft.custom, enabled = draft.custom,
                    role = Role.Checkbox, onValueChange = { imports = it }).heightIn(min = 44.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(imports && draft.custom, onCheckedChange = null,
                        colors = CheckboxDefaults.colors(checkedColor = brass, checkmarkColor = ink, uncheckedColor = paper))
                    FilmText(if (zh) "也用于导入照片的导出副本" else "Also apply to exported copies of imports",
                        Modifier.padding(start = 9.dp), color = paper, fontSize = 13.sp)
                }
                TextButton(onClick = { make = ""; model = ""; imports = false }) {
                    FilmText(if (zh) "恢复设备默认" else "Restore defaults", color = brass)
                }
            }
        },
        dismissButton = { TextButton(onClick = { open = false }) {
            FilmText(if (zh) "取消" else "Cancel", color = paper)
        } },
        confirmButton = { TextButton(enabled = draft.valid, onClick = {
            draft.save(app)
            saved = PhotoIdentity.load(app)
            open = false
        }) { FilmText(if (zh) "保存" else "Save", color = if (draft.valid) brass else Color.Gray) } })
}
