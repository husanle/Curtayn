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
import kotlin.math.roundToInt

internal data class FilmStripLayout(val photoWidth: Int, val photoHeight: Int, val movie: Boolean = false) {
    init { require(photoWidth > 0 && photoHeight > 0) }

    val portrait = photoHeight > photoWidth
    val along = maxOf(photoWidth, photoHeight)
    val across = minOf(photoWidth, photoHeight)
    // Eight pitches in a normal 135 still. On slimmer video rails, keep the same spacing
    // relative to the holes rather than stretching eight holes over the whole movie.
    val mm = minOf(along / 38f, across / (if (movie) 44f else 24f))
    val count = (along / (4.75f * mm)).roundToInt().coerceIn(8, 64)
    val pitch = along.toFloat() / count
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

data class FilmEdge(val film: Film, val frame: Int, val requested: EdgeStyle = EdgeStyle.AUTO) {
    init { require(frame > 0) }

    internal val stock = film.rebate() ?: defaultRebate
    val style = if (requested == EdgeStyle.AUTO) stock.style() else requested
    val stockLine get() = stock.name
    val codeLine get() = stock.code
    val frameLine: String get() = frame.toString().padStart(2, '0')
}

internal fun filmEdgeFor(medium: RecordingMedium, enabled: Boolean, film: Film, frame: Int,
    style: EdgeStyle = EdgeStyle.AUTO) =
    if (enabled && medium == RecordingMedium.FILM) FilmEdge(film, frame, style) else null

// A small repeatable density field, anchored to strip coordinates across JPEG bands.
private val baseTexture by lazy {
    val rng = Random(135)
    val pixels = IntArray(191 * 157) {
        if (rng.nextBoolean()) Color.argb(rng.nextInt(14), 152, 136, 110)
        else Color.argb(rng.nextInt(45), 0, 0, 0)
    }
    Bitmap.createBitmap(pixels, 191, 157, Bitmap.Config.ARGB_8888)
}

internal data class RailPalette(val base: Int, val rim: Int, val ink: Int, val hole: Int = 0xff060505.toInt())

internal fun EdgeStyle.palette(): RailPalette = when (this) {
    EdgeStyle.AUTO -> error("Resolve AUTO against the film before drawing")
    EdgeStyle.KODAK -> RailPalette(0xff351910.toInt(), 0xff864524.toInt(), 0xffffb95b.toInt())
    EdgeStyle.FUJI -> RailPalette(0xff102720.toInt(), 0xff457362.toInt(), 0xffffd383.toInt())
    EdgeStyle.MONO -> RailPalette(0xff212121.toInt(), 0xff686868.toInt(), 0xffe2e2e2.toInt(), 0xff050505.toInt())
    EdgeStyle.SLIDE -> RailPalette(0xff100f16.toInt(), 0xff47434d.toInt(), 0xfff8dca8.toInt(), 0xfffff5da.toInt())
    EdgeStyle.CINEMA -> RailPalette(0xff25110f.toInt(), 0xffa74420.toInt(), 0xfffe814a.toInt())
}

// The film runs horizontally. BH has two flat registration edges and two bowed sides.
// Use the same silhouette on the style samples, the JPEG rails and the movie texture.
internal fun Canvas.perforation(x: Float, y: Float, u: Float, bh: Boolean, colors: RailPalette, p: Paint) {
    fun cut(extra: Float, color: Int) {
        p.color = color
        val dx = ((if (bh) .925f else .99f) + extra) * u
        val dy = (1.395f + extra) * u
        if (!bh) {
            val radius = (.51f + extra) * u
            drawRoundRect(x - dx, y - dy, x + dx, y + dy, radius, radius, p)
        } else {
            val shoulder = dy - .35f * u
            drawPath(Path().apply {
                moveTo(x - dx, y - shoulder)
                quadTo(x, y - 2f * dy + shoulder, x + dx, y - shoulder)
                lineTo(x + dx, y + shoulder)
                quadTo(x, y + 2f * dy - shoulder, x - dx, y + shoulder)
                close()
            }, p)
        }
    }
    cut(.085f, colors.rim)
    cut(.035f, colors.ink and 0xffffff or 0x54000000)
    cut(0f, colors.hole)
}

internal fun Canvas.drawFilmStrip(layout: FilmStripLayout, edge: FilmEdge) {
    val colors = edge.style.palette()
    val (base, rim, ink) = colors
    val cinema = edge.style == EdgeStyle.CINEMA
    val bh = cinema && edge.stock.code != "2383"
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
    for (bottom in listOf(false, true)) {
        val band = save()
        if (bottom) rotate(180f, w / 2, h / 2)
        if (!quickReject(0f, 0f, w, r)) {
            p.shader = LinearGradient(0f, 0f, 0f, r,
                intArrayOf(rim, base, base, rim, base), floatArrayOf(0f, .09f, .74f, .975f, 1f), Shader.TileMode.CLAMP)
            drawRect(0f, 0f, w, r, p)
            p.shader = null
            val y = 3.39f * u
            for (i in 0 until layout.count) {
                val x = layout.holeCenter(i)
                perforation(x, y, u, bh, colors, p)
                if (cinema && i % 4 == 0) {
                    p.color = ink
                    drawCircle(x + 1.9f * u, y, .21f * u, p)
                }
            }
            p.typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            p.textSize = 1.42f * u
            p.color = ink
            p.letterSpacing = .075f
            val label = if (bottom) edge.codeLine else edge.stockLine
            val last = layout.count - 1
            val maxLabel = layout.pitch * (last - 2.85f)
            p.textSize *= minOf(1f, maxLabel / p.measureText(label).coerceAtLeast(1f))
            val baseline = 1.50f * u
            drawText(label, x0 - .78f * u, baseline, p)
            val index = layout.holeCenter(last - 2)
            p.textSize = 1.68f * u
            drawText(edge.frameLine, index, 1.6f * u, p)
            val arrow = index - .45f * u
            drawPath(Path().apply {
                moveTo(arrow, .94f * u)
                lineTo(arrow - 1.35f * u, .4f * u)
                lineTo(arrow - 1.35f * u, 1.48f * u)
                close()
            }, p)
            val endLabel = if (cinema) edge.codeLine else edge.frameLine + "A"
            p.textSize = 1.26f * u
            p.textSize *= minOf(1f, 1.35f * layout.pitch / p.measureText(endLabel).coerceAtLeast(1f))
            drawText(endLabel, w - u - p.measureText(endLabel), baseline, p)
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
