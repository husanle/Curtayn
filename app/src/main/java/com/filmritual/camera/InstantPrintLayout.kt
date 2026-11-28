package com.filmritual.camera

import kotlin.math.roundToInt

/** Crop to the real aperture without stretching; turn the complete paper with the camera. */
data class InstantPrintLayout(val sourceWidth: Int, val sourceHeight: Int,
    val format: InstantFormat = InstantFormat.POLAROID, val rotation: Int = 0) {
    init { require(sourceWidth > 0 && sourceHeight > 0 && rotation in listOf(0, 90, 180, 270)) }
    private val native = format.frame(1f, rotation)
    private val aspect = native.photoWidth / native.photoHeight
    val photoWidth = if (sourceWidth.toFloat() / sourceHeight > aspect) (sourceHeight * aspect).roundToInt().coerceAtLeast(1) else sourceWidth
    val photoHeight = if (sourceWidth.toFloat() / sourceHeight > aspect) sourceHeight else (sourceWidth / aspect).roundToInt().coerceAtLeast(1)
    val cropLeft = (sourceWidth - photoWidth) / 2
    val cropTop = (sourceHeight - photoHeight) / 2
    private val scale = minOf(photoWidth / native.photoWidth, photoHeight / native.photoHeight)
    val frame = format.frame(scale, rotation)
    val photoLeft = frame.left.roundToInt()
    val photoTop = frame.top.roundToInt()
    val width = frame.width.roundToInt().coerceAtLeast(photoLeft + photoWidth)
    val height = frame.height.roundToInt().coerceAtLeast(photoTop + photoHeight)
    val margin get() = minOf(photoLeft, photoTop)
    val bottom get() = height - photoTop - photoHeight
}
