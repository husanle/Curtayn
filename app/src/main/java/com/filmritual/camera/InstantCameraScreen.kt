package com.filmritual.camera

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun InstantPaperSwatch(app: MainActivity, film: Film, modifier: Modifier) {
    val colors by produceState(listOf(Color(0xffa4b7b2), Color(0xffbca78c), Color(0xff586b5d)), film.key) {
        value = withContext(Dispatchers.IO) { app.instantSwatch(film).map { Color(it) } }
    }
    Canvas(modifier.semantics { contentDescription = app.text(film.label + " · 相纸色彩") }) {
        val format = app.instantCamera.format
        val width = minOf(size.width * .88f, size.height * format.paperAspect * .9f)
        val frame = format.frame(width / format.sheetWidth)
        translate((size.width - frame.width) / 2, (size.height - frame.height) / 2) {
            drawIntoCanvas { InstantPaperRenderer.draw(it.nativeCanvas, frame) }
            drawRect(Brush.verticalGradient(colors), Offset(frame.left, frame.top), Size(frame.photoWidth, frame.photoHeight))
        }
    }
}

@Composable
internal fun InstantModelCard(model: InstantCamera, enabled: Boolean, selected: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(shape).background(deck).border(1.dp, line, shape)
        .clickable(enabled = enabled, role = Role.Button, onClick = selected).padding(12.dp)) {
        AssetArt(model.artwork, model.title, Modifier.fillMaxWidth().height(128.dp), ContentScale.Fit)
        FilmText(model.brand + " · " + model.title, fontSize = 16.sp, color = paper, fontWeight = FontWeight.SemiBold)
        FilmText(model.description, color = muted, fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp))
    }
}

@Composable
internal fun InstantShootingDeck(app: MainActivity) {
    var settings by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    val model = app.instantCamera
    Column(Modifier.fillMaxWidth().padding(top = 4.dp).clip(shape).background(deck)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                TextButton({ choosing = true }, enabled = !app.busy) { FilmText(model.title + " ▾", fontSize = 13.sp, color = paper) }
                DropdownMenu(choosing, { choosing = false }) {
                    InstantCamera.entries.forEach { camera ->
                        DropdownMenuItem(text = { FilmText(camera.title) }, onClick = { choosing = false; app.chooseInstantCamera(camera) })
                    }
                }
            }
            LensBar(app)
            TextButton({ settings = true }) { FilmText("设置", fontSize = 11.sp) }
        }
        Row(Modifier.fillMaxWidth().height(94.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                InstantPaperSwatch(app, app.activeFilm, Modifier.size(54.dp, 70.dp).clip(shape)
                    .clickable(enabled = !app.busy, role = Role.Button) { app.inspectFilm(app.activeFilm) })
            }
            InstantShutter(app)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { InstantLastPhoto(app) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickable(enabled = !app.busy, role = Role.Button) { app.inspectFilm(app.activeFilm) }) {
                FilmText(app.activeFilm.label + " ▾", fontSize = 12.sp, color = paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                FilmText(app.notice ?: if (app.busy) "正在出片…" else "选择相纸与色彩", color = muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilmText(model.format.title + " · " + app.instantFrames, fontSize = 10.sp, color = brass)
        }
    }
    if (settings) DirectSettingsDialog(app) { settings = false }
}

@Composable
private fun InstantShutter(app: MainActivity) {
    val model = app.instantCamera
    var pressed by remember(model) { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) .95f else 1f, label = "instant shutter")
    Canvas(Modifier.size(76.dp).clip(CircleShape).testTag("instant-shutter")
        .semantics {
            contentDescription = app.text("快门") + " · " + model.title; role = Role.Button
            if (!app.canShoot) disabled()
            onClick { val accepted = app.canShoot; if (accepted) { app.preFocus(); app.shoot() }; accepted }
        }.pointerInput(app.canShoot, model) {
            detectTapGestures(onPress = {
                if (!app.canShoot) return@detectTapGestures
                pressed = true; app.preFocus()
                try { if (tryAwaitRelease()) app.shoot() } finally { pressed = false }
            })
        }.graphicsLayer { scaleX = scale; scaleY = scale; translationY = if (pressed) 1.dp.toPx() else 0f }) {
        val radius = size.minDimension / 2
        drawCircle(Color.Black, radius)
        drawCircle(Brush.linearGradient(listOf(Color(0xffedece6), Color(0xff737770), Color(0xffd4d7d0), Color(0xff373c39))), radius - 2.dp.toPx())
        for (n in 0..5) drawCircle(Color.Black.copy(alpha = .06f), radius - (3 + n * .7f).dp.toPx(), style = Stroke(.5.dp.toPx()))
        drawCircle(Color(0xff232523), radius * .81f)
        val face = if (model.brand == "Polaroid") listOf(Color(0xffdf5543), Color(0xffb92e20), Color(0xff6d1814))
            else listOf(Color(0xfff4f3ed), Color(0xffb4b8b1), Color(0xff747c75))
        drawCircle(Brush.radialGradient(face, center - Offset(radius * .28f, radius * .35f), radius * 1.5f), radius * .74f)
        drawCircle(Color.White.copy(alpha = .26f), radius * .70f, style = Stroke(.6.dp.toPx()))
    }
}

@Composable
private fun InstantLastPhoto(app: MainActivity) {
    val saved = app.instantSaved
    var released by remember(saved?.uri) { mutableStateOf(false) }
    LaunchedEffect(saved?.uri) { released = saved != null }
    val progress by animateFloatAsState(if (released) 1f else 0f, tween(900), label = "instant print")
    Box(Modifier.size(58.dp, 72.dp).clip(shape), contentAlignment = Alignment.Center) {
        saved?.let { frame ->
            Image(frame.thumb.asImageBitmap(), app.text("查看相片"), Modifier.fillMaxSize()
                .graphicsLayer { translationY = (1 - progress) * size.height; alpha = progress }
                .clickable(role = Role.Button, onClick = app::openInstantLast), contentScale = ContentScale.Fit)
        } ?: FilmText(if (app.busy) "正在出片…" else "相册", color = muted, fontSize = 11.sp)
    }
}

@Composable
internal fun InstantFinderOverlay(focus: Offset?, spot: MeteringZone?, modifier: Modifier) {
    Canvas(modifier) {
        val c = Color.White.copy(alpha = .58f)
        val half = size.minDimension * .035f
        for (sign in listOf(-1, 1)) {
            drawLine(c, center + Offset(sign * half, 0f), center + Offset(sign * half * 2, 0f), 1.dp.toPx())
            drawLine(c, center + Offset(0f, sign * half), center + Offset(0f, sign * half * 2), 1.dp.toPx())
        }
        focus?.let { drawCircle(brass, half * 1.6f, it, style = Stroke(1.dp.toPx())) }
        spot?.let { drawRect(brass, Offset(it.left * size.width, it.top * size.height),
            Size((it.right - it.left) * size.width, (it.bottom - it.top) * size.height), style = Stroke(1.dp.toPx())) }
    }
}
