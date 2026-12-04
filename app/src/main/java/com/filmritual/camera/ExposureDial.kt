package com.filmritual.camera

import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.*

internal fun exposureValue(value: Float): String = String.format(Locale.US, "%+.1f", if (abs(value) < .001f) 0f else value)
internal fun dialArcDelta(previous: Offset, current: Offset, center: Offset, width: Float): Float {
    val a = previous - center; val b = current - center
    if (minOf(a.getDistance(), b.getDistance()) < width * .18f) return (current.x - previous.x) / width * 252f
    val angle = Math.toDegrees(atan2((a.x * b.y - a.y * b.x).toDouble(), (a.x * b.x + a.y * b.y).toDouble())).toFloat()
    return angle.takeIf(Float::isFinite) ?: 0f
}

@Composable
internal fun ExposureCompensationPanel(value: Float, range: ExposureDialRange, design: ExposureDialDesign,
    enabled: Boolean, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    @Composable fun Reading() {
        Column(horizontalAlignment = Alignment.Start) {
            FilmText("曝光补偿", color = muted, fontSize = 11.sp)
            FilmText(exposureValue(value) + " EV", color = if (enabled) paper else muted, fontFamily = mono, fontSize = 16.sp)
        }
    }
    Row(modifier.fillMaxWidth().height(104.dp).padding(horizontal = 14.dp).testTag("exposure-panel"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (design.placement == DialPlacement.RIGHT) Box(Modifier.weight(1f)) { Reading() }
        ExposureDial(value, range, design, enabled, onChange, Modifier.size(100.dp))
        if (design.placement == DialPlacement.LEFT) Box(Modifier.weight(1f)) { Reading() }
    }
}

/** A bounded round gesture target. The scale is native drawing, never baked into the texture. */
@Composable
internal fun ExposureDial(value: Float, range: ExposureDialRange, design: ExposureDialDesign, enabled: Boolean,
    onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    val resources = LocalContext.current.resources
    val bitmap = remember(resources, design.artwork) { BitmapFactory.decodeResource(resources, design.artwork,
        BitmapFactory.Options().apply { inSampleSize = 2 }).asImageBitmap() }
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val description = LocalTranslator.current("曝光补偿")
    val rear = design.wheel == ExposureWheel.REAR || design.artwork == R.drawable.exposure_rear_wheel || design.wheel == ExposureWheel.LIGHT_DARK
    Box(modifier.testTag("exposure-dial").semantics {
        contentDescription = description
        stateDescription = exposureValue(value) + " EV"
        progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(range.minimum, range.maximum), range.minimum..range.maximum,
            ((range.maximum - range.minimum) / range.detent).roundToInt().minus(1).coerceAtLeast(0))
        if (!enabled) disabled()
        setProgress { requested -> if (enabled) { change(range.quantize(requested)); true } else false }
        onClick { if (enabled) { change(0f); true } else false }
    }.pointerInput(enabled, range, design) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown()
            val center = Offset(size.width / 2f, size.height / 2f)
            if ((down.position - center).getDistance() > size.width / 2f) return@awaitEachGesture
            down.consume()
            var previous = down.position
            var travel = 0f
            var start = current
            var emitted = current
            var dragging = false
            while (true) {
                val event = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (event.isConsumed) break
                if (!event.pressed) {
                    if (!dragging && (event.position - center).getDistance() <= size.width * .22f) change(0f)
                    event.consume(); break
                }
                travel += dialArcDelta(previous, event.position, center, size.width.toFloat())
                previous = event.position
                if ((event.position - down.position).getDistance() > viewConfiguration.touchSlop) dragging = true
                if (dragging) {
                    val raw = start + travel / (design.degreesPerEv * design.direction)
                    val next = range.quantize(raw)
                    if (next != emitted) { emitted = next; change(next) }
                    if (raw < range.minimum || raw > range.maximum) { start = next; travel = 0f }
                }
                event.consume()
            }
        }
    }) {
        Image(bitmap, null, Modifier.fillMaxSize().padding(if (rear) 18.dp else 5.dp).graphicsLayer {
            rotationZ = value * design.degreesPerEv * design.direction
            alpha = if (enabled) 1f else .62f
        })
        Canvas(Modifier.fillMaxSize()) {
            drawIntoCanvas { target ->
                val canvas = target.nativeCanvas
                val w = size.minDimension; val cx = size.width / 2; val cy = size.height / 2
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                    textSize = w * if (rear) .088f else .097f; strokeCap = Paint.Cap.SQUARE
                }
                fun color(value: Long) = value.toInt()
                if (rear) {
                    // The rear wheel itself is unnumbered on the real camera; an added stationary EV scale surrounds it.
                    paint.color = 0xff171816.toInt(); canvas.drawCircle(cx, cy, w * .495f, paint)
                    // Restore wheel over the scale backing without tinting its materials.
                    val saved = canvas.save()
                    canvas.rotate(value * design.degreesPerEv * design.direction, cx, cy)
                    canvas.drawBitmap(bitmap.asAndroidBitmap(), null,
                        android.graphics.RectF(cx - w * .32f, cy - w * .32f, cx + w * .32f, cy + w * .32f), paint)
                    canvas.restoreToCount(saved)
                }
                if (design.wheel == ExposureWheel.LIGHT_DARK) {
                    paint.color = 0xff181918.toInt(); canvas.drawCircle(cx, cy, w * .32f, paint)
                    paint.color = 0xffd7d0bc.toInt()
                    canvas.drawArc(cx - w * .29f, cy - w * .29f, cx + w * .29f, cy + w * .29f,
                        -90f + value * 18f, 180f, true, paint)
                    paint.color = 0xff383933.toInt(); canvas.drawCircle(cx, cy, w * .20f, paint)
                }
                for (third in -9..9) {
                    val ev = third / 3f
                    val angle = design.indexAngle - ev * design.degreesPerEv * design.direction +
                        if (rear || design.wheel == ExposureWheel.LIGHT_DARK) 0f else value * design.degreesPerEv * design.direction
                    val radians = Math.toRadians(angle.toDouble())
                    val faded = range.supported && (ev < range.minimum - .01f || ev > range.maximum + .01f)
                    paint.color = color(design.ink)
                    paint.alpha = if (!enabled) 150 else if (faded) 80 else 255
                    paint.strokeWidth = w * if (third % 3 == 0) .017f else .008f
                    val r1 = w * if (rear) { if (third % 3 == 0) .437f else .452f } else { if (third % 3 == 0) .385f else .409f }
                    val r2 = w * if (rear) .476f else .444f
                    canvas.drawLine(cx + cos(radians).toFloat() * r1, cy + sin(radians).toFloat() * r1,
                        cx + cos(radians).toFloat() * r2, cy + sin(radians).toFloat() * r2, paint)
                    if (third % 3 == 0) {
                        val radius = w * if (rear) .375f else .318f
                        val x = cx + cos(radians).toFloat() * radius
                        val y = cy + sin(radians).toFloat() * radius
                        val label = when { third > 0 -> "+${third / 3}"; third < 0 -> "−${-third / 3}"; else -> "0" }
                        canvas.save()
                        if (!rear) canvas.rotate(angle + 90, x, y)
                        canvas.drawText(label, x, y - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2, paint)
                        canvas.restore()
                    }
                }
                paint.alpha = if (enabled) 255 else 150
                paint.color = if (rear) 0xffdad9d0.toInt() else color(design.ink)
                paint.textSize = w * .085f
                if (design.centerLabel.isNotEmpty()) canvas.drawText(design.centerLabel, cx,
                    cy - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2, paint)
                // Index is fixed to the body for top dials, and follows the selected value for rear wheels.
                val index = design.indexAngle - if (rear || design.wheel == ExposureWheel.LIGHT_DARK)
                    value * design.degreesPerEv * design.direction else 0f
                canvas.save(); canvas.rotate(index + 90, cx, cy)
                paint.color = color(design.accent); paint.strokeWidth = w * .026f
                canvas.drawLine(cx, cy - w * .458f, cx, cy - w * .495f, paint)
                canvas.restore()
            }
        }
    }
}
