package com.filmritual.camera

import android.graphics.BitmapFactory
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.core.content.res.ResourcesCompat
import java.util.Locale
import kotlin.math.*

internal fun exposureValue(value: Float): String = String.format(Locale.US, "%+.1f", if (abs(value) < .001f) 0f else value)
internal fun dialArcDelta(previous: Offset, current: Offset, center: Offset, width: Float): Float {
    val a = previous - center; val b = current - center
    if (minOf(a.getDistance(), b.getDistance()) < width * .18f) return (current.x - previous.x) / width * 252f
    val angle = Math.toDegrees(atan2((a.x * b.y - a.y * b.x).toDouble(), (a.x * b.x + a.y * b.y).toDouble())).toFloat()
    return angle.takeIf(Float::isFinite) ?: 0f
}

/** A machined dial face, optionally an annulus around an existing button. No extra captions. */
@Composable
internal fun ExposureDial(value: Float, range: ExposureDialRange, design: ExposureDialDesign, enabled: Boolean,
    onChange: (Float) -> Unit, modifier: Modifier = Modifier, innerFraction: Float = 0f, drawBase: Boolean = true) {
    val context = LocalContext.current
    val resources = context.resources
    val font = remember(resources) { ResourcesCompat.getFont(context, R.font.barlow_semicondensed_medium) ?: Typeface.DEFAULT }
    val bitmap = remember(resources, design.artwork, drawBase) { if (drawBase) BitmapFactory.decodeResource(resources, design.artwork,
        BitmapFactory.Options().apply { inSampleSize = 2 }).asImageBitmap() else null }
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val description = LocalTranslator.current("曝光补偿")
    Box(modifier.testTag("exposure-dial").semantics {
        contentDescription = description
        stateDescription = exposureValue(value) + " EV"
        progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(range.minimum, range.maximum), range.minimum..range.maximum,
            ((range.maximum - range.minimum) / range.detent).roundToInt().minus(1).coerceAtLeast(0))
        if (!enabled) disabled()
        setProgress { requested -> if (enabled) { change(range.quantize(requested)); true } else false }
        onClick { if (enabled) { change(0f); true } else false }
    }.pointerInput(enabled, range, design, innerFraction) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown()
            val center = Offset(size.width / 2f, size.height / 2f)
            val distance = (down.position - center).getDistance()
            if (distance > size.width / 2f || distance < size.width * innerFraction) return@awaitEachGesture
            down.consume()
            var previous = down.position
            var travel = 0f; var start = current; var emitted = current; var dragging = false
            while (true) {
                val event = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (event.isConsumed) break
                if (!event.pressed) {
                    if (!dragging && innerFraction == 0f && (event.position - center).getDistance() <= size.width * .22f) change(0f)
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
        Canvas(Modifier.fillMaxSize()) {
            drawIntoCanvas { output ->
                val canvas = output.nativeCanvas
                val w = size.minDimension; val cx = size.width / 2; val cy = size.height / 2
                val hole = innerFraction * w
                val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                val saved = canvas.save()
                if (hole > 0) {
                    val mask = Path().apply {
                        fillType = Path.FillType.EVEN_ODD
                        addCircle(cx, cy, w * .5f, Path.Direction.CW)
                        addCircle(cx, cy, hole, Path.Direction.CW)
                    }
                    canvas.clipPath(mask)
                }
                canvas.save(); canvas.rotate(value * design.degreesPerEv * design.direction, cx, cy)
                p.alpha = if (enabled) 255 else 165
                bitmap?.let { canvas.drawBitmap(it.asAndroidBitmap(), null, RectF(cx-w*.55f,cy-w*.55f,cx+w*.55f,cy+w*.55f),p) }
                canvas.restore()
                p.typeface = font
                p.textAlign = Paint.Align.LEFT
                p.textSize = w * if (hole > 0) .092f else .123f
                p.strokeCap = Paint.Cap.SQUARE
                fun engrave(path: Path, faded: Boolean) {
                    canvas.drawMachinedCut(path,w,design.ink.toInt(),if(!enabled)135 else if(faded)85 else 255)
                }
                val rotation = value * design.degreesPerEv * design.direction
                for (third in -9..9) {
                    val ev = third / 3f
                    val angle = design.indexAngle - ev * design.degreesPerEv * design.direction + rotation
                    val radians = Math.toRadians(angle.toDouble())
                    val faded = range.supported && (ev < range.minimum-.01f || ev > range.maximum+.01f)
                    val r1 = w * if (third % 3 == 0) { if (hole>0) .414f else .361f } else if(hole>0).423f else .395f
                    val r2 = w * if(hole>0).438f else .417f
                    val tick = Path().apply {
                        val halfWidth = w * if(third % 3 == 0) .0065f else .003f
                        addRect(cx-halfWidth,cy-r2,cx+halfWidth,cy-r1,Path.Direction.CW)
                        transform(android.graphics.Matrix().apply { setRotate(angle+90,cx,cy) })
                    }
                    engrave(tick,faded)
                    if (third%3==0) {
                        val radius = w * if (hole>0) .363f else .277f
                        val x = cx+cos(radians).toFloat()*radius; val y = cy+sin(radians).toFloat()*radius
                        val label = when { third>0 -> "+${third/3}"; third<0 -> "−${-third/3}"; else -> "0" }
                        val baseline = y-(p.fontMetrics.ascent+p.fontMetrics.descent)/2
                        val glyph = Path(); p.getTextPath(label,0,label.length,x-p.measureText(label)/2,baseline,glyph)
                        glyph.transform(android.graphics.Matrix().apply { setRotate(angle+90,x,y) })
                        engrave(glyph,faded)
                    }
                }
                if (hole>0) {
                    p.style=Paint.Style.STROKE;p.strokeWidth=w*.009f;p.color=0xff121410.toInt();p.alpha=200
                    canvas.drawCircle(cx,cy,hole+w*.004f,p)
                    p.strokeWidth=w*.003f;p.color=0xffdfddd0.toInt();p.alpha=150
                    canvas.drawCircle(cx,cy,hole+w*.011f,p)
                }
                canvas.restoreToCount(saved)
                canvas.drawBodyIndex(cx,cy,w,design.indexAngle,design.accent.toInt(),enabled)
            }
        }
    }
}
