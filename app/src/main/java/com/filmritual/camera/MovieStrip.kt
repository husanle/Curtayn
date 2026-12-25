package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import kotlin.math.roundToInt

// Texture in display coordinates. Leave the picture untouched inside the gate.
// A slimmer rail keeps a tall movie at its original aspect ratio and encoded dimensions.
internal fun movieStrip(film: Film, aspect: Float): Bitmap {
    val wide = aspect >= 1f
    val ratio = (if (wide) aspect else 1f / aspect).coerceIn(1f, 4f)
    val short = (1650 / (ratio * 1.25f - .045f)).roundToInt()
    val layout = if (wide) FilmStripLayout(1650, short, movie = true)
        else FilmStripLayout(short, 1650, movie = true)
    val plate = Bitmap.createBitmap(layout.width, layout.height, Bitmap.Config.ARGB_8888)
    Canvas(plate).apply {
        drawFilmStrip(layout, FilmEdge(film, 1))
        drawRect(layout.photoLeft.toFloat(), layout.photoTop.toFloat(),
            (layout.photoLeft + layout.photoWidth).toFloat(), (layout.photoTop + layout.photoHeight).toFloat(),
            Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
    }
    return plate
}

internal fun Bitmap.withMovieStrip(film: Film): Bitmap {
    val result = copy(Bitmap.Config.ARGB_8888, true)
    val strip = movieStrip(film, width.toFloat() / height)
    try {
        Canvas(result).drawBitmap(strip, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
    } finally { strip.recycle() }
    return result
}
