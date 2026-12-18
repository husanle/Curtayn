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
internal fun InstantPaperSwatch(app: MainActivity, film: Film, modifier: Modifier, format: InstantFormat = app.instantCamera.format) {
    val colors by produceState(listOf(Color(0xffa4b7b2), Color(0xffbca78c), Color(0xff586b5d)), film.key) {
        value = withContext(Dispatchers.IO) { app.instantSwatch(film).map { Color(it) } }
    }
    Canvas(modifier.semantics { contentDescription = app.text(film.label + " · 相纸色彩") }) {
        val width = minOf(size.width * .88f, size.height * format.paperAspect * .9f)
        val frame = format.frame(width / format.sheetWidth)
        translate((size.width - frame.width) / 2, (size.height - frame.height) / 2) {
            drawIntoCanvas { InstantPaperRenderer.draw(it.nativeCanvas, frame, format, stock = app.printStock) }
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
                TextButton({ choosing = true }, enabled = !app.busy) { FilmText(model.title + " ▾", fontSize = 13.sp, color = paper, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                DropdownMenu(choosing, { choosing = false }) {
                    InstantCamera.entries.forEach { camera ->
                        DropdownMenuItem(text = { FilmText(camera.title) }, onClick = { choosing = false; app.chooseInstantCamera(camera) })
                    }
                }
            }
            if (!app.camera.hasLensRow) LensBar(app)
            InstantLastPhoto(app)
        }
        if (app.camera.hasLensRow) LensBar(app)
        InstantControlPlate(app) { settings = true }
        Row(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickable(enabled = !app.busy, role = Role.Button) { app.inspectFilm(app.activeFilm) }) {
                FilmText(app.activeFilm.label + " ▾", fontSize = 12.sp, color = paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                (app.notice ?: if (app.busy) "正在出片…" else null)?.let {
                    FilmText(it, color = muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            FilmText(model.format.title + " · " + app.instantFrames, fontSize = 10.sp, color = brass)
        }
    }
    if (settings) androidx.compose.runtime.CompositionLocalProvider(LocalSettings provides true) { DirectSettingsDialog(app) { settings = false } }
}

@Composable
private fun InstantLastPhoto(app: MainActivity) {
    GalleryButton(app::openInstantLast, enabled = !app.busy)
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


@Composable
internal fun PrintStockPicker(value: PrintStock, onChange: (PrintStock) -> Unit) {
    Row(Modifier.fillMaxWidth().testTag("print-stock"), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PrintStock.entries.forEach { stock ->
            val selected = stock == value
            Column(Modifier.weight(1f).clip(shape).background(deck)
                .border(if (selected) 2.dp else 1.dp, if (selected) brass else line, shape)
                .clickable(role = Role.RadioButton) { onChange(stock) }.padding(5.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                InstantPaperRenderer.texture(stock)?.let { paper ->
                    Image(paper.asImageBitmap(), null, Modifier.fillMaxWidth().height(29.dp).clip(shape),
                        contentScale = ContentScale.Crop)
                }
                FilmText(stock.title, color = if (selected) brass else paper, fontSize = 12.sp,
                    maxLines = 1, modifier = Modifier.padding(vertical = 3.dp))
            }
        }
    }
}
