package com.filmritual.camera

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class ImportShelf(val title: String) {
    FILM("胶卷"), INSTANT("拍立得"), DIGITAL("数码相机"), ALL("全部"), IMPORTED("我的导入")
}

// Album categories describe the look. Changing one must never change the shooting medium.
internal data class ImportLook(val film: Film, val preset: LutPreset?) {
    val shelf = when (preset?.medium) {
        RecordingMedium.SD -> ImportShelf.DIGITAL
        RecordingMedium.INSTANT -> ImportShelf.INSTANT
        RecordingMedium.FILM -> ImportShelf.FILM
        null -> if (film.type.contains("即显")) ImportShelf.INSTANT else ImportShelf.FILM
    }
    val model = preset?.camera ?: preset?.cameras?.singleOrNull()
    private val stock = if (shelf == ImportShelf.FILM) film.rebate() else null
    val brand = model?.brand ?: stock?.brand ?: canonicalFilmBrand(film.brand)
    val kind = if (shelf != ImportShelf.FILM) "" else stock?.kind ?: if (film.monochrome) "黑白" else "创意风格"
    val family = model?.shortTitle ?: stock?.name?.substringAfter(' ') ?: film.label
    val subtitle = model?.title ?: listOf(brand, preset?.curator.orEmpty()).filter { it.isNotBlank() }.distinct().joinToString(" · ")
    private val keywords = listOfNotNull(brand, kind, stock?.name, stock?.code, film.brand, film.label, film.productCode, preset?.group, preset?.variant,
        preset?.curator, preset?.cameras?.joinToString(" ") { it.title + " " + it.shortTitle }).joinToString(" ")

    fun matches(scope: ImportShelf, query: String): Boolean =
        (scope == ImportShelf.ALL || scope == shelf || (scope == ImportShelf.IMPORTED && preset?.imported == true)) &&
            matchesLookQuery(keywords, query)
}

private val searchSeparators = Regex("[\\s_./-]+")
private fun String.searchKey() = lowercase().replace("柯达", "kodak").replace("富士", "fuji")
    .replace("宝丽来", "polaroid").replace("宝丽莱", "polaroid")
    .replace("伊尔福", "ilford").replace("理光", "ricoh").replace("徕卡", "leica")
    .replace(searchSeparators, "")

private fun matchesLookQuery(keywords: String, query: String) =
    query.isBlank() || keywords.searchKey().contains(query.searchKey())

@Composable
internal fun ImportLookPicker(app: MainActivity, choices: List<Film>, current: Film, modifier: Modifier,
    session: PhotoImport?, source: Uri?, onPick: (Film) -> Unit) {
    val entries = remember(choices) {
        val byKey = app.looks.associateBy { it.film.key }
        choices.map { ImportLook(it, byKey[it.key]) }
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
            for (category in listOf(ImportShelf.FILM, ImportShelf.INSTANT, ImportShelf.DIGITAL)) {
                val active = scope == category
                Column(Modifier.weight(1f).clip(shape).background(if (active) brass.copy(alpha = .11f) else deck)
                    .border(if (active) 2.dp else 1.dp, if (active) brass else line, shape)
                    .testTag("shelf:" + category.name)
                    .selectable(active, role = Role.Tab) { choose(category) }.padding(vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    val icon = Modifier.size(50.dp, 34.dp)
                    when (category) {
                        ImportShelf.FILM -> DefaultFilmArt("135", app.text(category.title), icon)
                        ImportShelf.INSTANT -> AssetArt(InstantCamera.SX70.artwork, null, icon)
                        else -> DigitalCameraIcon(icon)
                    }
                    FilmText(category.title, color = if (active) brass else paper, fontSize = 13.sp, maxLines = 1)
                }
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            item { Control("全部", { choose(ImportShelf.ALL) }, scope == ImportShelf.ALL && !favorites && kind.isEmpty() && brand.isEmpty()) }
            item { Control("★ 收藏", { favorites = !favorites; scope = ImportShelf.ALL; resetFilters() }, favorites) }
            item { Control("我的导入", { choose(ImportShelf.IMPORTED) }, scope == ImportShelf.IMPORTED) }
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
                scope == ImportShelf.IMPORTED && query.isBlank() -> "还没有导入的 LUT"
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

@Composable
private fun DigitalCameraIcon(modifier: Modifier) {
    Canvas(modifier) {
        val u = minOf(size.width / 100f, size.height / 72f)
        val chrome = Brush.verticalGradient(listOf(Color.White, Color(0xffa4a39f), Color(0xffece9df)), 7*u, 65*u)
        val black = Color(0xff19191a)
        translate((size.width - 100*u)/2, (size.height - 72*u)/2) {
            fun body(x: Int, y: Int, w: Int, h: Int, color: Color) =
                drawRoundRect(color, Offset(x*u,y*u), Size(w*u,h*u), CornerRadius(2*u))
            body(9,3,17,7,Color.LightGray)
            body(33,5,9,5,Color.Gray)
            drawRoundRect(chrome, Offset(0f,8*u), Size(100*u,58*u), CornerRadius(6*u))
            body(0,24,100,38,black)
            body(3,25,18,36,Color(0xff424344))
            body(76,12,17,9,black)
            body(78,13,12,5,Color(0xff535f64))
            val center = Offset(56*u,40*u)
            drawCircle(chrome,30*u,center)
            drawCircle(black,27*u,center)
            drawCircle(Color(0xff565657),23*u,center)
            drawCircle(Color(0xff0a0a0b),21*u,center)
            drawCircle(Brush.radialGradient(listOf(Color(0xff657783), Color(0xff202634), black), Offset(52*u,34*u), 19*u),16*u,center)
            drawCircle(Color.White.copy(alpha=.65f),3*u,Offset(51*u,34*u))
            drawCircle(Color(0xffb35836),3*u,Offset(29*u,18*u))
        }
    }
}
