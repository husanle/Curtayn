package com.filmritual.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.lazy.items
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
    FILM("胶卷"), INSTANT("即显片"), CUBE("我的 CUBE"), ALL("全部")
}

internal val Film.importShelf: ImportShelf get() = when {
    isCustomCube -> ImportShelf.CUBE
    type.contains("即显") -> ImportShelf.INSTANT
    else -> ImportShelf.FILM
}

internal data class ImportLook(val film: Film) {
    val shelf = film.importShelf
    private val stock = film.rebate()
    val brand = stock?.brand ?: film.brand
    val kind = if (shelf == ImportShelf.INSTANT) "" else stock?.kind ?: "创意风格"
    val family = stock?.name?.substringAfter(' ') ?: film.label
    val subtitle = brand
    private val keywords = listOfNotNull(film.label, film.brand, brand, kind, film.productCode,
        stock?.name, stock?.code).joinToString(" ")
    fun matches(scope: ImportShelf, query: String) =
        (scope == ImportShelf.ALL || shelf == scope) && matchesLookQuery(keywords, query)
}

private val searchSeparators = Regex("[\\s_./-]+")
private fun String.searchKey() = lowercase().replace("柯达", "kodak").replace("富士", "fuji")
    .replace("伊尔福", "ilford").replace("理光", "ricoh").replace("徕卡", "leica")
    .replace(searchSeparators, "")

private fun matchesLookQuery(keywords: String, query: String) =
    query.isBlank() || keywords.searchKey().contains(query.searchKey())

@Composable
internal fun ImportLookPicker(app: MainActivity, choices: List<Film>, current: Film, modifier: Modifier,
    session: PhotoImport?, source: Uri?, onPick: (Film) -> Unit) {
    val entries = remember(choices) {
        choices.map(::ImportLook)
    }
    var scope by rememberSaveable { mutableStateOf(entries.find { it.film.key == current.key }?.shelf ?: ImportShelf.ALL) }
    var kind by rememberSaveable { mutableStateOf("") }
    var brand by rememberSaveable { mutableStateOf("") }
    var family by rememberSaveable { mutableStateOf("") }
    var favorites by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val matches = remember(entries, scope, query) { entries.filter { it.matches(scope, query) } }
    val candidates = if (favorites) matches.filter { app.lookArrangement.starred(it.film.key) } else matches
    val kinds = listOf("彩色负片", "电影卷", "黑白", "反转片", "创意风格")
        .filter { name -> candidates.any { it.kind == name } }
    val typed = candidates.filter { kind.isEmpty() || it.kind == kind }
    val brands = typed.groupingBy { it.brand }.eachCount().entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key }
    val branded = typed.filter { brand.isEmpty() || it.brand == brand }
    val families = branded.groupingBy { it.family }.eachCount().filterValues { it >= 3 }.keys.sorted()
    val results = branded.filter { family.isEmpty() || it.family == family }
    fun resetFilters() {
        kind = ""
        brand = ""
        family = ""
        focus.clearFocus()
    }
    fun choose(next: ImportShelf) {
        scope = next
        favorites = false
        resetFilters()
    }
    val grid = rememberLazyGridState()
    val filterKey = listOf(scope, kind, brand, family, favorites, query).joinToString()
    var lastFilter by rememberSaveable { mutableStateOf(filterKey) }
    LaunchedEffect(filterKey) {
        if (lastFilter != filterKey) grid.scrollToItem(0)
        lastFilter = filterKey
    }
    Column(modifier.fillMaxWidth().imePadding(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(query, { value ->
            if (query.isBlank() && value.isNotBlank()) {
                scope = ImportShelf.ALL
                favorites = false
            }
            query = value
            kind = ""; brand = ""; family = ""
        }, Modifier.fillMaxWidth().testTag("look-search"), singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            placeholder = { FilmText("搜索胶卷、品牌或型号", color = muted) },
            trailingIcon = if (query.isBlank()) null else { {
                Box(Modifier.size(44.dp).clickable(onClickLabel = app.text("清空搜索")) { query = ""; resetFilters() },
                    contentAlignment = Alignment.Center) { FilmText("×", color = paper, fontSize = 22.sp) }
            } })
        if (query.isBlank()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (category in listOf(ImportShelf.FILM, ImportShelf.INSTANT, ImportShelf.CUBE)) {
                val active = scope == category
                Column(Modifier.weight(1f).clip(shape).background(if (active) brass.copy(alpha = .11f) else deck)
                    .border(if (active) 2.dp else 1.dp, if (active) brass else line, shape)
                    .testTag("shelf:" + category.name)
                    .selectable(active, role = Role.Tab) { choose(category) }.padding(vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    val icon = Modifier.size(50.dp, 34.dp)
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
                        else -> Unit
                    }
                    FilmText(category.title, color = if (active) brass else paper, fontSize = 13.sp, maxLines = 1)
                }
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            item { Control("全部", { choose(ImportShelf.ALL) }, scope == ImportShelf.ALL && !favorites && kind.isEmpty() && brand.isEmpty()) }
            item { Control("★ 收藏", { favorites = !favorites; scope = ImportShelf.ALL; resetFilters() }, favorites) }

            if (kinds.size > 1) items(kinds) { name ->
                Control(name, { kind = if (kind == name) "" else name; brand = ""; family = ""; focus.clearFocus() }, kind == name)
            }
        }
        if (brands.size > 1 || families.isNotEmpty() || brand.isNotEmpty()) {
            key(scope, kind, favorites, query, brand) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (brand.isNotEmpty() && families.isNotEmpty()) item {
                        Control("$brand  ×", { brand = ""; family = "" }, true)
                    } else if (brands.size > 1) items(brands) { name ->
                        Control(name, { brand = if (brand == name) "" else name; family = ""; focus.clearFocus() }, brand == name)
                    }
                    if (brand.isNotEmpty() || brands.size == 1) items(families) { name ->
                        Control(name, { family = if (family == name) "" else name; focus.clearFocus() }, family == name)
                    }
                }
            }
        }
        if (results.isEmpty()) {
            FilmText(when {
                favorites -> "还没有匹配的收藏"
                scope == ImportShelf.CUBE && query.isBlank() -> "还没有导入的 LUT"
                else -> "没有匹配的 LUT"
            }, Modifier.padding(vertical = 14.dp), color = paper)
        } else {
            LazyVerticalGrid(GridCells.Adaptive(146.dp), modifier = Modifier.fillMaxWidth().weight(1f),
                state = grid, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(results, key = { it.film.key }) { look ->
                    val selected = current.key == look.film.key
                    Column(Modifier.clip(shape).background(deck).border(if (selected) 2.dp else 1.dp, if (selected) brass else line, shape)
                        .testTag("look:" + look.film.key)
                        .selectable(selected, role = Role.RadioButton) { onPick(look.film) }) {
                        Box(Modifier.fillMaxWidth().then(if (source == null) Modifier.height(46.dp) else Modifier.aspectRatio(1.40f)).background(Color.Black), contentAlignment = Alignment.Center) {
                            val thumbnail by produceState<android.graphics.Bitmap?>(null, source, look.film.key) {
                                try {
                                    if (session != null && source != null) value = session.thumbnail(source, look.film)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    value = null
                                }
                            }
                            val image = thumbnail
                            if (image != null) Image(image.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            else FilmText(look.brand, color = muted, fontSize = 12.sp)
                            val starred = app.lookArrangement.starred(look.film.key)
                            Box(Modifier.align(Alignment.TopEnd).size(44.dp).clickable(
                                onClickLabel = app.text(if (starred) "取消收藏" else "收藏")
                            ) { app.lookArrangement.toggleStar(look.film.key) }, contentAlignment = Alignment.Center) {
                                FilmText(if (starred) "★" else "☆", Modifier.background(Color.Black.copy(alpha = .65f), shape)
                                    .padding(horizontal = 6.dp, vertical = 2.dp), color = if (starred) brass else Color.White, fontSize = 17.sp)
                            }
                        }
                        Column(Modifier.padding(horizontal = 9.dp, vertical = 7.dp)) {
                            FilmText(look.film.label, color = if (selected) brass else paper, fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            FilmText(look.subtitle, color = Color(0xffd5cdbf), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
