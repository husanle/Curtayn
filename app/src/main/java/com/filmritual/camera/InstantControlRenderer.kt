package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader

/** Draw moving parts as circles, without rotating the rectangular panel around them. */
internal class InstantControlRenderer(private val source: Bitmap) {
    private val texture = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val surface = Matrix()
    private val moving = Matrix()

    fun draw(canvas: Canvas, width: Float, height: Float, layout: InstantControlLayout,
        angle: Float, depression: Float, exposure: Pair<ControlCircle, Float>? = null) {
        if (width <= 0 || height <= 0) return
        val factor = maxOf(width / source.width, height / source.height)
        surface.setScale(factor, factor)
        surface.postTranslate((width - source.width * factor) / 2, (height - source.height * factor) / 2)
        // Arrange this unlettered control surface with the shutter on the user's right.
        surface.postScale(-1f, 1f, width / 2, height / 2)
        paint.shader = null
        canvas.drawBitmap(source, surface, paint)
        fun movingPart(zone: ControlCircle, rotate: Boolean) {
            val x = width * zone.x; val y = height * zone.y
            // A cropped lens ring is not a complete texture. Only turn its fully visible core,
            // so sampling never crosses a panel edge and reveals a rotating rectangular seam.
            val radius = (minOf(height * zone.diameter / 2, x, width - x, y, height - y) - .75f).coerceAtLeast(0f)
            if (radius <= 0) return
            moving.set(surface)
            if (rotate) moving.postRotate(angle % 360f, x, y)
            else moving.postScale(depression, depression, x, y)
            texture.setLocalMatrix(moving)
            paint.shader = texture
            canvas.drawCircle(x, y, radius, paint)
        }
        if (angle % 360f != 0f) movingPart(layout.dial, true)
        if (depression < 1f) movingPart(layout.shutter, false)
        exposure?.let { (zone, rotation) ->
            if (rotation % 360f != 0f) {
                val x=width*zone.x;val y=height*zone.y;val diameter=height*zone.diameter
                moving.set(surface);moving.postRotate(rotation,x,y);texture.setLocalMatrix(moving);paint.shader=texture
                val saved=canvas.save()
                val ring=android.graphics.Path().apply { fillType=android.graphics.Path.FillType.EVEN_ODD
                    addCircle(x,y,diameter*.445f,android.graphics.Path.Direction.CW)
                    addCircle(x,y,diameter*.31f,android.graphics.Path.Direction.CW) }
                canvas.clipPath(ring);canvas.drawCircle(x,y,diameter*.445f,paint);canvas.restoreToCount(saved)
            }
        }
        paint.shader = null
    }
}
