package com.filmritual.camera

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import kotlin.math.*

/** A scale on the existing color/style dial. Exposure numbers are reserved for the EV dial. */
internal fun drawSelectorScale(canvas: Canvas, x: Float, y: Float, radius: Float, rotation: Float, strength: Float?) {
    if (radius <= 0) return
    val p=Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface=Typeface.create("sans-serif-condensed",Typeface.BOLD)
        textAlign=Paint.Align.LEFT; textSize=radius*.29f; strokeCap=Paint.Cap.SQUARE }
    val count=if(strength==null)60 else 20
    for (i in 0..count) {
        if (strength==null && i==count) continue
        val major= i % 4 == 0
        val angle=if(strength==null) -90f+i*6f+rotation else -90f+(i/20f-strength)*250f
        val a=Math.toRadians(angle.toDouble());val r0=radius*(if(major).88f else .94f)
        val x0=x+cos(a).toFloat()*r0;val y0=y+sin(a).toFloat()*r0
        val x1=x+cos(a).toFloat()*radius;val y1=y+sin(a).toFloat()*radius
        p.style=Paint.Style.STROKE;p.color=0xff030403.toInt();p.strokeWidth=radius*(if(major).065f else .03f)
        canvas.drawLine(x0,y0,x1,y1,p)
        p.color=0xffe6e1d3.toInt();p.strokeWidth*=.52f;canvas.drawLine(x0,y0,x1,y1,p)
        if (strength!=null && major) {
            val label=(i*5).toString();val tx=x+cos(a).toFloat()*radius*.65f;val ty=y+sin(a).toFloat()*radius*.65f
            val path=Path();p.getTextPath(label,0,label.length,tx-p.measureText(label)/2,
                ty-(p.fontMetrics.ascent+p.fontMetrics.descent)/2,path)
            canvas.save();canvas.rotate(angle+90,tx,ty)
            p.style=Paint.Style.STROKE;p.strokeWidth=radius*.05f;p.color=0xff020302.toInt();canvas.drawPath(path,p)
            p.style=Paint.Style.FILL;p.color=0xffe6e1d3.toInt();canvas.drawPath(path,p);canvas.restore()
        }
    }
    p.style=Paint.Style.STROKE;p.strokeWidth=radius*.07f;p.color=0xffdbbd7b.toInt()
    canvas.drawLine(x,y-radius*1.07f,x,y-radius*1.20f,p)
}
