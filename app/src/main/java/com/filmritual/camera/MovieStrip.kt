package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import kotlin.math.roundToInt

// Only values that affect the static plate belong here. Grain and strength change independently.
internal data class PlateKey(val frame: FrameType, val stock: String, val style: EdgeStyle,
    val format: InstantFormat, val paper: PrintStock, val aspect: Int)

internal fun FilmRender.plateKey(aspect: Float) = PlateKey(movieFrame, film.key, edgeStyle,
    instantFormat, printStock, (aspect * 1000).roundToInt())

/** Overlay in display coordinates. Neither plate changes the encoder size or stretches the image. */
internal fun movieStrip(look: FilmRender, aspect: Float): Bitmap {
    require(aspect.isFinite() && aspect > 0f && look.hasMovieBorder)
    val ratio = maxOf(aspect, 1f / aspect).coerceIn(1f, 4f)
    val clear = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
    if (look.movieFrame == FrameType.INSTANT) {
        val short = (1650 / ratio).roundToInt()
        val w = if (aspect >= 1f) 1650 else short
        val h = if (aspect >= 1f) short else 1650
        val format = look.instantFormat
        val unit = minOf(w / format.sheetWidth, h / format.sheetHeight)
        val x = (format.left * unit).roundToInt().toFloat()
        val y = (format.top * unit).roundToInt().toFloat()
        val bottom = ((format.sheetHeight - format.imageHeight - format.top) * unit).roundToInt()
        val paper = InstantPaperFrame(w.toFloat(), h.toFloat(), x, y, w - 2f * x, h - bottom - y)
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
            val canvas = Canvas(it)
            InstantPaperRenderer.draw(canvas, paper, format, stock = look.printStock)
            canvas.drawRect(x, y, w - x, (h - bottom).toFloat(), clear)
        }
    }
    val short = (1650 / (ratio * 1.25f - 2f / 44f)).roundToInt()
    val layout = if (aspect >= 1f) FilmStripLayout(1650, short, movie = true)
        else FilmStripLayout(short, 1650, movie = true)
    val plate = Bitmap.createBitmap(layout.width, layout.height, Bitmap.Config.ARGB_8888)
    Canvas(plate).apply {
        drawFilmStrip(layout, FilmEdge(look.film, 1, look.edgeStyle))
        drawRect(layout.photoLeft.toFloat(), layout.photoTop.toFloat(),
            (layout.photoLeft + layout.photoWidth).toFloat(), (layout.photoTop + layout.photoHeight).toFloat(), clear)
    }
    return plate
}

internal fun Bitmap.withMovieStrip(look: FilmRender): Bitmap {
    val result = copy(Bitmap.Config.ARGB_8888, true)
    val strip = movieStrip(look, width.toFloat() / height)
    try {
        Canvas(result).drawBitmap(strip, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
    } finally { strip.recycle() }
    return result
}
