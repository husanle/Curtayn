package com.filmritual.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Shares the viewfinder with focus taps. Facing and metering buttons are composed above it. */
@Composable
internal fun BoxScope.FinderExposure(app: MainActivity, focus: (Offset) -> Unit) {
    val range = app.camera.exposureRange
    if (app.medium == RecordingMedium.FILM || !app.camera.ready || !range.supported ||
        range.maximum <= range.minimum || app.exposureControlBusy) return
    var dragging by remember { mutableStateOf(false) }
    var display by remember { mutableStateOf(false) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val onTap by rememberUpdatedState(focus)
    val bias = app.exposureBias
    val label = app.text("曝光补偿")
    val value = String.format(Locale.US, "%+.1f EV", bias)
    LaunchedEffect(dragging, bias) {
        if (dragging) display = true
        else if (display) { delay(950); display = false }
    }
    Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(60.dp)
        .onPlaced { origin = it.positionInParent() }.testTag("finder-exposure")
        .semantics {
            contentDescription = label
            stateDescription = value
            progressBarRangeInfo = ProgressBarRangeInfo(bias.coerceIn(range.minimum,range.maximum),
                range.minimum..range.maximum, ((range.maximum-range.minimum)/range.detent).roundToInt().minus(1).coerceAtLeast(0))
            setProgress { app.changeExposureBias(it); true }
        }
        .pointerInput(app) { detectTapGestures { point -> onTap(point + origin) } }
        .pointerInput(app, range, app.medium, app.camera.current) {
            var pending = 0f
            val pixelsPerEv = (size.height * .18f).coerceIn(34.dp.toPx(), 68.dp.toPx())
            try {
                detectVerticalDragGestures(
                    onDragStart = { pending = app.exposureBias; dragging = true },
                    onDragCancel = { dragging = false }, onDragEnd = { dragging = false }
                ) { change, distance ->
                    change.consume()
                    pending = (pending - distance / pixelsPerEv).coerceIn(range.minimum, range.maximum)
                    app.changeExposureBias(pending)
                }
            } finally { dragging = false }
        }, contentAlignment = Alignment.CenterEnd) {
        Canvas(Modifier.padding(end = 11.dp).width(17.dp).heightIn(max = 125.dp).fillMaxHeight(.72f)) {
            val x = center.x
            val y = 9.dp.toPx().coerceAtMost(size.height * .18f)
            val h = size.height - y*2
            val tone = Color.White.copy(alpha = if (display) .96f else .68f)
            fun lineAt(a: Offset, b: Offset, color: Color = tone, width: Float = 1.4.dp.toPx()) {
                drawLine(Color.Black.copy(alpha=.52f), a, b, width + 1.2.dp.toPx(), StrokeCap.Round)
                drawLine(color, a, b, width, StrokeCap.Round)
            }
            val radius = 3.dp.toPx()
            val top = Offset(x, radius)
            val bottom = Offset(x, size.height-radius)
            val bar = Offset(radius,0f)
            lineAt(top-bar,top+bar)
            lineAt(top-Offset(0f,radius),top+Offset(0f,radius))
            lineAt(bottom-bar,bottom+bar)
            if (h > 14.dp.toPx()) {
                val pos = Offset(x,y+5.dp.toPx()+(h-10.dp.toPx())*
                    ((range.maximum-bias)/(range.maximum-range.minimum)).coerceIn(0f,1f))
                lineAt(Offset(x,y+5.dp.toPx()),Offset(x,y+h-5.dp.toPx()),tone.copy(alpha=.55f),.8.dp.toPx())
                lineAt(pos-bar*1.7f,pos+bar*1.7f,brass,2.4.dp.toPx())
            }
        }
    }
    if (display) FilmText(value, Modifier.align(Alignment.CenterEnd).padding(end = 40.dp)
        .background(ink.copy(alpha=.84f), shape).padding(horizontal = 10.dp, vertical = 5.dp),
        color = brass, fontSize = 15.sp)
}
