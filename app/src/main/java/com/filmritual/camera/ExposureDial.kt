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
    val resources = LocalContext.current.resources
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
                bitmap?.let { canvas.drawBitmap(it.asAndroidBitmap(), null, RectF(cx-w*.49f,cy-w*.49f,cx+w*.49f,cy+w*.49f),p) }
                canvas.restore()
                val brightInk = ((design.ink shr 16 and 255) + (design.ink shr 8 and 255) + (design.ink and 255)) > 450
                p.typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
                p.textAlign = Paint.Align.LEFT
                p.textSize = w * if (hole > 0) .102f else .123f
                p.strokeCap = Paint.Cap.SQUARE
                fun engrave(path: Path, faded: Boolean) {
                    val alpha = if (!enabled) 135 else if (faded) 85 else 255
                    p.shader = null; p.alpha = alpha
                    p.style = Paint.Style.STROKE; p.strokeWidth = w * .013f
                    p.color = 0xff030403.toInt()
                    canvas.save(); canvas.translate(w*.003f,w*.004f); canvas.drawPath(path,p); canvas.restore()
                    p.strokeWidth = w * .006f; p.color = if (brightInk) 0xff96958c.toInt() else 0xfff8f6e8.toInt()
                    p.alpha = (alpha * .66f).toInt()
                    canvas.save(); canvas.translate(-w*.003f,-w*.003f); canvas.drawPath(path,p); canvas.restore()
                    p.style = Paint.Style.FILL; p.alpha = alpha
                    p.shader = LinearGradient(0f,cy-w*.45f,0f,cy+w*.45f,
                        if (brightInk) intArrayOf(0xfffaf7e8.toInt(),design.ink.toInt(),0xffb3b0a1.toInt())
                        else intArrayOf(0xff151613.toInt(),design.ink.toInt(),0xff3f4038.toInt()),null,Shader.TileMode.CLAMP)
                    canvas.drawPath(path,p); p.shader = null
                }
                val rotation = value * design.degreesPerEv * design.direction
                for (third in -9..9) {
                    val ev = third / 3f
                    val angle = design.indexAngle - ev * design.degreesPerEv * design.direction + rotation
                    val radians = Math.toRadians(angle.toDouble())
                    val faded = range.supported && (ev < range.minimum-.01f || ev > range.maximum+.01f)
                    val r1 = w * if (third % 3 == 0) { if (hole>0) .425f else .375f } else .437f
                    val r2 = w * .461f
                    val tick = Path().apply {
                        moveTo(cx+cos(radians).toFloat()*r1,cy+sin(radians).toFloat()*r1)
                        lineTo(cx+cos(radians).toFloat()*r2,cy+sin(radians).toFloat()*r2)
                    }
                    // Recessed tick: dark cut, one highlighted edge, then the filled incision.
                    p.style = Paint.Style.STROKE; p.strokeWidth = w * if (third%3==0) .018f else .007f
                    p.color = 0xff030403.toInt(); p.alpha = if (enabled) 230 else 130; canvas.drawPath(tick,p)
                    p.strokeWidth *= .64f; p.color = design.ink.toInt(); p.alpha = if (faded) 80 else if (enabled) 255 else 150
                    canvas.save();canvas.translate(-w*.002f,-w*.002f);canvas.drawPath(tick,p);canvas.restore()
                    if (third%3==0) {
                        val radius = w * if (hole>0) .377f else .295f
                        val x = cx+cos(radians).toFloat()*radius; val y = cy+sin(radians).toFloat()*radius
                        val label = when { third>0 -> "+${third/3}"; third<0 -> "−${-third/3}"; else -> "0" }
                        val baseline = y-(p.fontMetrics.ascent+p.fontMetrics.descent)/2
                        val glyph = Path(); p.getTextPath(label,0,label.length,x-p.measureText(label)/2,baseline,glyph)
                        canvas.save();canvas.rotate(angle+90,x,y);engrave(glyph,faded);canvas.restore()
                    }
                }
                if (hole>0) {
                    p.style=Paint.Style.STROKE;p.strokeWidth=w*.009f;p.color=0xff121410.toInt();p.alpha=200
                    canvas.drawCircle(cx,cy,hole+w*.004f,p)
                    p.strokeWidth=w*.003f;p.color=0xffdfddd0.toInt();p.alpha=150
                    canvas.drawCircle(cx,cy,hole+w*.011f,p)
                }
                canvas.restoreToCount(saved)
                p.shader=null;p.alpha=if(enabled)255 else 150;p.style=Paint.Style.STROKE
                p.color=design.accent.toInt();p.strokeWidth=w*.022f
                canvas.save();canvas.rotate(design.indexAngle+90,cx,cy)
                canvas.drawLine(cx,cy-w*.465f,cx,cy-w*.499f,p);canvas.restore()
            }
        }
    }
}
