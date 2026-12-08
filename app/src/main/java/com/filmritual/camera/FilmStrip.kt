package com.filmritual.camera

import android.graphics.Canvas
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Path
import kotlin.random.Random
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import java.util.Locale
import kotlin.math.roundToInt

internal data class FilmStripLayout(val photoWidth: Int, val photoHeight: Int) {
    init { require(photoWidth > 0 && photoHeight > 0) }

    val portrait = photoHeight > photoWidth
    val along = maxOf(photoWidth, photoHeight)
    val across = minOf(photoWidth, photoHeight)
    // Eight pitches per still frame. Keep the hole proportions on square and panoramic crops.
    val pitch = along / 8f
    val mm = minOf(pitch / 4.75f, across / 24f)
    val rail = (mm * 5.5f).roundToInt().coerceAtLeast(1)
    val end = mm.roundToInt().coerceAtLeast(1)
    val stripLength = along + end * 2
    val stripWidth = across + rail * 2
    val width get() = if (portrait) stripWidth else stripLength
    val height get() = if (portrait) stripLength else stripWidth
    val photoLeft get() = if (portrait) rail else end
    val photoTop get() = if (portrait) end else rail

    fun holeCenter(index: Int) = end + (index + .5f) * pitch
}

data class FilmEdge(val film: Film, val frame: Int) {
    init { require(frame > 0) }

    val stockLine: String get() = (film.brand + " " + film.label).uppercase(Locale.ROOT)
    val codeLine: String get() {
        val process = when {
            film.key.startsWith("kodachrome-") -> "K-14"
            film.key == "kodacolor-x" -> "C-22"
            film.type == "彩色反转片" -> "E-6"
            film.type == "彩色负片" -> "C-41"
            film.monochrome -> "B&W"
            else -> null
        }
        return listOfNotNull("135", film.productCode, process).joinToString("  /  ")
    }
    val frameLine: String get() = frame.toString().padStart(2, '0')
}

internal fun filmEdgeFor(medium: RecordingMedium, enabled: Boolean, film: Film, frame: Int) =
    if (enabled && medium == RecordingMedium.FILM) FilmEdge(film, frame) else null

// A small repeatable density field, anchored to strip coordinates across JPEG bands.
private val baseTexture by lazy {
    val rng = Random(135)
    val pixels = IntArray(191 * 157) {
        if (rng.nextBoolean()) Color.argb(rng.nextInt(14), 152, 136, 110)
        else Color.argb(rng.nextInt(45), 0, 0, 0)
    }
    Bitmap.createBitmap(pixels, 191, 157, Bitmap.Config.ARGB_8888)
}

internal fun Canvas.drawFilmStrip(layout: FilmStripLayout, edge: FilmEdge) {
    val mono = edge.film.monochrome
    val slide = edge.film.type.contains("反转") || edge.film.key.startsWith("kodachrome")
    val fuji = edge.film.brand.contains("fuji", ignoreCase = true)
    val base = when {
        mono -> 0xff1a1a1a
        slide -> 0xff101011
        fuji -> 0xff14201c
        else -> 0xff221511
    }.toInt()
    val rim = when {
        mono -> 0xff363636
        slide -> 0xff26242a
        fuji -> 0xff314338
        else -> 0xff492619
    }.toInt()
    val ink = when {
        mono -> 0xffc4c4c4
        fuji -> 0xffe6c576
        else -> 0xffed9b47
    }.toInt()
    val u = layout.mm
    val r = layout.rail.toFloat()
    val h = layout.stripWidth.toFloat()
    val w = layout.stripLength.toFloat()
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val mark = save()
    if (layout.portrait) {
        translate(layout.width.toFloat(), 0f)
        rotate(90f)
    }
    drawColor(base)
    val grain = BitmapShader(baseTexture, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    val x0 = layout.holeCenter(0)
    val x7 = layout.holeCenter(7)
    for (bottom in listOf(false, true)) {
        val band = save()
        if (bottom) rotate(180f, w / 2, h / 2)
        if (!quickReject(0f, 0f, w, r)) {
            p.shader = LinearGradient(0f, 0f, 0f, r,
                intArrayOf(rim, base, base, rim, base), floatArrayOf(0f, .09f, .74f, .975f, 1f), Shader.TileMode.CLAMP)
            drawRect(0f, 0f, w, r, p)
            p.shader = null
            // KS perforations run 1.98 mm along the film and 2.79 mm across it.
            val y = 3.39f * u
            for (i in 0..7) {
                val x = layout.holeCenter(i)
                fun hole(extra: Float, color: Int) {
                    p.color = color
                    val dx = (.99f + extra) * u
                    val dy = (1.395f + extra) * u
                    val radius = (.51f + extra) * u
                    drawRoundRect(x - dx, y - dy, x + dx, y + dy, radius, radius, p)
                }
                hole(.075f, rim)
                hole(.032f, if (mono) 0xff515151.toInt() else 0xff65442c.toInt())
                hole(0f, if (slide) 0xfff6f1e4.toInt() else 0xff070606.toInt())
            }
            p.typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            p.textSize = 1.42f * u
            p.color = ink
            p.letterSpacing = .075f
            val label = if (bottom) edge.codeLine else edge.stockLine
            val maxLabel = layout.pitch * 4.15f
            p.textSize *= minOf(1f, maxLabel / p.measureText(label).coerceAtLeast(1f))
            val baseline = 1.50f * u
            drawText(label, x0 - .78f * u, baseline, p)
            val index = layout.holeCenter(5)
            p.textSize = 1.68f * u
            drawText(edge.frameLine, index, 1.6f * u, p)
            val arrow = index - .45f * u
            drawPath(Path().apply {
                moveTo(arrow, .94f * u)
                lineTo(arrow - 1.35f * u, .4f * u)
                lineTo(arrow - 1.35f * u, 1.48f * u)
                close()
            }, p)
            // Decorative stock marks only, not a machine-readable DX code.
            val seed = edge.film.key.hashCode()
            p.alpha = 185
            for (i in 0..29) {
                val x = x7 + (.95f - i * .193f) * u
                val tall = (seed ushr i) and 1 == 1
                drawRect(x, .38f * u, x + .112f * u, (if (tall) 1.56f else .99f) * u, p)
            }
            p.alpha = 255
            p.shader = grain
            drawRect(0f, 0f, w, r, p)
            p.shader = null
        }
        restoreToCount(band)
    }
    p.shader = grain
    drawRect(0f, r, layout.end.toFloat(), h - r, p)
    drawRect(w - layout.end, r, w, h - r, p)
    restoreToCount(mark)
}
