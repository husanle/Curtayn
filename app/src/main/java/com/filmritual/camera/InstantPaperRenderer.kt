package com.filmritual.camera

import android.graphics.*
import android.content.res.AssetManager

enum class PrintStock(val title: String, val dark: Boolean) {
    PEARL("珠光白", false), BLACK("哑光黑", true), IVORY("暖象牙", false), STONE("银石灰", true)
}

/** Paper and printed border for saved photos and paper swatches, never the live viewfinder. */
internal object InstantPaperRenderer {
    @Volatile private var tiles: List<Bitmap> = emptyList()

    /** Called on a worker before the cameras become available. One material atlas, no per-band decoding. */
    @Synchronized fun load(assets: AssetManager) {
        if (tiles.isNotEmpty()) return
        val atlas = assets.open("materials/instant-papers.png").use { checkNotNull(BitmapFactory.decodeStream(it)) }
        try {
            val w = atlas.width / 2
            val h = atlas.height / 2
            tiles = List(4) { i -> Bitmap.createBitmap(atlas, (i % 2) * w + 9, (i / 2) * h + 9, w - 18, h - 18) }
        } finally { atlas.recycle() }
    }

    fun texture(stock: PrintStock) = tiles.getOrNull(stock.ordinal)

    fun draw(canvas: Canvas, frame: InstantPaperFrame, format: InstantFormat = InstantFormat.POLAROID, rotation: Int = 0, stock: PrintStock = PrintStock.PEARL) {
        val turn = FilmImprintTransform(frame.width, frame.height, rotation)
        val saved = canvas.save()
        try {
            canvas.translate(turn.shiftX, turn.shiftY)
            canvas.rotate(rotation.toFloat())
            val original = if (rotation == 0) frame else format.frame(turn.filmWidth / format.sheetWidth)
            drawPaper(canvas, original, stock)
            drawBorderPrint(canvas, original, format, stock)
        } finally { canvas.restoreToCount(saved) }
    }
    private fun drawPaper(canvas: Canvas, frame: InstantPaperFrame, stock: PrintStock) {
        val short = minOf(frame.width, frame.height)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val material = texture(stock)
        val tint = when (stock) {
            PrintStock.PEARL -> Color.rgb(250, 249, 246)
            PrintStock.BLACK -> Color.rgb(26, 26, 28)
            PrintStock.IVORY -> Color.rgb(249, 235, 208)
            PrintStock.STONE -> Color.rgb(102, 102, 107)
        }
        // Exclude the image aperture so large prints only shade their margins.
        val layer = canvas.save()
        val x = frame.left + frame.photoWidth
        val y = frame.top + frame.photoHeight
        if (frame.photoWidth > 4f && frame.photoHeight > 4f)
            canvas.clipOutRect(frame.left + 2f, frame.top + 2f, x - 2f, y - 2f)
        if (material != null) {
            val scale = if (stock == PrintStock.STONE)
                maxOf(frame.width / material.width, frame.height / material.height)
            else short / 1220f
            paint.shader = BitmapShader(material, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply {
                setLocalMatrix(Matrix().apply { setScale(scale, scale) })
            }
            canvas.drawRect(0f, 0f, frame.width, frame.height, paint)
            paint.shader = null
        }
        paint.color = tint
        paint.alpha = if (material == null) 255 else if (stock.dark) 74 else 36
        canvas.drawRect(0f, 0f, frame.width, frame.height, paint)
        paint.alpha = 255
        paint.shader = LinearGradient(0f, 0f, frame.width, frame.height,
            intArrayOf(Color.argb(15, 255, 255, 255), Color.TRANSPARENT, Color.argb(9, 133, 117, 88)), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, frame.width, frame.height, paint)
        // A pressed seal around the aperture and a shallow ridge above the chemistry pod.
        val seam = short * .0045f
        paint.shader = LinearGradient(0f, y, 0f, y + seam * 2.4f,
            intArrayOf(0x41000000, 0x19ffffff, Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        canvas.drawRect(frame.left, y, x, y + seam * 2.4f, paint)
        val pod = y + (frame.height - y) * .17f
        paint.shader = LinearGradient(0f, pod - seam, 0f, pod + seam,
            intArrayOf(Color.TRANSPARENT, 0x19ffffff, 0x10000000, Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        canvas.drawRect(seam, pod - seam, frame.width - seam, pod + seam, paint)
        paint.shader = null
        canvas.restoreToCount(layer)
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

    private fun drawBorderPrint(canvas: Canvas, frame: InstantPaperFrame, format: InstantFormat, stock: PrintStock) {
        val start = frame.top + frame.photoHeight
        val band = frame.height - start
        if (band <= 0) return
        val inset = frame.width * .075f
        val right = frame.width - inset
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (stock.dark) Color.argb(125, 225, 222, 209) else Color.argb(104, 92, 89, 75)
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
        paint.color = if (stock.dark) Color.argb(216, 248, 243, 228) else Color.argb(160, 86, 86, 75)
        val label = when (format) {
            InstantFormat.MINI -> "INSTANT / MINI"
            InstantFormat.SQUARE -> "INSTANT / SQUARE"
            InstantFormat.WIDE -> "INSTANT / WIDE"
            InstantFormat.POLAROID -> "INSTANT / 600 · SX-70"
        }
        canvas.drawText("CURTAYN", inset + (palette.size + 1) * stripeWidth, start + band * .69f, paint)
        paint.textSize *= .72f
        paint.color = if (stock.dark) Color.argb(190, 248, 243, 228) else Color.argb(144, 96, 94, 79)
        canvas.drawText(label, right - paint.measureText(label), start + band * .70f, paint)
    }
}
