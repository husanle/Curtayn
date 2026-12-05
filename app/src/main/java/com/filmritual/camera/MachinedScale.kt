package com.filmritual.camera

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.LinearGradient
import android.graphics.Shader

/** Filled shallow incisions: the shadow and reflection stay inside the cut, never below a raised glyph. */
internal fun Canvas.drawMachinedCut(path: Path,scale: Float,colour: Int,alpha: Int=255) {
    val p=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=colour;this.alpha=alpha}
    drawPath(path,p)
    val cut=save();clipPath(path)
    p.style=Paint.Style.STROKE;p.strokeWidth=(scale*.0028f).coerceAtLeast(.35f)
    p.color=0xff030403.toInt();p.alpha=(alpha*.48f).toInt()
    save();translate(scale*.0017f,scale*.0022f);drawPath(path,p);restore()
    p.strokeWidth=(scale*.0018f).coerceAtLeast(.25f);p.color=0xfff1ede0.toInt();p.alpha=(alpha*.30f).toInt()
    save();translate(-scale*.0015f,-scale*.0015f);drawPath(path,p);restore()
    restoreToCount(cut)
}

/** Fixed body-mounted index: an inset dark seat, chamfered metal, and a filled pointing wedge. */
internal fun Canvas.drawBodyIndex(cx: Float, cy: Float, diameter: Float, angle: Float, accent: Int, enabled: Boolean) {
    val saved=save();rotate(angle+90f,cx,cy)
    val w=diameter
    val body=Path().apply {
        moveTo(cx,cy-w*.414f)
        lineTo(cx-w*.034f,cy-w*.495f)
        lineTo(cx-w*.029f,cy-w*.509f)
        lineTo(cx+w*.029f,cy-w*.509f)
        lineTo(cx+w*.034f,cy-w*.495f)
        close()
    }
    val p=Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha=if(enabled)255 else 160 }
    p.color=0xff030403.toInt();p.style=Paint.Style.STROKE;p.strokeWidth=w*.011f
    save();translate(w*.003f,w*.004f);drawPath(body,p);restore()
    p.style=Paint.Style.FILL
    p.shader=LinearGradient(cx-w*.032f,cy-w*.50f,cx+w*.032f,cy-w*.43f,
        intArrayOf(0xfffcf6df.toInt(),0xffb3b3a5.toInt(),0xff55594d.toInt()),null,Shader.TileMode.CLAMP)
    drawPath(body,p);p.shader=null
    val face=Path().apply { moveTo(cx,cy-w*.426f);lineTo(cx-w*.023f,cy-w*.495f)
        lineTo(cx+w*.023f,cy-w*.495f);close() }
    p.color=accent;drawPath(face,p)
    p.style=Paint.Style.STROKE;p.strokeWidth=(w*.004f).coerceAtLeast(.5f);p.color=0xfff8f2d9.toInt();p.alpha=if(enabled)210 else 110
    drawLine(cx-w*.029f,cy-w*.496f,cx,cy-w*.419f,p)
    p.color=0xff22251d.toInt();p.alpha=if(enabled)230 else 130
    drawLine(cx+w*.030f,cy-w*.496f,cx,cy-w*.419f,p)
    restoreToCount(saved)
}
