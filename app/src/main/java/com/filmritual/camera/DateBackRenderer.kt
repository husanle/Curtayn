package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.LruCache
import kotlin.math.ceil
import kotlin.math.roundToInt

/** A photographic 5×7 dot matrix, exposed through soft amber/red layers. */
internal object DateBackRenderer {
    private const val CELL = 28f
    private const val PADDING = 8f
    private const val SIZE_SCALE = 1.35f
    private data class Face(val width: Float, val advance: Float, val stroke: Float, val slant: Float,
        val height: Float, val tint: Int, val glow: Int, val softness: Float)
    private data class Layer(val bitmap: Bitmap, val dx: Int, val dy: Int, val color: Int, val alpha: Int)
    private data class Raster(val advance: Float, val layers: List<Layer>)
    private val cache = LruCache<String, Raster>(16)

    private fun face(style: ImprintStyle) = when (style) {
        ImprintStyle.CANON -> Face(.62f, .86f, .083f, .012f, .028f,
            Color.rgb(255, 174, 58), Color.rgb(231, 74, 19), .54f)
        ImprintStyle.FUJI -> Face(.64f, .86f, .075f, -.018f, .028f,
            Color.rgb(255, 185, 78), Color.rgb(238, 92, 25), .62f)
        ImprintStyle.LEICA -> Face(.60f, .84f, .072f, .015f, .027f,
            Color.rgb(255, 155, 62), Color.rgb(226, 62, 20), .60f)
        ImprintStyle.SOFT_DOT -> Face(.66f, .88f, .081f, .008f, .027f,
            Color.rgb(255, 223, 133), Color.rgb(245, 154, 61), .82f)
        else -> Face(.63f, .86f, .077f, 0f, .029f,
            Color.rgb(255, 168, 66), Color.rgb(234, 77, 20), .58f)
    }

    fun draw(canvas: Canvas, stamp: DateImprint, bounds: RectF, displayScale: Float) {
        val text = stamp.text
        if (text.isEmpty() || bounds.width() <= 0 || bounds.height() <= 0 || !displayScale.isFinite() || displayScale <= 0) return
        val brightness = normalizedImprintBrightness(stamp.brightness)
        if (brightness == 0f) return
        val face = face(stamp.style)
        val raster = raster(stamp.style, text, face)
        val shortSide = minOf(bounds.width(), bounds.height())
        val margin = shortSide * .045f
        val cap = minOf(shortSide * face.height * SIZE_SCALE * displayScale, (bounds.width() - margin * 2) * CELL / raster.advance)
        if (cap <= 0) return
        val scale = cap / CELL
        // Keep all blurred layers within the photo when a date is nudged toward an edge.
        val leftExtent = raster.layers.minOf { it.dx - PADDING } * scale
        val rightExtent = raster.layers.maxOf { it.dx - PADDING + it.bitmap.width } * scale
        val topExtent = raster.layers.minOf { it.dy - PADDING } * scale
        val bottomExtent = raster.layers.maxOf { it.dy - PADDING + it.bitmap.height } * scale
        val x = (bounds.right - margin - raster.advance * scale + shortSide * normalizedImprintOffset(stamp.offsetX))
            .coerceIn(bounds.left - leftExtent, maxOf(bounds.left - leftExtent, bounds.right - rightExtent))
        val y = (bounds.bottom - margin - cap + shortSide * normalizedImprintOffset(stamp.offsetY))
            .coerceIn(bounds.top - topExtent, maxOf(bounds.top - topExtent, bounds.bottom - bottomExtent))
        val saved = canvas.save()
        try {
            canvas.clipRect(bounds)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { blendMode = BlendMode.SCREEN }
            for (layer in raster.layers) {
                paint.color = layer.color
                paint.alpha = (layer.alpha * brightness).roundToInt().coerceIn(0, 255)
                val left = x + (layer.dx - PADDING) * scale
                val top = y + (layer.dy - PADDING) * scale
                canvas.drawBitmap(layer.bitmap, null,
                    RectF(left, top, left + layer.bitmap.width * scale, top + layer.bitmap.height * scale), paint)
            }
        } finally { canvas.restoreToCount(saved) }
    }

    private fun advance(char: Char, face: Face): Float = CELL * when (char) {
        ' ' -> .34f
        '\'' -> .24f
        '.', ':' -> .28f
        else -> face.advance
    }

    @Synchronized private fun raster(style: ImprintStyle, text: String, face: Face): Raster {
        val key = style.name + ":" + text
        cache.get(key)?.let { return it }
        val advance = text.sumOf { advance(it, face).toDouble() }.toFloat()
        val bitmap = Bitmap.createBitmap(ceil(advance + PADDING * 2).toInt(), (CELL + PADDING * 2 + 2).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            strokeWidth = CELL * face.stroke
            strokeCap = Paint.Cap.ROUND
            this.style = Paint.Style.FILL
        }
        var x = PADDING
        val w = CELL * face.width
        val h = CELL
        val glyphs = mapOf(
            '0' to "01110/10001/10011/10101/11001/10001/01110",
            '1' to "00100/01100/00100/00100/00100/00100/01110",
            '2' to "01110/10001/00001/00010/00100/01000/11111",
            '3' to "11110/00001/00001/01110/00001/00001/11110",
            '4' to "00010/00110/01010/10010/11111/00010/00010",
            '5' to "11111/10000/10000/11110/00001/00001/11110",
            '6' to "01110/10000/10000/11110/10001/10001/01110",
            '7' to "11111/00001/00010/00100/01000/01000/01000",
            '8' to "01110/10001/10001/01110/10001/10001/01110",
            '9' to "01110/10001/10001/01111/00001/00001/01110")
        text.forEachIndexed { index, char ->
            paint.alpha = 238 + ((text.hashCode() + index * 7) and 15)
            val y = PADDING + ((index % 3) - 1) * .10f
            val radius = CELL * face.stroke * .65f
            glyphs[char]?.split('/')?.forEachIndexed { row, dots ->
                dots.forEachIndexed { column, dot -> if (dot == '1') {
                    val dy = radius + row * (h - radius * 2) / 6
                    val dx = radius + column * (w - radius * 2) / 4
                    paint.alpha = 204 + ((text.hashCode() + index * 7 + row * 13 + column * 3) and 31)
                    canvas.drawCircle(x + dx + dy * face.slant, y + dy, radius, paint)
                } }
            }
            when (char) {
                '.' -> canvas.drawCircle(x + w * .25f, y + h - radius, radius, paint)
                ':' -> { canvas.drawCircle(x + w * .25f, y + h * .32f, radius, paint); canvas.drawCircle(x + w * .25f, y + h * .76f, radius, paint) }
                '\'' -> { canvas.drawCircle(x + w * .35f, y + radius, radius, paint); canvas.drawCircle(x + w * .27f, y + h * .16f, radius, paint) }
            }
            x += advance(char, face)
        }
        // Stable fine coverage variation, so the date neither flickers nor looks like a vector overlay.
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        for (i in pixels.indices) {
            val noise = ((i * 73856093) xor text.hashCode()).ushr(4) and 31
            val alpha = (Color.alpha(pixels[i]) * (.84f + noise * (.16f / 31))).roundToInt()
            pixels[i] = Color.argb(alpha, 255, 255, 255)
        }
        bitmap.setPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        fun spread(radius: Float, color: Int, alpha: Int): Layer {
            val offset = IntArray(2)
            val filter = Paint().apply { maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL) }
            return Layer(bitmap.extractAlpha(filter, offset), offset[0], offset[1], color, alpha)
        }
        val result = Raster(advance, if (style == ImprintStyle.SOFT_DOT) listOf(
            spread(5.2f, face.glow, 34), spread(2.05f, face.tint, 118), spread(face.softness, face.tint, 210),
            spread(.24f, Color.rgb(255, 233, 161), 65)) else listOf(
            spread(3.8f, face.glow, 38), spread(1.65f, face.tint, 96), spread(face.softness, face.tint, 212)))
        bitmap.recycle()
        cache.put(key, result)
        return result
    }
}
