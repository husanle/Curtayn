package com.filmritual.camera

import android.graphics.*
import kotlin.random.Random

/** Paper and printed border for saved photos and paper swatches, never the live viewfinder. */
internal object InstantPaperRenderer {
    private val texture by lazy {
        val random = Random(60421)
        val pixels = IntArray(128 * 128) { val n = random.nextInt(-4, 5); Color.rgb(245 + n, 243 + n, 236 + n) }
        Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).also { bitmap ->
            bitmap.setPixels(pixels, 0, 128, 0, 0, 128, 128)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = .55f; strokeCap = Paint.Cap.ROUND }
            repeat(110) {
                val x = random.nextFloat() * 128; val y = random.nextFloat() * 128
                paint.color = if (it % 2 == 0) Color.argb(10, 255, 254, 246) else Color.argb(7, 123, 111, 88)
                canvas.drawLine(x, y, x + 3 + random.nextFloat() * 12, y + random.nextFloat() * 3, paint)
            }
        }
    }
    fun draw(canvas: Canvas, frame: InstantPaperFrame, format: InstantFormat = InstantFormat.POLAROID, rotation: Int = 0) {
        val turn = FilmImprintTransform(frame.width, frame.height, rotation)
        val saved = canvas.save()
        try {
            canvas.translate(turn.shiftX, turn.shiftY)
            canvas.rotate(rotation.toFloat())
            val original = if (rotation == 0) frame else format.frame(turn.filmWidth / format.sheetWidth)
            drawPaper(canvas, original)
            drawBorderPrint(canvas, original, format)
        } finally { canvas.restoreToCount(saved) }
    }
    private fun drawPaper(canvas: Canvas, frame: InstantPaperFrame) {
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

    private fun drawBorderPrint(canvas: Canvas, frame: InstantPaperFrame, format: InstantFormat) {
        val start = frame.top + frame.photoHeight
        val band = frame.height - start
        if (band <= 0) return
        val inset = frame.width * .075f
        val right = frame.width - inset
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(104, 92, 89, 75)
            strokeWidth = (frame.width * .001f).coerceAtLeast(.4f)
        }
        val lineY = start + band * .34f
        canvas.drawLine(inset, lineY, right, lineY, paint)
        paint.color = Color.argb(45, 115, 109, 88)
        canvas.drawLine(inset, lineY + band * .032f, right, lineY + band * .032f, paint)
        val palette = if (format == InstantFormat.POLAROID)
            intArrayOf(0xffb84f42.toInt(), 0xffc38149.toInt(), 0xffc3ad62.toInt(), 0xff72947b.toInt(), 0xff698d9a.toInt())
            else intArrayOf(0xff647c69.toInt(), 0xff8a9b77.toInt(), 0xffbaa774.toInt())
        val stripeWidth = frame.width * .014f
        val stripeTop = start + band * .52f
        palette.forEachIndexed { n, color ->
            paint.color = color; paint.alpha = 158
            canvas.drawRect(inset + n * stripeWidth, stripeTop, inset + (n + 1) * stripeWidth - stripeWidth * .12f,
                stripeTop + band * .20f, paint)
        }
        paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        paint.textSize = minOf(frame.width * .024f, band * .14f)
        paint.color = Color.argb(139, 86, 86, 75)
        val label = when (format) {
            InstantFormat.MINI -> "INSTANT / MINI"
            InstantFormat.SQUARE -> "INSTANT / SQUARE"
            InstantFormat.WIDE -> "INSTANT / WIDE"
            InstantFormat.POLAROID -> "INSTANT / 600 · SX-70"
        }
        canvas.drawText("CURTAYN", inset + (palette.size + 1) * stripeWidth, start + band * .69f, paint)
        paint.textSize *= .72f
        paint.color = Color.argb(111, 96, 94, 79)
        canvas.drawText(label, right - paint.measureText(label), start + band * .70f, paint)
    }
}
