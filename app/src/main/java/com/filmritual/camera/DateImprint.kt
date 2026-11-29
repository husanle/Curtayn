package com.filmritual.camera

import android.graphics.Canvas
import android.graphics.RectF
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class ImprintStyle(val title: String) {
    OFF("关闭"), NIKON("尼康 · Nice Touch"), CANON("佳能 · Sure Shot"), FUJI("富士 · Zoom Date"), LEICA("Leica · Mini"), SOFT_DOT("柔光点阵 · 样片参考")
}

internal fun normalizedImprintBrightness(value: Float): Float = if (value.isFinite()) value.coerceIn(0f, 2f) else 1f
internal const val DEFAULT_IMPRINT_OFFSET = -.02f
internal fun normalizedImprintOffset(value: Float): Float = if (value.isFinite()) value.coerceIn(-.1f, .1f) else DEFAULT_IMPRINT_OFFSET

data class DateImprint(val style: ImprintStyle, val withTime: Boolean, val instant: Instant, val zone: ZoneId,
    val brightness: Float = 1f, val offsetX: Float = DEFAULT_IMPRINT_OFFSET, val offsetY: Float = DEFAULT_IMPRINT_OFFSET) {
    val text: String get() {
        val pattern = when (style) {
            ImprintStyle.NIKON -> "''yy MM dd"
            ImprintStyle.CANON -> "yy  MM  dd"
            ImprintStyle.FUJI -> "''yy MM dd"
            ImprintStyle.LEICA -> "dd M yy"
            ImprintStyle.SOFT_DOT -> "yy MM dd"
            ImprintStyle.OFF -> return ""
        } + if (withTime) "  HH:mm" else ""
        return DateTimeFormatter.ofPattern(pattern, Locale.US).withZone(zone).format(instant)
    }
}

internal data class FilmImprintTransform(val width: Float, val height: Float, val rotation: Int) {
    init { require(width > 0 && height > 0 && rotation in listOf(0, 90, 180, 270)) }
    val sideways get() = rotation == 90 || rotation == 270
    val filmWidth get() = if (sideways) height else width
    val filmHeight get() = if (sideways) width else height
    val shiftX get() = if (rotation == 90 || rotation == 180) width else 0f
    val shiftY get() = if (rotation == 180 || rotation == 270) height else 0f
}

internal fun Canvas.drawFilmDateImprint(stamp: DateImprint, photo: RectF, rotation: Int, displayScale: Float = 1f) {
    if (photo.width() <= 0 || photo.height() <= 0) return
    val layout = FilmImprintTransform(photo.width(), photo.height(), ((rotation % 360) + 360) % 360)
    val saved = save()
    try {
        translate(photo.left + layout.shiftX, photo.top + layout.shiftY)
        rotate(layout.rotation.toFloat())
        drawDateImprint(stamp, RectF(0f, 0f, layout.filmWidth, layout.filmHeight), displayScale)
    } finally { restoreToCount(saved) }
}

/** Shared optical date-back rendering for the viewfinder and saved image. */
internal fun Canvas.drawDateImprint(stamp: DateImprint, bounds: RectF, displayScale: Float = 1f) {
    DateBackRenderer.draw(this, stamp, bounds, displayScale)
}
