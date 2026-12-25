package com.filmritual.camera

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal val ink = Color(0xff141412)
internal val deck = Color(0xff1c1c19)
internal val line = Color(0xff403c32)
internal val paper = Color(0xfff0e8d6)
internal val muted = Color(0xffaaa390)
internal val brass = Color(0xffd9b475)
private val signal = Color(0xffda654c)
internal val shape = RoundedCornerShape(10.dp)
internal val mono = FontFamily.Monospace

@Composable
internal fun CurtaynTheme(colorScheme: ColorScheme, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colorScheme) {
        CompositionLocalProvider(LocalContentColor provides paper, content = content)
    }
}

@Composable
fun CameraScreen(app: MainActivity) {
    if (!app.entered) { MediaShelf(app); return }
    var settings by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    var original by remember { mutableStateOf<Film?>(null) }
    BackHandler {
        when { info -> info = false; original != null -> original = null; settings -> settings = false;
            app.digitalPicker -> app.showDigitalPicker(false); app.picker != null -> app.cancelPicker(); else -> app.returnToMedia() }
    }
    val scheme = darkColorScheme(primary = brass, onPrimary = ink, background = ink, onBackground = paper,
        surface = deck, onSurface = paper, outline = line, secondary = muted)
    val shutterBlocked = settings || info || original != null || app.picker != null ||
        app.digitalPicker || app.importing || app.inputHelp != null || app.cubeToDelete != null || app.albumOpen || app.lutManagerOpen
    SideEffect { app.hardwareShutterBlocked = shutterBlocked }
    DisposableEffect(app) { onDispose { app.hardwareShutterBlocked = true } }
    val textures = rememberBodyTextures()
    CurtaynTheme(colorScheme = scheme) {
        Box(Modifier.fillMaxSize().background(ink)) {
            CameraBody(app.bodyFinish, textures, Modifier.matchParentSize())
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 1.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    MovieModeButton(app, shutterBlocked)
                    Spacer(Modifier.width(9.dp))
                    if (app.movie.enabled) {
                        MovieHeader(app, Modifier.weight(1f))
                    } else {
                        BoxWithConstraints(Modifier.weight(1f)) {
                            val full = maxWidth >= 107.dp
                            FilmText(if (full) stringResource(R.string.app_name) else "Duo",
                                color = Color(0xffe0eaf0), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Row(Modifier.widthIn(max = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp - 54.dp).coerceIn(200.dp, 300.dp)).horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically) {
                    if (!app.movie.enabled) {
                    SaveQuickSetupControl(app)
                    Spacer(Modifier.width(5.dp))
                    Control("介质", app::returnToMedia, enabled = !app.busy)
                    Spacer(Modifier.width(5.dp))
                    }
                    Control("设置", { settings = true }, selected = settings, enabled = !app.movie.busy)
                    Spacer(Modifier.width(5.dp))
                    Control("关于", { info = true }, selected = info, enabled = !app.movie.busy)
                    }
                }
                AdaptiveCameraWorkspace(app, textures, Modifier.weight(1f)) { original = it }

            }
        }
        BackHandler(app.movie.enabled && !shutterBlocked) {
            if (app.movie.busy) app.movie.stop() else app.changeMovieMode(false)
        }
        if (app.albumOpen) PhotoAlbum(app.albumStart, app::closeAlbum, app::photosDeleted, app)
        if (settings) CompositionLocalProvider(LocalSettings provides true) { SettingsDialog(app) { settings = false } }
        if (info) InfoDialog(app) { info = false }
        original?.let { ReferenceDialog(app, it) { original = null } }
        ImportResultDialog(app)
        InputHelpDialog(app)
        ImportedLutManager(app)
        DeleteCubeDialog(app)
    }
}

/** Preserve the original portrait composition. Only constrain overflow on smaller displays. */
@Composable
private fun AdaptiveCameraWorkspace(app: MainActivity, textures: BodyTextures?, modifier: Modifier, original: (Film) -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth().testTag("camera-workspace")) {
        val picking = app.picker != null || app.digitalPicker
        val instantDeck = !app.movie.enabled && !picking && app.medium == RecordingMedium.INSTANT
        // Wide screens may need more than the usual 56% for the whole instant body.
        // Leave space for the finder and shrink the deck proportionally when necessary.
        val controlsHeight = if (instantDeck) maxOf(maxHeight * .56f, maxHeight - 144.dp)
            else maxHeight * if (picking) .66f else .56f
        val controlsWidth = if (instantDeck) {
            val header = if (app.camera.hasLensRow) 100.dp else 54.dp
            ((controlsHeight - header) * app.instantCamera.plateAspect).coerceIn(260.dp, 600.dp)
        } else 600.dp
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Viewfinder(app, textures, Modifier.weight(1f).fillMaxWidth())
            Column(Modifier.widthIn(max = controlsWidth).fillMaxWidth().heightIn(max = controlsHeight)
                .verticalScroll(rememberScrollState()).testTag("controls-scroll")) {
                Box(Modifier.fillMaxWidth().testTag("shooting-controls")) {
                    when {
                        app.movie.enabled -> MovieDeck(app)
                        app.picker != null -> FilmDeck(app, original)
                        app.digitalPicker -> DigitalLookDeck(app)
                        app.medium == RecordingMedium.FILM -> ShootingDeck(app, textures)
                        else -> DirectShootingDeck(app)
                    }
                }

            }
        }
    }
}

@Composable
private fun Viewfinder(app: MainActivity, textures: BodyTextures?, modifier: Modifier) {
    var focus by remember { mutableStateOf<Offset?>(null) }
    var focusCount by remember { mutableIntStateOf(0) }
    var flash by remember { mutableStateOf(false) }
    LaunchedEffect(focusCount) { if (focusCount > 0) { delay(780); focus = null } }
    LaunchedEffect(app.flash) { if (app.flash > 0) { flash = true; delay(85); flash = false } }
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val instant = app.medium == RecordingMedium.INSTANT
        val format = app.instantCamera.format
        val aspect = if (app.movie.enabled) 9f / 16f else if (instant) format.imageAspect else .75f
        val opening = minOf(maxWidth - 2.dp, (maxHeight - 2.dp) * aspect)
        val lip = 1.dp
        val topLip = lip
        val rightLip = lip
        val bottomLip = lip
        val glass = RoundedCornerShape(5.dp)
        if (opening > 0.dp) {
            val bezel = Modifier.viewfinderBezel(app.bodyFinish, textures)
            Box(Modifier.size(opening + lip + rightLip, opening / aspect + topLip + bottomLip)
                .then(bezel).padding(start = lip, top = topLip, end = rightLip, bottom = bottomLip)) {
                Box(Modifier.fillMaxSize().testTag("live-opening")
                    .clip(glass).background(Color(0xff070809))) {
                    AndroidView(factory = { app.preview }, modifier = Modifier.matchParentSize())
                    if (!app.movie.enabled && app.imprintStyle != ImprintStyle.OFF) ImprintPreview(app, Modifier.matchParentSize())
                    val spot = if (app.camera.ready && app.camera.metering != MeteringStatus.SYSTEM && app.meteringMode == MeteringMode.SPOT) {
                        MeteringMode.SPOT.zones(app.meteringSpot, 1).first()
                    } else null
                    val touchOverlay = Modifier.matchParentSize().pointerInput(app) {
                        detectTapGestures { point ->
                            if (app.camera.ready) { focus = point; focusCount++; app.focus(point.x, point.y) }
                        }
                    }
                    if (app.medium == RecordingMedium.SD) DigitalFinderOverlay(app.digitalCamera, focus, spot, touchOverlay)
                    else if (instant) InstantFinderOverlay(focus, spot, touchOverlay)
                    else FinderOverlay(app.finder, app.camera.exposure, focus, spot, touchOverlay)
                    FinderExposure(app) { point ->
                        focus = point
                        focusCount++
                        app.focus(point.x, point.y)
                    }
                    if (app.horizonEnabled) HorizonOverlay(app.horizon, Modifier.matchParentSize())
                    Box(Modifier.align(Alignment.BottomStart).padding(4.dp)) { HorizonToggle(app) }
                    Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Badge(when (app.medium) { RecordingMedium.FILM -> app.finder.style; RecordingMedium.INSTANT -> app.instantCamera.format.title; RecordingMedium.SD -> app.digitalCamera.title })
                        Badge(app.camera.finderLensText(app::text))
                    }
                    if (app.camera.canSwitchCamera) Box(Modifier.align(Alignment.TopEnd).padding(top = 35.dp, end = 8.dp)) {
                        CameraFacingToggle(app)
                    }
                    Box(Modifier.align(Alignment.BottomEnd).padding(start = 8.dp, end = 8.dp,
                        top = 8.dp, bottom = if (app.imprintStyle == ImprintStyle.OFF) 8.dp else 38.dp)) { MeteringControl(app) }
                    if (app.shaky && app.camera.ready) {
                        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)) { Badge("请稳住手机", signal) }
                    }
                    if (flash) Box(Modifier.matchParentSize().background(Color.White.copy(alpha = .78f)))
                    CameraRecoveryOverlay(app.camera, app.permitted, app.busy, app::permission,
                        app::returnToPrimary, app::rescanLenses, Modifier.align(Alignment.Center))
                    app.camera.lensNotice?.let { message ->
                        FilmText(message, Modifier.align(Alignment.Center).background(ink.copy(alpha = .88f), shape).padding(10.dp),
                            color = paper, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun FinderOverlay(finder: Finder, exposure: Exposure, focus: Offset?, spot: MeteringZone?, modifier: Modifier) {
    Canvas(modifier) {
        val border = when (finder) {
            Finder.LEICA, Finder.CANON -> Color(0xffefe1ba)
            Finder.ZEISS, Finder.NIKON_SP -> Color(0xffe2eefb)
            Finder.NIKON, Finder.AE1 -> Color.White
            Finder.AGFA -> Color(0xffedba57)
            Finder.PENTAX -> Color(0xffe4dbcb)
        }.copy(alpha = .8f)
        val length = size.width * .065f
        fun frame(insetX: Float, insetY: Float, color: Color, tick: Float) {
            val left = size.width * insetX
            val top = size.height * insetY
            for (x in listOf(left, size.width - left)) for (y in listOf(top, size.height - top)) {
                val corner = Offset(x, y)
                drawLine(color, corner, Offset(x + if (x == left) tick else -tick, y), 1.3.dp.toPx())
                drawLine(color, corner, Offset(x, y + if (y == top) tick else -tick), 1.3.dp.toPx())
            }
        }
        frame(.08f, .10f, border, length)
        val center = this.center
        val radius = size.width * .068f
        when (finder) {
            Finder.LEICA, Finder.ZEISS, Finder.NIKON_SP, Finder.CANON -> {
                val patch = if (finder == Finder.NIKON_SP) radius * .7f else radius
                drawRect(border, Offset(center.x - patch, center.y - patch * .56f), Size(patch * 2, patch * 1.12f),
                    style = Stroke(1.2.dp.toPx()))
                if (finder == Finder.CANON) {
                    frame(.206f, .22f, border.copy(alpha = .48f), length * .78f)
                    frame(.353f, .36f, border.copy(alpha = .38f), length * .66f)
                }
            }
            Finder.AGFA -> drawRect(border, Offset(center.x - radius, center.y - radius), Size(radius * 2, radius * 2), style = Stroke(1.dp.toPx()))
            Finder.NIKON, Finder.AE1, Finder.PENTAX -> {
                drawCircle(border, radius, center, style = Stroke(1.dp.toPx()))
                if (finder == Finder.NIKON || finder == Finder.AE1) {
                    drawCircle(border.copy(alpha = .45f), radius * 1.55f, center, style = Stroke(1.dp.toPx()))
                }
                drawLine(border, Offset(center.x - radius, center.y), Offset(center.x + radius, center.y), 1.dp.toPx())
            }
        }
        val meter = when (exposure) { Exposure.READY -> Color(0xff91c67a); Exposure.LOW -> signal; Exposure.METERING -> brass; Exposure.UNKNOWN -> null }
        if (meter != null && finder != Finder.CANON && finder != Finder.NIKON_SP) {
            val meterX = size.width * .94f
            val meterY = size.height * .51f
            if (finder == Finder.PENTAX || finder == Finder.AE1) {
                val half = 18.dp.toPx()
                drawLine(border, Offset(meterX, meterY - half), Offset(meterX, meterY + half), 1.dp.toPx())
                if (finder == Finder.AE1) {
                    for (division in -2..2) {
                        val y = meterY + division * half / 2f
                        drawLine(border, Offset(meterX - 3.dp.toPx(), y), Offset(meterX, y), 1.dp.toPx())
                    }
                }
                val travel = if (exposure == Exposure.LOW) 17.dp.toPx() else if (exposure == Exposure.METERING) 7.dp.toPx() else 0f
                drawLine(meter, Offset(meterX - 9.dp.toPx(), meterY + travel), Offset(meterX + 3.dp.toPx(), meterY + travel), 2.dp.toPx())
            } else {
                val where = when (finder) {
                    Finder.NIKON -> Offset(meterX, meterY)
                    Finder.ZEISS -> Offset(size.width * .065f, meterY)
                    else -> Offset(size.width * .19f, size.height * .89f)
                }
                drawCircle(meter, 3.dp.toPx(), where)
                if (finder == Finder.LEICA && exposure != Exposure.READY) {
                    val offset = 7.dp.toPx()
                    drawLine(meter, where + Offset(-offset, -offset), where, 1.dp.toPx())
                    drawLine(meter, where + Offset(-offset, offset), where, 1.dp.toPx())
                }
            }
        }
        focus?.let { drawCircle(brass, radius * .72f, it, style = Stroke(1.8.dp.toPx())) }
        spot?.let {
            drawRect(brass, Offset(it.left * size.width, it.top * size.height),
                Size((it.right - it.left) * size.width, (it.bottom - it.top) * size.height), style = Stroke(1.5.dp.toPx()))
        }
    }
}

// A distinct row keeps the film picker, gallery and the fourth physical lens usable on narrow screens.
internal val CameraState.hasLensRow get() = available.size > 3 || framingOptions().isNotEmpty()

@Composable
internal fun LensBar(app: MainActivity) =
    LensBar(app.camera, !app.busy, app::chooseLens, app::text, app::chooseFraming)

@Composable
internal fun LensBar(camera: CameraState, enabled: Boolean, onSelect: (Int) -> Unit,
    text: (String) -> String = { it }, onFraming: (Int) -> Unit = {}) {
    val native = camera.available.sortedBy { camera.lensEquivalents[it] ?: it.toDouble() }
    val main = camera.visibility.mainFocal
    val frames = camera.framingOptions()
    val controls = native.map { LensFraming(it, null) }.toMutableList()
    val mainIndex = controls.indexOfFirst { it.lens == main }
    controls.addAll(mainIndex + 1, frames)
    if (controls.isEmpty()) return
    val fullRow = camera.hasLensRow
    val strip = if (fullRow) Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 1.dp) else Modifier
    BoxWithConstraints(strip) {
        val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
        val slot = (maxWidth.value + 3f) / controls.size - 3f
        val scroll = fullRow && slot < 43f
        val row = if (scroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier
        Row(row.testTag("lens-row"), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (choice in controls) key(choice.lens, choice.mm) {
                val id = choice.lens
                val mm = choice.mm
                val offer = if (mm == null) camera.teleCrop(id) else null
                var chooseFallback by remember(offer) { mutableStateOf(false) }
                val selected = when {
                    mm != null -> camera.framingMm == mm
                    offer != null && camera.framingMm == offer.mm -> true
                    else -> camera.framingMm == null && camera.current == id
                }
                val nativeName = camera.lensButtonLabel(id)
                val title = when {
                    mm != null -> mm.toString()
                    nativeName.startsWith("超广角") -> text("超广")
                    nativeName.startsWith("长焦") -> text("远摄")
                    else -> text(nativeName)
                }
                val source = camera.lensEquivalents[id].mmText()
                val detail = when {
                    offer != null -> "${offer.mm}mm " + text("裁切")
                    choice.simulated -> source.orEmpty() + " " + text("裁切")
                    else -> source
                }
                val description = if (detail == null) text(camera.lensLabel(id)) else "$title · $detail"
                val width = when {
                    !fullRow -> Modifier.width(if (mm == null) 44.dp else 51.dp)
                    scroll -> Modifier.width(58.dp)
                    else -> Modifier.weight(1f)
                }
                val corner = RoundedCornerShape(5.dp)
                Box(width.height(44.dp).clip(corner).background(if (selected) brass else ink)
                    .border(1.dp, if (selected) brass else line, corner)
                    .testTag(if (mm == null) "lens-native-$id" else "lens-frame-$mm")
                    .semantics { contentDescription = description }
                    .clickable(enabled = enabled, role = Role.Button) {
                        if (mm != null) onFraming(mm)
                        else if (offer != null) chooseFallback = true
                        else onSelect(id)
                    }, contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        FilmText(title, color = if (selected) ink else paper, fontSize = if (title.length > 6) 9.sp else 12.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, lineHeight = 15.sp)
                        if (detail != null) {
                            val widthDp = if (!fullRow) 44f else if (scroll) 58f else slot
                            val cropped = choice.simulated || offer != null
                            val fullLabelWidth = if (detail.length > 8) 63f else 54f
                            val compact = cropped && widthDp < fullLabelWidth * scale
                            val label = if (compact) text("裁切") else detail
                            FilmText(label, color = if (selected) ink else Color(0xffddd8cc),
                                fontSize = if (label.length > 8) 8.sp else 9.sp, lineHeight = 12.sp, maxLines = 1)
                        }
                    }
                    if (offer != null) DropdownMenu(chooseFallback, { chooseFallback = false }) {
                        DropdownMenuItem(text = { FilmText("重试远摄") }, onClick = {
                            chooseFallback = false
                            onSelect(id)
                        })
                        DropdownMenuItem(text = { FilmText(text("使用裁切") + " · ${offer.mm}mm") }, onClick = {
                            chooseFallback = false
                            onFraming(checkNotNull(offer.mm))
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun ShootingDeck(app: MainActivity, textures: BodyTextures?) {
    val canShoot = app.roll.phase == Phase.ARMED && app.camera.ready
    var isoDialog by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(shape).background(deck)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            val film = app.roll.film
            Box(Modifier.size(40.dp).clip(shape).clickable(enabled = app.roll.phase != Phase.CAPTURING,
                role = Role.Button, onClickLabel = app.text("选胶卷")) { app.inspectFilm(film) }) {
                FilmArt(app, film, Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                FilmText(film.label, color = paper, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                FilmText(app.notice ?: app.camera.message ?: when (app.roll.phase) {
                    Phase.NEEDS_WIND -> "拨杆过片"
                    Phase.ARMED -> "按住对焦，松手拍"
                    Phase.CAPTURING -> "正在冲印…"
                }, color = if (canShoot) brass else muted, fontSize = 10.sp, maxLines = 2, lineHeight = 12.sp)
            }
            Column(Modifier.testTag("roll-iso").clip(shape).clickable(enabled = app.canAdjustIso, role = Role.Button) { isoDialog = true }
                .padding(horizontal = 5.dp).heightIn(min = 44.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                FilmText("ISO " + app.filmIso, color = brass, fontFamily = mono, fontSize = 12.sp)
                if (app.rollGrainAmount == 0f) {
                    FilmText(if (app.uiLanguage == UiLanguage.ZH) "颗粒关" else "Grain off", color = muted, fontSize = 10.sp)
                }
            }
            if (!app.camera.hasLensRow) LensBar(app)
            Spacer(Modifier.width(4.dp))
            Box {
                GalleryButton(app::openLast, enabled = !app.busy)
                Box(Modifier.align(Alignment.BottomEnd).background(ink, RoundedCornerShape(3.dp)).padding(horizontal = 2.dp)) {
                    Engraving(String.format(Locale.US, "%02d", app.roll.frames), brass, 8)
                }
            }
        }
        if (app.camera.hasLensRow) LensBar(app)
        HorizontalDivider(color = app.shutter.finish.rim.copy(alpha = .54f))
        MechanicalDeck(app, textures) { isoDialog = true }
    }
    if (isoDialog) IsoDialog(app) { isoDialog = false }
}

@Composable
internal fun IsoDialog(app: MainActivity, dismiss: () -> Unit) {
    Dialog(dismiss) {
        Column(Modifier.clip(shape).background(deck).verticalScroll(rememberScrollState()).padding(16.dp)) {
            FilmText("ISO " + app.filmIso, color = brass, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            GrainOffAction(app)
            FilmText("颗粒随档位变粗。手机曝光由相机自动控制。", color = muted, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            for (row in (isoStops + app.roll.film.iso).distinct().sorted().chunked(3)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    for (iso in row) TextButton(onClick = { app.chooseIso(iso); dismiss() }) {
                        FilmText(iso.toString(), color = if (iso == app.filmIso) brass else paper, fontFamily = mono)
                    }
                }
            }
            TextButton({ app.chooseIso(app.roll.film.iso); dismiss() }) { FilmText("使用胶卷原档 · " + app.roll.film.iso) }
        }
    }
}

@Composable
internal fun FilmArt(app: MainActivity, film: Film, modifier: Modifier) {
    if (app.medium == RecordingMedium.INSTANT) { InstantPaperSwatch(app, film, modifier); return }
    Box(modifier.background(Color(0xff292820)), contentAlignment = Alignment.Center) {
        val artwork = app.filmArtwork(film)
        if (artwork != null) AssetArt(artwork, app.text(film.label + " · " + film.format), Modifier.fillMaxSize(), ContentScale.Fit)
        else DefaultFilmArt(film.key, app.text(film.label), Modifier.fillMaxSize())
    }
}

@Composable
internal fun FilmDeck(app: MainActivity, onOriginal: (Film) -> Unit) {
    val current = app.picker ?: return
    var brand by remember { mutableStateOf(app.filmBrand(current)) }
    val shown = app.lookArrangement.sort(if (brand == "全部") app.films else app.films.filter { app.filmBrand(it) == brand }, Film::key)
    val groups = shown.groupBy(app::filmGroupKey).values.toList()
    val brands = listOf("全部") + app.films.map(app::filmBrand).distinct().sorted()
    val brandStrip = rememberLazyListState()
    var versions by remember { mutableStateOf<List<Film>?>(null) }
    val cards = rememberLazyListState()
    LaunchedEffect(brand, brands) { brandStrip.scrollToItem(brands.indexOf(brand).coerceAtLeast(0)) }
    LaunchedEffect(brand, app.films) {
        if (groups.isNotEmpty()) cards.scrollToItem(groups.indexOfFirst { current in it }.coerceAtLeast(0))
    }
    Column(Modifier.fillMaxWidth().padding(top = 7.dp, bottom = 8.dp).clip(shape).background(deck).border(1.dp, line, shape).padding(9.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FilmText(if (app.medium == RecordingMedium.INSTANT) "相纸" else "胶卷", color = paper, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
            Engraving(groups.size.toString(), muted, 10)
        }
        LazyRow(Modifier.fillMaxWidth().padding(vertical = 6.dp), state = brandStrip,
            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            items(brands, key = { it }) { name ->
                Control(name, { brand = name }, brand == name)
            }
        }
        LookOrganizationControls(app.lookArrangement, app.films)
        LazyRow(Modifier.testTag("film-stock-list"), state = cards, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(groups, key = { group -> app.filmGroupKey(group.first()) }) { group ->
                val film = group.firstOrNull { it == current } ?: group.first()
                val selected = current in group
                Column(Modifier.width(97.dp).clip(shape).background(ink).border(if (selected) 2.dp else 1.dp,
                    if (selected) brass else line, shape).clickable(role = Role.Button) {
                        if (group.size > 1) versions = group else app.inspectFilm(film)
                    }.padding(5.dp)) {
                    FilmArt(app, film, Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(4.dp)))
                    FilmText(app.filmGroupLabel(film), color = if (selected) brass else paper, fontSize = 10.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    LookStar(app.lookArrangement, film.key)
                    if (group.size == 1 && app.metadata(film)?.imported == true) DeleteCubeChip(app, film)
                    FilmText(if (group.size > 1) "${group.size}" + app.text(" 个版本") else app.metadata(film)?.let { if (it.needsAdapter) "待适配 · 点击说明" else if (it.phoneAsset != null) "手机适配" else "本地预设" } ?: film.badge, color = muted, fontSize = 9.sp, maxLines = 1)
                }
            }
        }
        FilmText(app.filmVariantLabel(current), color = paper, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
            modifier = Modifier.padding(top = 7.dp))
        FilmText(app.metadata(current)?.input ?: (current.type + " · " + current.format + " · " + current.iso + " · " + current.badge),
            color = muted, fontSize = 10.sp)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Control("图片与来源", { onOriginal(current) })
            Spacer(Modifier.weight(1f))
            Control("取消", app::cancelPicker)
            Control(if (current == app.activeFilm) "保留此卷" else if (app.medium == RecordingMedium.INSTANT) "装相纸" else "装卷", app::load, selected = true)
        }
        Spacer(Modifier.height(8.dp))
        ImportActions(app)
    }
    versions?.let { candidates ->
        Dialog({ versions = null }) {
            Column(Modifier.fillMaxWidth().heightIn(max = 540.dp).clip(shape).background(deck).padding(16.dp)) {
                FilmText("选择版本", color = paper, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                LazyColumn(Modifier.weight(1f, fill = false).testTag("film-version-list")) {
                    items(candidates, key = Film::key) { candidate ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { TextButton({ versions = null; app.inspectFilm(candidate) }) {
                            Column(Modifier.fillMaxWidth()) {
                                FilmText(app.filmVariantLabel(candidate), color = paper, fontSize = 13.sp)
                                FilmText(app.metadata(candidate)?.input ?: candidate.badge, color = muted, fontSize = 10.sp)
                            }
                        } }
                        LookStar(app.lookArrangement, candidate.key)
                        if (app.metadata(candidate)?.imported == true) DeleteCubeChip(app, candidate)
                        }
                    }
                }
                TextButton({ versions = null }) { FilmText("返回") }
            }
        }
    }
}

@Composable
private fun ReferenceDialog(app: MainActivity, film: Film, dismiss: () -> Unit) {
    val bitmap by produceState<android.graphics.Bitmap?>(null, film) {
        value = withContext(Dispatchers.IO) {
            film.reference?.let { path -> runCatching { app.assets.open(path).use { BitmapFactory.decodeStream(it) } }.getOrNull() }
        }
    }
    Dialog(dismiss) {
        Column(Modifier.clip(shape).background(deck).verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            FilmText(app.filmBrand(film) + " " + app.filmGroupLabel(film), color = paper, fontWeight = FontWeight.Bold)
            bitmap?.let { Image(it.asImageBitmap(), app.text("胶卷或包装实拍"), Modifier.fillMaxWidth().heightIn(max = 290.dp)
                .padding(vertical = 7.dp), contentScale = ContentScale.Fit) }
            FilmText(film.credit, color = muted, fontSize = 12.sp)
            app.metadata(film)?.let { FilmText(it.input, color = muted, fontSize = 12.sp) }
            if (app.filmArtwork(film)?.startsWith("duo/film-") == true) {
                FilmText("按厂商包装重绘，作为风格参考。", color = muted, fontSize = 11.sp)
            }
            FilmText(if (bitmap == null) "查看厂商资料" else "以真实胶卷和包装为参考。", color = muted, fontSize = 11.sp)
            if (film.look != null) FilmText("使用独立制作的近似色彩曲线。", color = muted, fontSize = 11.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton({ app.openSource(film) }, enabled = app.filmSource(film).isNotBlank()) { FilmText("来源页面") }
                TextButton(dismiss) { FilmText("返回") }
            }
        }
    }
}

@Composable
private fun SettingsDialog(app: MainActivity, dismiss: () -> Unit) {
    if (app.medium != RecordingMedium.FILM) { DirectSettingsDialog(app, dismiss); return }
    var category by remember { mutableIntStateOf(0) }
    Dialog(dismiss) {
        Column(Modifier.clip(shape).background(deck).padding(14.dp)) {
            FilmText("机身设置", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf("快门", "过片", "ISO", "取景器", "成片", "语言 / Language").forEachIndexed { index, title ->
                    Control(title, { category = index }, selected = category == index)
                }
            }
            if (category == 0 || category == 1 || category == 3) {
                Toggle("锁定机身品牌", app.brandLocked, app::lockBrand)
                FilmText("快门、拨杆和取景器一起切换", color = muted, fontSize = 11.sp)
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                when (category) {
                    0 -> {
                        for (shutter in Shutter.entries) {
                            val detail = when (shutter) {
                                Shutter.LEICA -> "Leica M3 实录 · 同系旁轴参考"
                                Shutter.FM2, Shutter.AE1, Shutter.PENTAX -> "该机型真机快门"
                                else -> "模拟机械声"
                            }
                            Choice(shutter.title, detail + " · " + shutter.finish.label, app.shutter == shutter,
                                shutter.artwork) { app.chooseShutter(shutter) }
                        }
                        TextButton(app::hearShutter, enabled = app.audio) { FilmText("试听快门") }
                    }
                    1 -> {
                        for (advance in Advance.entries) {
                            val detail = if (advance.coaxialShutter) "快门与过片共轴" else "独立快门与拨杆"
                            Choice(advance.title, detail, app.advance == advance, advance.artwork) {
                                app.chooseAdvance(advance)
                            }
                        }
                        TextButton(app::hearAdvance, enabled = app.audio) { FilmText("试听拨杆") }
                    }
                    2 -> {
                        FilmIsoSettings(app)
                        FilmGrainSettings(app)
                        for (dial in DialStyle.entries) {
                            Choice(dial.title, "ASA 刻度盘", app.dial == dial, dial.artwork) { app.chooseDial(dial) }
                        }
                        TextButton(app::hearDial, enabled = app.audio) { FilmText("试听 ISO 卡点") }
                    }
                    3 -> {
                        for (finder in Finder.entries) {
                            Choice(finder.title, finder.style, app.finder == finder) { app.chooseFinder(finder) }
                        }
                    }
                    4 -> {
                        PhotoResolutionInfo(app)
                        FilmIsoSettings(app)
                        DevelopControls(app)
                        FilmGrainSettings(app)
                        Toggle("35mm 胶片齿孔", app.filmEdges, app::toggleFilmEdges)
                        if (app.filmEdges) {
                            EdgePicker(app.uiLanguage, app.roll.film, app.edgeStyle, app::chooseEdgeStyle)
                            FilmText(if (app.uiLanguage == UiLanguage.ZH) "仅胶片拍摄使用齿孔，拍立得用相纸，数码无边框。" else
                                "Film uses sprockets, instant uses paper, digital has no border.",
                                color = muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp))
                        }
                        ImprintSettings(app)
                        HorizontalDivider(color = line)
                        Toggle("兼容镜头切换", app.compatibleZoom, app::toggleCompatibleZoom)
                        FilmText("直接切换无效时开启，列表仍只显示手机实际开放的镜头。", color = muted, fontSize = 12.sp)
                    }
                    5 -> LanguageSettings(app)
                }
            }
            HorizontalDivider(color = line)
            Toggle("声音总开关", app.audio, app::toggleAudio)
            Control("管理导入", { app.showLutManager(true) }, enabled = !app.importing && !app.busy)
            Toggle("机械震感", app.haptics, app::toggleHaptic)
            if (app.haptics) {
                FilmText("震感强度", fontSize = 12.sp, color = muted)
                Slider(app.hapticStrength, app::changeHapticStrength, valueRange = .35f..1f,
                    onValueChangeFinished = app::saveHapticStrength)
            }
            Toggle("手持晃动提示", app.motionEnabled, app::toggleMotion)
            TextButton(onClick = dismiss, modifier = Modifier.align(Alignment.End)) { FilmText("完成") }
        }
    }
}

@Composable
internal fun Choice(label: String, detail: String, selected: Boolean, artwork: Int? = null, choose: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.RadioButton, onClick = choose).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected, onClick = null, modifier = Modifier.padding(8.dp))
        if (artwork != null) Image(painterResource(artwork), null, Modifier.size(50.dp, 36.dp), contentScale = ContentScale.Fit)
        Column {
            FilmText(label, color = paper, fontSize = 13.sp)
            FilmText(detail, color = muted, fontSize = if (LocalSettings.current) 12.sp else 10.sp)
        }
    }
}

@Composable
internal fun Toggle(label: String, checked: Boolean, changed: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        FilmText(label, Modifier.weight(1f), color = paper, fontSize = 14.sp)
        Switch(checked, changed)
    }
}

@Composable
private fun Badge(label: String, color: Color = paper) {
    Box(Modifier.background(ink.copy(alpha = .69f), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 4.dp)) { Engraving(label, color, 9) }
}

@Composable
internal fun Control(label: String, click: () -> Unit, selected: Boolean = false, enabled: Boolean = true) {
    val style = RoundedCornerShape(6.dp)
    val inSettings = LocalSettings.current
    Box(Modifier.heightIn(min = 44.dp).clip(style).background(if (!selected) deck else if (inSettings) Color(0xff493818) else brass).border(1.dp, if (selected) brass else line, style)
        .clickable(enabled = enabled, role = Role.Button, onClick = click).padding(horizontal = 9.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
        Engraving(label, if (selected && !inSettings) ink else if (enabled) paper else muted, if (inSettings) 13 else 11)
    }
}

@Composable
private fun Engraving(label: String, color: Color, font: Int) {
    FilmText(label, color = color, fontFamily = mono, fontSize = font.sp, letterSpacing = .15.sp, lineHeight = (font + 2).sp)
}

@Composable
internal fun PhotoResolutionInfo(app: MainActivity) {
    val zh = app.uiLanguage == UiLanguage.ZH
    fun dimensions(w: Int, h: Int) = "$w × $h  ·  " + String.format(java.util.Locale.US, "%.1f MP", w.toLong() * h / 1e6)
    (app.camera.maximumSize ?: app.camera.stillSize)?.let { size ->
        FilmText((if (zh) "镜头开放上限  " else "Lens maximum  ") + dimensions(size.width, size.height),
            color = paper, fontSize = 13.sp)
        if (app.camera.cropFraction < 1.0) {
            val area = nativeWindow(size.width, size.height, app.camera.cropFraction)
            FilmText((if (zh) "焦段裁切后  " else "After crop  ") + dimensions(area.width, area.height),
                color = brass, fontSize = 12.sp)
        }
    }
    app.saved?.let { last ->
        FilmText((if (zh) "最近成片  " else "Last photo  ") + dimensions(last.width, last.height),
            color = muted, fontSize = 12.sp)
    }
    PhotoIdentitySettings(app)
}
