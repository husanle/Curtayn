package com.filmritual.camera

import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.semantics.*
import androidx.core.content.res.ResourcesCompat
import kotlin.math.*

internal fun isoDialAngle(iso: Int): Float=(log2(iso.coerceIn(25,3200)/100f)*40f)
internal fun closestDialIso(stops: Float): Int=isoStops.minBy { abs(log2(it/100f)-stops) }

// Pick one axis at touch slop. Crossing the centre must not reverse or jump by 180 degrees.
private enum class IsoMotion { ARC, HORIZONTAL, VERTICAL }

private fun isoMotion(origin: Offset, delta: Offset, center: Offset, width: Float): IsoMotion {
    val r = origin - center
    val tangent = abs(r.x * delta.y - r.y * delta.x)
    val radial = abs(r.x * delta.x + r.y * delta.y)
    return when {
        r.getDistance() >= .24f * width && tangent > radial -> IsoMotion.ARC
        abs(delta.x) >= abs(delta.y) -> IsoMotion.HORIZONTAL
        else -> IsoMotion.VERTICAL
    }
}

@Composable
internal fun SensitivityDial(iso: Int,style: DialStyle,enabled: Boolean,onIso: (Int)->Unit,openStops: ()->Unit,modifier: Modifier=Modifier) {
    val context=LocalContext.current
    val artwork=if(style==DialStyle.SILVER)R.drawable.dial_iso_silver_v4 else R.drawable.dial_iso_black_v4
    val bitmap=remember(context.resources,artwork){BitmapFactory.decodeResource(context.resources,artwork).asImageBitmap()}
    val font=remember(context.resources){ResourcesCompat.getFont(context,R.font.barlow_semicondensed_medium) ?: Typeface.DEFAULT}
    val rotation by animateFloatAsState(isoDialAngle(iso),tween(110),label="ISO scale position")
    val current by rememberUpdatedState(iso)
    val changed by rememberUpdatedState(onIso)
    val open by rememberUpdatedState(openStops)
    val description=LocalTranslator.current("颗粒感光度 ISO ")+iso
    Box(modifier.semantics {
        role=Role.Button;contentDescription=description
        if(enabled)onClick {open();true}else disabled()
    }.pointerInput(enabled) {
        if(!enabled)return@pointerInput
        awaitEachGesture {
            val down=awaitFirstDown();val centre=Offset(size.width/2f,size.height/2f)
            if((down.position-centre).getDistance()>size.width*.5f)return@awaitEachGesture
            down.consume()
            val width = size.width.toFloat()
            var motion: IsoMotion? = null
            var previous = down.position
            var last = current
            var stops = log2(last / 100f)
            while (true) {
                val next = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (next.isConsumed) break
                if (!next.pressed) {
                    if (motion == null) open()
                    next.consume()
                    break
                }
                next.consume()
                val distance = next.position - down.position
                if (motion == null) {
                    if (distance.getDistance() <= viewConfiguration.touchSlop) continue
                    motion = isoMotion(down.position, distance, centre, width)
                }
                val delta = next.position - previous
                val step = when (motion) {
                    IsoMotion.HORIZONTAL -> delta.x * 4f / width
                    IsoMotion.VERTICAL -> -delta.y * 4f / width
                    IsoMotion.ARC -> dialArcDelta(previous, next.position, centre, width) / 40f
                }
                previous = next.position
                stops = (stops + step).coerceIn(-2f, 5f)
                val value = closestDialIso(stops)
                if (value != last) {
                    last = value
                    changed(value)
                }
            }
        }
    }) {
        Canvas(Modifier.fillMaxSize()) {
            drawIntoCanvas { output ->
                val canvas=output.nativeCanvas;val w=size.minDimension;val cx=size.width/2;val cy=size.height/2
                val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                val saved=canvas.save();canvas.rotate(rotation,cx,cy)
                p.alpha=if(enabled)255 else 170
                canvas.drawBitmap(bitmap.asAndroidBitmap(),null,RectF(cx-w*.55f,cy-w*.55f,cx+w*.55f,cy+w*.55f),p)
                canvas.restoreToCount(saved)
                val ink=if(style==DialStyle.SILVER)0xff242421.toInt()else 0xffe6e2d7.toInt()
                p.typeface=font;p.textSize=w*.076f
                val major=setOf(25,50,100,200,400,800,1600,3200)
                for(value in isoStops) {
                    val angle=-90f-isoDialAngle(value)+rotation
                    val transform=android.graphics.Matrix().apply{setRotate(angle+90,cx,cy)}
                    val tick=Path().apply{addRect(cx-w*(if(value in major).0045f else .0025f),cy-w*.417f,
                        cx+w*(if(value in major).0045f else .0025f),cy-w*(if(value in major).365f else .389f),Path.Direction.CW);transform(transform)}
                    canvas.drawMachinedCut(tick,w,ink,if(enabled)255 else 150)
                    if(value in major) {
                        val radius=w*.305f;val radians=Math.toRadians(angle.toDouble())
                        val x=cx+cos(radians).toFloat()*radius;val y=cy+sin(radians).toFloat()*radius
                        val text=value.toString();val glyph=Path()
                        p.getTextPath(text,0,text.length,x-p.measureText(text)/2,y-(p.fontMetrics.ascent+p.fontMetrics.descent)/2,glyph)
                        glyph.transform(android.graphics.Matrix().apply{setRotate(angle+90,x,y)})
                        canvas.drawMachinedCut(glyph,w,ink,if(enabled)255 else 150)
                    }
                }
                // Fixed body index sits outside the engraved scale and never turns with the face.
                p.style=Paint.Style.STROKE;p.strokeWidth=w*.011f;p.color=if(style==DialStyle.SILVER)0xff4a4b43.toInt()else 0xffd4bd86.toInt();p.alpha=255
                canvas.drawLine(cx,cy-w*.447f,cx,cy-w*.492f,p)
            }
        }
    }
}
