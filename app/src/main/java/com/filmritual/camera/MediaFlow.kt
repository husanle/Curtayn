package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val assetCache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

@Composable
internal fun AssetArt(asset: String?, description: String?, modifier: Modifier, scale: ContentScale = ContentScale.Fit) {
    val assets = LocalContext.current.assets
    val bitmap by key(asset) { produceState<Bitmap?>(asset?.let(assetCache::get), asset) {
        value = asset?.let { name -> withContext(Dispatchers.IO) {
            assetCache.get(name) ?: runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                assets.open(name).use { BitmapFactory.decodeStream(it, null, bounds) }
                val options = BitmapFactory.Options().apply {
                    inSampleSize = if (maxOf(bounds.outWidth, bounds.outHeight) > 1600) 2 else 1
                }
                assets.open(name).use { BitmapFactory.decodeStream(it, null, options) }
                    ?.also { assetCache.put(name, it) }
            }.getOrNull()
        } }
    } }
    Box(modifier, contentAlignment = Alignment.Center) {
        bitmap?.let { Image(it.asImageBitmap(), description, Modifier.fillMaxSize().testTag("asset:$asset"), contentScale = scale) }
    }
}

internal val MainActivity.bodyFinish: BodyFinish get() = when (medium) {
    RecordingMedium.FILM -> shutter.finish
    RecordingMedium.INSTANT -> BodyFinish.CLASSIC_SILVER
    RecordingMedium.SD -> when (digitalCamera) {
        DigitalCamera.GR3, DigitalCamera.GR2, DigitalCamera.GR4, DigitalCamera.GRD -> BodyFinish.BLACK_ENAMEL
        DigitalCamera.M9, DigitalCamera.M240, DigitalCamera.RD1 -> BodyFinish.BLACK_LACQUER
        DigitalCamera.EOS5D2, DigitalCamera.G12, DigitalCamera.CONTAX_N -> BodyFinish.MOLDED_RESIN
        DigitalCamera.HASSELBLAD -> BodyFinish.DARK_SATIN
        DigitalCamera.X100VI -> BodyFinish.SILVER_SATIN
    }
}

@Composable
private fun ShelfChoice(app: MainActivity, height: androidx.compose.ui.unit.Dp, art: String,
    title: String, action: String, caption: String? = null, modifier: Modifier = Modifier, select: () -> Unit) {
    val corner = RoundedCornerShape(5.dp)
    Row(modifier.fillMaxWidth().heightIn(min = height).clip(corner).background(deck).border(1.dp, line, corner)
        .clickable(enabled = app.libraryReady && !app.busy, role = Role.Button, onClick = select)
        .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(minOf(126.dp, height - 20.dp), height - 16.dp), contentAlignment = Alignment.Center) {
            AssetArt(art, app.text(title), Modifier.fillMaxSize().padding(6.dp))
        }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            FilmText(title, color = paper, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
            if (caption != null) FilmText(caption, color = Color(0xffddd8cc), fontSize = 12.sp,
                lineHeight = 16.sp, modifier = Modifier.padding(top = 4.dp))
            FilmText(action, color = brass, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 7.dp))
        }
    }
}

@Composable
internal fun MediaShelf(app: MainActivity) {
    var selected by remember { mutableStateOf<RecordingMedium?>(null) }
    var editing by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var digitalBrand by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf(false) }
    val compactShelf = selected == null && LocalConfiguration.current.screenHeightDp < 740
    BackHandler(selected != null) { selected = null }
    CurtaynTheme(colorScheme = darkColorScheme(primary = brass, background = ink, surface = deck, onSurface = paper, onBackground = paper, onSurfaceVariant = muted)) {
        if (editing) PhotoAlbum(null, { editing = false }, app::photosDeleted, app, pickOnOpen = true)
        Column(Modifier.fillMaxSize().background(ink).safeDrawingPadding().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = if (compactShelf) 8.dp else 18.dp, bottom = if (compactShelf) 10.dp else 24.dp), verticalAlignment = Alignment.CenterVertically) {
                FilmText("CURTAYN DUO", color = paper, fontFamily = mono, letterSpacing = 2.sp,
                    modifier = Modifier.weight(1f), fontSize = 14.sp)
                Control("中文 / EN", { app.chooseLanguage(if (app.uiLanguage == UiLanguage.ZH) LanguageChoice.ENGLISH else LanguageChoice.CHINESE) })
                Spacer(Modifier.width(6.dp))
                Control("关于", { info = true })
            }
            if (selected == null) {
                FilmText("选择记录介质", color = paper, fontSize = if (compactShelf) 24.sp else 29.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = if (compactShelf) 12.dp else 0.dp))
                if (!compactShelf) FilmText("今天，用什么记录？", color = muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp, bottom = 22.dp))
                BoxWithConstraints(Modifier.weight(1f)) {
                    val gap = if (compactShelf) 8.dp else 12.dp
                    val cardHeight = ((maxHeight - gap * 3 - 3.dp) / 4).coerceIn(82.dp, 157.dp)
                    LazyColumn(Modifier.fillMaxSize().testTag("media-entry-list"),
                        verticalArrangement = Arrangement.spacedBy(gap), contentPadding = PaddingValues(bottom = 16.dp)) {
                        RecordingMedium.entries.forEach { medium ->
                            item(key = medium.name) {
                                val art = when (medium) {
                                    RecordingMedium.FILM -> "films/ektar-100.jpg"
                                    RecordingMedium.INSTANT -> "films/photos/fuji-fp-instant.webp"
                                    RecordingMedium.SD -> "duo/sd-cf-stack.png"
                                }
                                ShelfChoice(app, cardHeight, art, medium.title, "选择相机  →",
                                    caption = medium.caption.takeIf { medium == RecordingMedium.FILM && cardHeight >= 108.dp }) { selected = medium }
                            }
                            if (medium == RecordingMedium.INSTANT) item(key = "darkroom") {
                                ShelfChoice(app, cardHeight, "duo/filter-glass.png", "影像暗房", "从相册选择 1–12 张照片",
                                    modifier = Modifier.testTag("home-apply-lut")) { editing = true }
                            }
                        }
                        item { QuickSetupSlots(app) }
                    }
                }
            } else {
                val medium = selected!!
                Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Control("返回", { selected = null })
                    if (medium == RecordingMedium.SD) AssetArt("duo/sd-card-color.png", app.text("彩色 SD 卡"),
                        Modifier.padding(start = 10.dp).size(40.dp, 46.dp))
                    FilmText(when (medium) { RecordingMedium.FILM -> "选择胶片相机"; RecordingMedium.INSTANT -> "选择即显相机"; RecordingMedium.SD -> "选择数码相机" },
                        color = paper, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 14.dp))
                }
                if (medium == RecordingMedium.SD) {
                    Row(Modifier.fillMaxWidth().testTag("digital-brands").horizontalScroll(rememberScrollState()).padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (brand in listOf<String?>(null) + DigitalCamera.entries.map { it.brand }.distinct()) {
                            TextButton({ digitalBrand = brand }, Modifier.heightIn(min = 44.dp)) {
                                FilmText(brand ?: "全部", color = if (digitalBrand == brand) brass else muted, fontSize = 12.sp)
                            }
                        }
                    }
                }
                LazyColumn(Modifier.weight(1f).testTag("camera-model-list"), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                    if (medium == RecordingMedium.SD) {
                        items(DigitalCamera.entries.filter { digitalBrand == null || it.brand == digitalBrand }) { model ->
                            ModelCard(model.title, model.description, "duo/${model.plate}", app.libraryReady) { app.enterCamera(medium, model) }
                        }
                    } else if (medium == RecordingMedium.FILM) {
                        items(Shutter.entries) { model ->
                            Row(Modifier.fillMaxWidth().heightIn(min = 112.dp).clip(shape).background(deck).border(1.dp, line, shape)
                                .clickable(enabled = app.libraryReady, role = Role.Button) { app.enterCamera(medium, filmBody = model) }
                                .padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Image(painterResource(model.artwork), null, Modifier.size(112.dp, 80.dp), contentScale = ContentScale.Fit)
                                Column(Modifier.padding(start = 16.dp)) {
                                    FilmText(model.title, color = paper, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                    FilmText("机械快门与过片", color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 7.dp))
                                }
                            }
                        }
                    } else {
                        items(InstantCamera.entries) { model ->
                            InstantModelCard(model, app.libraryReady) { app.enterCamera(medium, instantModel = model) }
                        }
                    }
                }
            }
            FilmText(if (app.libraryReady) app.notice ?: "独立分支 · 与 Curtayn 原版并存" else app.notice ?: "正在准备相机资料…", color = muted,
                fontSize = 10.sp, modifier = Modifier.padding(vertical = 12.dp))
        }
        if (info) InfoDialog(app) { info = false }
    }
}

@Composable
private fun ModelCard(title: String, subtitle: String, asset: String, enabled: Boolean, selected: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(shape).background(deck).border(1.dp, line, shape)
        .clickable(enabled = enabled, role = Role.Button, onClick = selected)) {
        AssetArt(asset, title + " · " + LocalTranslator.current("相机控制区"), Modifier.fillMaxWidth().aspectRatio(3f), ContentScale.FillBounds)
        Column(Modifier.padding(14.dp)) {
            FilmText(title, color = paper, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            FilmText(subtitle, color = muted, fontSize = 11.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
internal fun DirectShootingDeck(app: MainActivity) {
    if (app.medium == RecordingMedium.INSTANT) { InstantShootingDeck(app); return }
    var settings by remember { mutableStateOf(false) }
    val instant = app.medium == RecordingMedium.INSTANT
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp).clip(shape).background(deck)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clip(shape).clickable(enabled = !app.busy, role = Role.Button) {
                if (instant) app.inspectFilm(app.activeFilm) else app.showDigitalPicker(true)
            }.padding(vertical = 7.dp)) {
                FilmText(app.activeFilm.label + "  ▾", color = paper, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                (app.notice ?: if (app.busy) "正在保存…" else null)?.let { FilmText(it, color = muted, fontSize = 10.sp) }
            }
            LensBar(app)
            GalleryButton(app::openLast, enabled = !app.busy)
        }
        HardwarePlate(app) { settings = true }
        Row(Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            FilmText(if (instant) "即显" else "SD", color = brass, fontFamily = mono, fontSize = 10.sp)

            FilmText((if (instant) app.instantFrames else app.directFrames).toString(), color = muted, fontFamily = mono, fontSize = 10.sp)
        }
    }
    if (settings) androidx.compose.runtime.CompositionLocalProvider(LocalSettings provides true) { DirectSettingsDialog(app) { settings = false } }
}

@Composable
private fun HardwarePlate(app: MainActivity, dial: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val zoom by animateFloatAsState(if (pressed) .987f else 1f, label = "shutter press")
    val asset = "duo/${app.digitalCamera.plate}"
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(3f).graphicsLayer { scaleX = zoom; scaleY = zoom }) {
        AssetArt(asset, null, Modifier.matchParentSize(), ContentScale.FillBounds)
        Box(Modifier.align(Alignment.CenterStart).width(maxWidth * .32f).fillMaxHeight()
            .semantics { contentDescription = app.text("风格设置") }
            .clickable(enabled = !app.busy, role = Role.Button, onClick = dial))
        Box(Modifier.align(Alignment.CenterEnd).width(maxWidth * .32f).fillMaxHeight()
            .semantics { contentDescription = app.text("快门"); role = Role.Button; onClick { val accepted = app.canShoot; if (accepted) app.shoot(); accepted } }
            .pointerInput(app.canShoot, app.medium, app.digitalCamera) {
                detectTapGestures(onPress = {
                    if (!app.canShoot) return@detectTapGestures
                    pressed = true
                    app.preFocus()
                    try { if (tryAwaitRelease()) app.shoot() } finally { pressed = false }
                })
            })
    }
}

@Composable
internal fun DigitalLookDeck(app: MainActivity) {
    var query by remember { mutableStateOf("") }
    var versions by remember { mutableStateOf<List<LutPreset>?>(null) }
    var scope by remember(app.digitalCamera) { mutableStateOf(if (app.digitalFilm?.let(app::metadata)?.cameras?.contains(app.digitalCamera) == true) 0 else 1) }
    val scoped = when (scope) {
        0 -> app.looks.filter { app.digitalCamera in it.cameras }
        2 -> app.looks.filter { it.imported }
        else -> app.looks.toList()
    }
    val shown = app.lookArrangement.sort(scoped.filter { (it.film.label + " " + it.film.brand + " " + it.group).contains(query, true) }) { it.film.key }
    Column(Modifier.fillMaxWidth().clip(shape).background(deck).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilmText("色彩模式", color = paper, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Control("完成", { app.showDigitalPicker(false) }, selected = true)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("机型推荐", "全部 CUBE", "我的导入").forEachIndexed { index, title ->
                Control(title, { scope = index }, selected = scope == index)
            }
        }
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(vertical = 7.dp), singleLine = true,
            label = { FilmText("搜索风格或版本", fontSize = 11.sp) })
        LookOrganizationControls(app.lookArrangement, scoped.map(LutPreset::film))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            items(shown.groupBy { it.film.brand + " / " + it.group }.entries.toList(), key = { it.key }) { group ->
                val active = group.value.any { it.film == app.digitalFilm }
                val first = group.value.first()
                Column(Modifier.width(140.dp).heightIn(min = 82.dp).clip(shape).background(ink)
                    .border(1.dp, if (active) brass else line, shape).clickable(role = Role.Button) {
                        if (group.value.size > 1) versions = group.value else app.chooseDigitalLook(first)
                    }.padding(11.dp)) {
                    FilmText(first.film.label, color = if (active) brass else paper, fontSize = 13.sp, maxLines = 2)
                    FilmText(first.film.brand, color = muted, fontSize = 10.sp)
                    LookStar(app.lookArrangement, first.film.key)
                    if (group.value.size == 1 && first.imported) DeleteCubeChip(app, first.film)
                    FilmText(if (first.needsAdapter) "待适配 · 点击说明" else if (first.phoneAsset != null) "手机适配" else if (group.value.size > 1) "${group.value.size} 个版本" else if (first.imported) "我的导入" else "本地预设",
                        color = muted, fontSize = 10.sp, modifier = Modifier.padding(top = 7.dp))
                }
            }
        }
        val selected = app.digitalFilm?.let(app::metadata)
        FilmText(selected?.input ?: "输入基底未核实，请先试拍", color = muted, fontSize = 10.sp, lineHeight = 14.sp,
            modifier = Modifier.padding(vertical = 8.dp))
        FilmText("风格强度", color = muted, fontSize = 11.sp)
        Slider(app.digitalStrength, app::changeDigitalStrength, valueRange = 0f..1f, enabled = !app.busy)
        ImportActions(app)
    }
    versions?.let { presets ->
        Dialog({ versions = null }) {
            Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).clip(shape).background(deck).padding(16.dp)) {
                FilmText("选择版本", color = paper, fontSize = 18.sp)
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    items(presets, key = { it.film.key }) { preset ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton({ versions = null; app.chooseDigitalLook(preset) }, Modifier.weight(1f)) {
                                Column { FilmText(preset.film.label, color = paper); FilmText(preset.input, color = muted, fontSize = 10.sp) }
                            }
                            LookStar(app.lookArrangement, preset.film.key)
                            if (preset.imported) DeleteCubeChip(app, preset.film)
                        }
                    }
                }
                TextButton({ versions = null }) { FilmText("返回") }
            }
        }
    }
}

@Composable
internal fun ImportActions(app: MainActivity) {
    Control("管理导入", { app.showLutManager(true) }, enabled = !app.importing && !app.busy)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Control(if (app.importing) "正在导入…" else "+ CUBE / ZIP", app::pickLuts, enabled = !app.importing && !app.busy)
        Control("导入文件夹", app::pickLutFolder, enabled = !app.importing && !app.busy)
    }
}

@Composable
internal fun InputHelpDialog(app: MainActivity) {
    val preset = app.inputHelp ?: return
    AlertDialog(onDismissRequest = app::dismissInputHelp,
        title = { FilmText("输入适配说明") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FilmText(preset.film.label, fontWeight = FontWeight.Bold)
            FilmText(preset.input, fontSize = 12.sp)
            FilmText(if (preset.technical)
                "这是前置转换 LUT，需要搭配对应调色流程。" else "此输入转换尚未提供，可先选择手机适配或普通风格。", fontSize = 12.sp)
        } },
        confirmButton = { TextButton(app::dismissInputHelp) { FilmText("明白") } })
}

@Composable
internal fun ImportResultDialog(app: MainActivity) {
    val report = app.importReport
    if (report == null && app.importError == null) return
    AlertDialog(onDismissRequest = app::clearImportReport,
        title = { FilmText(if (app.importError == null) "导入完成" else "导入失败") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (report != null) {
                    FilmText(app.text("新增") + " ${report.added}  ·  " + app.text("重复") + " ${report.duplicate}", fontSize = 13.sp)
                    FilmText("已按介质归类，可在对应胶卷或色彩模式中选择。", fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                    if (report.ignored > 0) FilmText(app.text("忽略非 CUBE 文件") + ": ${report.ignored}", fontSize = 11.sp)
                    report.errors.forEach { FilmText(it, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp)) }
                } else FilmText(app.importError.orEmpty(), fontSize = 12.sp)
            }
        }, confirmButton = { TextButton(app::clearImportReport) { FilmText("完成") } })
}

@Composable
internal fun DirectSettingsDialog(app: MainActivity, dismiss: () -> Unit) {
    Dialog(dismiss) {
        Column(Modifier.fillMaxWidth().heightIn(max = 650.dp).clip(shape).background(deck).padding(18.dp).verticalScroll(rememberScrollState())) {
            FilmText("风格设置", color = paper, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (app.medium == RecordingMedium.SD) {
                FilmText("风格强度", color = muted, modifier = Modifier.padding(top = 12.dp))
                Slider(app.digitalStrength, app::changeDigitalStrength, valueRange = 0f..1f, enabled = !app.busy)
                FilmText("附加颗粒", color = muted)
                Slider(app.digitalGrain, app::changeDigitalGrain, valueRange = 0f..1f, enabled = !app.busy)
            }
            if (app.medium == RecordingMedium.INSTANT) {
                FilmText("相纸质感", color = paper, modifier = Modifier.padding(vertical = 10.dp))
                PrintStockPicker(app.printStock, app::choosePrintStock)
            }
            ImprintSettings(app)
            LanguageSettings(app)
            Toggle("声音总开关", app.audio, app::toggleAudio)
            Control("管理导入", { app.showLutManager(true) }, enabled = !app.importing && !app.busy)
            Toggle("机械震感", app.haptics, app::toggleHaptic)
            Toggle("兼容镜头切换", app.compatibleZoom, app::toggleCompatibleZoom)
            FilmText("机型为独立重绘参考外观，快门声为合成设计。", color = muted, fontSize = 10.sp, modifier = Modifier.padding(vertical = 8.dp))
            TextButton(dismiss, Modifier.align(Alignment.End)) { FilmText("完成") }
        }
    }
}

@Composable
internal fun DigitalFinderOverlay(model: DigitalCamera, focus: Offset?, spot: MeteringZone?, modifier: Modifier) {
    Canvas(modifier) {
        val white = Color.White.copy(alpha = .72f)
        if (model in setOf(DigitalCamera.M9, DigitalCamera.M240, DigitalCamera.RD1)) {
            val inset = size.width * .07f
            drawRect(white, Offset(inset, inset), Size(size.width - inset * 2, size.height - inset * 2), style = Stroke(1.dp.toPx()))
        }
        val point = focus ?: center
        val radius = size.width * if (model in setOf(DigitalCamera.EOS5D2, DigitalCamera.CONTAX_N)) .035f else .045f
        drawRect(white, point - Offset(radius, radius), Size(radius * 2, radius * 2), style = Stroke(1.dp.toPx()))
        spot?.let {
            drawRect(Color(0xffe9c372), Offset(it.left * size.width, it.top * size.height),
                Size((it.right - it.left) * size.width, (it.bottom - it.top) * size.height), style = Stroke(1.5.dp.toPx()))
        }
    }
}
