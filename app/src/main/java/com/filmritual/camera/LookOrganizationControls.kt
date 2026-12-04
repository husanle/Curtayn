package com.filmritual.camera

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip

@Composable
internal fun LookStar(organization: LookArrangement, key: String) {
    TextButton({ organization.toggleStar(key) }, Modifier.size(44.dp).testTag("star:$key"), contentPadding = PaddingValues(0.dp)) {
        FilmText(if (organization.starred(key)) "★" else "☆", color = if (organization.starred(key)) brass else muted, fontSize = 21.sp)
    }
}

@Composable
internal fun LookOrganizationControls(organization: LookArrangement, films: List<Film>) {
    var editing by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("look-order-controls"), verticalAlignment = Alignment.CenterVertically) {
        for (mode in LookOrder.entries) Control(mode.title, { organization.choose(mode, films.map(Film::key)) }, selected = organization.state.mode == mode)
        TextButton({ editing = true }) { FilmText("管理排序", fontSize = 11.sp) }
    }
    if (editing) Dialog({ editing = false }) {
        var query by remember { mutableStateOf("") }
        val all = organization.sort(films.distinctBy(Film::key), Film::key)
        val shown = all.filter { (it.label + " " + it.brand).contains(query, true) }
        Column(Modifier.fillMaxWidth().heightIn(max = 600.dp).clip(shape).background(deck).padding(14.dp)) {
            FilmText("滤镜排序与收藏", color = paper, fontSize = 18.sp)
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(vertical = 8.dp), singleLine = true,
                label = { FilmText("搜索滤镜") })
            LazyColumn(Modifier.weight(1f, fill = false).testTag("look-order-list")) {
                itemsIndexed(shown, key = { _, film -> film.key }) { _, film ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            FilmText(film.label, color = paper, fontSize = 12.sp, maxLines = 2)
                            FilmText(film.brand, color = muted, fontSize = 10.sp, maxLines = 1)
                        }
                        LookStar(organization, film.key)
                        TextButton({ organization.move(film.key, -1, all.map(Film::key)) }, Modifier.width(40.dp), contentPadding = PaddingValues(0.dp)) { FilmText("上移", fontSize = 10.sp) }
                        TextButton({ organization.move(film.key, 1, all.map(Film::key)) }, Modifier.width(40.dp), contentPadding = PaddingValues(0.dp)) { FilmText("下移", fontSize = 10.sp) }
                        TextButton({ organization.first(film.key, all.map(Film::key)) }, Modifier.width(40.dp), contentPadding = PaddingValues(0.dp)) { FilmText("置顶", fontSize = 10.sp) }
                    }
                }
            }
            TextButton({ editing = false }, Modifier.align(Alignment.End)) { FilmText("完成") }
        }
    }
}
