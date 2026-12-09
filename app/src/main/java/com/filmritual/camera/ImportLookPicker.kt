package com.filmritual.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class ImportShelf(val title: String) {
    FILM("胶卷"), INSTANT("即显片"), CUBE("我的 CUBE")
}

internal val Film.importShelf: ImportShelf get() = when {
    isCustomCube -> ImportShelf.CUBE
    type.contains("即显") -> ImportShelf.INSTANT
    else -> ImportShelf.FILM
}

@Composable
internal fun ImportLookPicker(app: MainActivity, choices: List<Film>, current: Film, modifier: Modifier, onPick: (Film) -> Unit) {
    var shelf by remember { mutableStateOf<ImportShelf?>(current.importShelf) }
    var query by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val results = remember(choices, shelf, query) {
        choices.filter { film ->
            (shelf == null || film.importShelf == shelf) &&
                listOfNotNull(film.label, film.brand, film.productCode, film.type).joinToString(" ").contains(query.trim(), true)
        }
    }
    val scroll = rememberLazyListState()
    LaunchedEffect(query, shelf) { scroll.scrollToItem(0) }
    Column(modifier.fillMaxWidth().imePadding(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { FilmText("搜索滤镜", color = muted) })
        LazyColumn(Modifier.fillMaxWidth().weight(1f), state = scroll, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ImportShelf.entries.forEach { category ->
                        val active = category == shelf
                        Column(Modifier.weight(1f).clip(shape).background(deck).border(if (active) 2.dp else 1.dp,
                            if (active) brass else line, shape).testTag("import-shelf:" + category.name)
                            .selectable(active, role = Role.Tab) { shelf = category; focus.clearFocus() }
                            .padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            val icon = Modifier.size(56.dp, 44.dp)
                            when (category) {
                                ImportShelf.FILM -> DefaultFilmArt("135", app.text(category.title), icon)
                                ImportShelf.INSTANT -> {
                                    val pack = choices.firstOrNull { it.importShelf == ImportShelf.INSTANT }
                                    if (pack != null) FilmArt(app, pack, icon) else Spacer(icon)
                                }
                                ImportShelf.CUBE -> Canvas(icon) {
                                    val r = size.minDimension * .4f
                                    val x = center.x; val y = center.y
                                    val outline = Path().apply {
                                        moveTo(x, y-r); lineTo(x+.9f*r,y-.5f*r); lineTo(x+.9f*r,y+.5f*r)
                                        lineTo(x,y+r); lineTo(x-.9f*r,y+.5f*r); lineTo(x-.9f*r,y-.5f*r); close()
                                    }
                                    drawPath(outline, brass, style = Stroke(2.dp.toPx()))
                                    for (point in listOf(Offset(x+.9f*r,y-.5f*r), Offset(x-.9f*r,y-.5f*r), Offset(x,y+r)))
                                        drawLine(brass, center, point, 2.dp.toPx())
                                }
                            }
                            FilmText(category.title, color = if (active) brass else paper, fontSize = 14.sp)
                        }
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Control("全部", { shelf = null; focus.clearFocus() }, selected = shelf == null)
                    FilmText(results.size.toString(), color = muted, fontSize = 13.sp)
                }
            }
            if (results.isEmpty()) item {
                FilmText(if (shelf == ImportShelf.CUBE && query.isBlank()) "还没有导入的 LUT" else "没有匹配的 LUT", color = paper)
            }
            items(results, key = { it.key }) { film ->
                Row(Modifier.fillMaxWidth().clip(shape).background(deck).border(1.dp, if (film.key == current.key) brass else line, shape)
                    .clickable(role = Role.Button) { onPick(film) }.padding(9.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilmArt(app, film, Modifier.size(56.dp, 48.dp))
                    Column(Modifier.weight(1f)) {
                        FilmText(film.label, color = if (film.key == current.key) brass else paper, fontSize = 15.sp,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        FilmText(film.brand, color = muted, fontSize = 12.sp)
                    }
                    if (film.key == current.key) FilmText("✓", color = brass)
                }
            }
        }
    }
}
