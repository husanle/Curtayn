package com.filmritual.camera

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun FramePicker(language: UiLanguage, choice: FrameType?, resolved: FrameType, change: (FrameType?) -> Unit) {
    val zh = language == UiLanguage.ZH
    fun label(type: FrameType) = when (type) {
        FrameType.NONE -> if (zh) "无边框" else "None"
        FrameType.FILM -> if (zh) "35mm 齿孔" else "35mm"
        FrameType.INSTANT -> if (zh) "拍立得相纸" else "Paper"
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        val auto = if (zh) "自动" else "Auto"
        val hint = when (resolved) {
            FrameType.NONE -> if (zh) "无" else "Off"
            FrameType.FILM -> "35mm"
            FrameType.INSTANT -> if (zh) "相纸" else "Paper"
        }
        Control(if (choice == null) "$auto · $hint" else auto, { change(null) }, choice == null)
        FrameType.entries.forEach { option ->
            Control(label(option), { change(option) }, choice == option)
        }
    }
}

private fun EdgeStyle.title(zh: Boolean) = when (this) {
    EdgeStyle.AUTO -> if (zh) "自动" else "Auto"
    EdgeStyle.KODAK -> if (zh) "柯达" else "Kodak"
    EdgeStyle.FUJI -> if (zh) "富士" else "Fuji"
    EdgeStyle.MONO -> if (zh) "黑白" else "B&W"
    EdgeStyle.SLIDE -> if (zh) "反转" else "Slide"
    EdgeStyle.CINEMA -> if (zh) "电影" else "Cine"
}

@Composable
internal fun EdgePicker(language: UiLanguage, film: Film, style: EdgeStyle, change: (EdgeStyle) -> Unit) {
    val zh = language == UiLanguage.ZH
    val stock = remember(film) { film.rebate() }
    val actual = stock ?: defaultRebate
    val shape = RoundedCornerShape(6.dp)
    Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            EdgeStyle.entries.forEach { option ->
                val selected = option == style
                val sample = if (option == EdgeStyle.AUTO) actual.style() else option
                val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
                val colors = remember(sample) { sample.palette() }
                Column(Modifier.widthIn(min = 44.dp).heightIn(min = 48.dp).clip(shape).background(ink)
                    .border(if (selected) 1.5.dp else 1.dp, if (selected) brass else line, shape)
                    .testTag("edge-" + option.name)
                    .selectable(selected, role = Role.RadioButton) { change(option) }
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Canvas(Modifier.width(36.dp).height(16.dp)) {
                        val canvas = drawContext.canvas.nativeCanvas
                        val unit = size.width / 14.25f
                        paint.color = colors.base
                        canvas.drawRect(0f, 0f, size.width, size.height, paint)
                        for (i in 0..2) canvas.perforation((i + .5f) * size.width / 3, size.height * .58f, unit,
                            sample == EdgeStyle.CINEMA && actual.code != "2383", colors, paint)
                        paint.color = colors.ink
                        canvas.drawRect(unit, unit * .36f, unit * 5, unit * .82f, paint)
                    }
                    FilmText(option.title(zh), color = if (selected) brass else paper, fontSize = 12.sp, maxLines = 1)
                }
            }
        }
        val prefix = if (stock == null) (if (zh) "默认 " else "Default ") else ""
        FilmText(prefix + actual.name + "  ·  " + actual.code, Modifier.padding(top = 4.dp),
            color = muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
