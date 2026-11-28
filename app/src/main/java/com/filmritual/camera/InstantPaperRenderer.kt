package com.filmritual.camera

import android.graphics.*
import kotlin.random.Random

/** Subtle resin-paper microtexture, lighting and recessed emulsion edge, shared by both outputs. */
internal object InstantPaperRenderer {
    private val texture by lazy {
        val random = Random(60421)
        val pixels = IntArray(128 * 128) { val n = random.nextInt(-3, 4); Color.rgb(246 + n, 244 + n, 237 + n) }
        Bitmap.createBitmap(pixels, 128, 128, Bitmap.Config.ARGB_8888)
    }
    fun draw(canvas: Canvas, frame: InstantPaperFrame) {
        val short = minOf(frame.width, frame.height)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val shader = BitmapShader(texture, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        shader.setLocalMatrix(Matrix().apply { setScale((short / 1200f).coerceAtLeast(.3f), (short / 1200f).coerceAtLeast(.3f)) })
        paint.shader = shader
        canvas.drawRect(0f, 0f, frame.width, frame.height, paint)
        paint.shader = LinearGradient(0f, 0f, frame.width, frame.height,
            intArrayOf(Color.argb(15, 255, 255, 255), Color.TRANSPARENT, Color.argb(9, 133, 117, 88)), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, frame.width, frame.height, paint)
        paint.shader = null
        val edge = (short * .0012f).coerceAtLeast(.5f)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = edge
        paint.color = Color.argb(65, 255, 255, 250)
        canvas.drawRect(edge, edge, frame.width - edge, frame.height - edge, paint)
        paint.color = Color.argb(38, 84, 72, 54)
        val image = RectF(frame.left - edge, frame.top - edge, frame.left + frame.photoWidth + edge, frame.top + frame.photoHeight + edge)
        canvas.drawRect(image, paint)
        paint.color = Color.argb(70, 255, 255, 250); paint.strokeWidth = edge * .6f
        canvas.drawLine(image.left, image.bottom + edge, image.right, image.bottom + edge, paint)
    }
}
