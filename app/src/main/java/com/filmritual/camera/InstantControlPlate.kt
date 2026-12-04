package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2

private val controlArtCache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

/** A cropped mechanical panel; the full camera remains in the model-selection shelf. */
@Composable
internal fun InstantControlPlate(app: MainActivity, settings: () -> Unit) {
    val model = app.instantCamera
    val assets = LocalContext.current.assets
    val bitmap by key(model) { produceState<Bitmap?>(controlArtCache.get(model.controlsArtwork), model) {
        value = withContext(Dispatchers.IO) {
            controlArtCache.get(model.controlsArtwork) ?: runCatching {
                assets.open(model.controlsArtwork).use { BitmapFactory.decodeStream(it) }
                    ?.also { controlArtCache.put(model.controlsArtwork, it) }
            }.getOrNull()
        }
    } }
    var pressed by remember(model) { mutableStateOf(false) }
    var angle by remember(model) { mutableFloatStateOf(0f) }
    val shownAngle by animateFloatAsState(angle, label = "instant color wheel")
    val depression by animateFloatAsState(if (pressed) .96f else 1f, label = "instant release")
    val available = app.libraryReady && !app.busy && bitmap != null
    val canShoot = available && app.canShoot
    val layout = model.controls
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(3f).clip(shape).background(Color(0xff272823))
        .testTag("instant-control-plate")) {
        bitmap?.let { source ->
            val renderer = remember(source) { InstantControlRenderer(source) }
            Canvas(Modifier.matchParentSize().testTag("instant-controls-ready").semantics {
                contentDescription = model.title + " · " + app.text("相机控制区")
            }) {
                drawIntoCanvas {
                    renderer.draw(it.nativeCanvas, size.width, size.height, layout, shownAngle, depression,
                        if (model == InstantCamera.MINI90) model.exposureMount to
                            (app.exposureBias * app.exposureDesign.degreesPerEv * app.exposureDesign.direction) else null)
                    drawSelectorScale(it.nativeCanvas, size.width * layout.dial.x, size.height * layout.dial.y,
                        size.height * layout.dial.diameter * .34f, shownAngle, null)
                }
            }
        }
        fun target(zone: ControlCircle): Modifier {
            val diameter = (maxHeight * zone.diameter).coerceIn(48.dp, minOf(78.dp, maxHeight))
            val top = (maxHeight * zone.y - diameter / 2).coerceIn(0.dp, maxHeight - diameter)
            return Modifier.offset(maxWidth * zone.x - diameter / 2, top)
                .size(diameter).clip(CircleShape)
        }
        Box(target(layout.shutter).testTag("instant-shutter").semantics {
            contentDescription = app.text("快门") + " · " + model.title; role = Role.Button
            if (!canShoot) disabled()
            onClick(app.text("拍照")) { if (canShoot) { app.preFocus(); app.shoot() }; canShoot }
        }.pointerInput(canShoot, model) {
            if (canShoot) detectTapGestures(onPress = {
                pressed = true; app.preFocus()
                try { if (tryAwaitRelease()) app.shoot() } finally { pressed = false }
            })
        })
        Box(target(layout.dial).testTag("instant-dial").semantics {
            contentDescription = app.text("色彩拨盘"); stateDescription = app.activeFilm.label; role = Role.Button
            if (!available) disabled()
            onClick(app.text("选择相纸与色彩")) { if (available) app.inspectFilm(app.activeFilm); available }
            customActions = listOf(CustomAccessibilityAction(app.text("上一种色彩")) {
                if (available) { app.stepInstantLook(-1); angle -= 24f }; available
            }, CustomAccessibilityAction(app.text("下一种色彩")) {
                if (available) { app.stepInstantLook(1); angle += 24f }; available
            })
        }.pointerInput(available, model) {
            if (available) detectTapGestures(onTap = { app.inspectFilm(app.activeFilm) })
        }.pointerInput(available, model) {
            if (!available) return@pointerInput
            var movement = 0f
            var linear = false
            detectDragGestures(onDragStart = {
                movement = 0f
                linear = (it - Offset(size.width / 2f, size.height / 2f)).getDistance() < size.width * .30f
            }) { change, drag ->
                change.consume()
                val axis = Offset(size.width / 2f, size.height / 2f)
                val before = change.previousPosition - axis; val after = change.position - axis
                val motion = if (linear) (drag.x - drag.y * .45f) * 180f / size.width else {
                    val degrees = ((atan2(after.y, after.x) - atan2(before.y, before.x)) * 180f / Math.PI).toFloat()
                    ((degrees + 540f) % 360f - 180f).coerceIn(-45f, 45f)
                }
                movement += motion
                while (abs(movement) >= 24f) {
                    val direction = if (movement > 0f) 1 else -1
                    app.stepInstantLook(direction); angle += direction * 24f; movement -= direction * 24f
                }
            }
        })
        // A concentric outer ring uses free leather around the original mode button.
        // Its center is transparent. The unchanged mode button is composed above it.
        val exposureMount = model.exposureMount
        val exposureSize = maxHeight * exposureMount.diameter
        MountedExposureDial(app, Modifier.offset(maxWidth * exposureMount.x - exposureSize / 2,
            maxHeight * exposureMount.y - exposureSize / 2).size(exposureSize), innerFraction = .31f, embeddedArtwork = model == InstantCamera.MINI90)
        Box(target(layout.mode).testTag("instant-mode").semantics {
            contentDescription = app.text("风格设置"); role = Role.Button
            if (!available) disabled()
            onClick { if (available) settings(); available }
        }.pointerInput(available, model) { if (available) detectTapGestures(onTap = { settings() }) })
    }
}
