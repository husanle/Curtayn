package com.filmritual.camera

/** Adds paper around the original pixels; no second full-resolution bitmap or crop is needed. */
data class InstantPrintLayout(val photoWidth: Int, val photoHeight: Int) {
    init { require(photoWidth > 0 && photoHeight > 0) }
    val margin = maxOf(8, (minOf(photoWidth, photoHeight) * .04f).toInt())
    val bottom = maxOf(margin * 3, (minOf(photoWidth, photoHeight) * .15f).toInt())
    val photoLeft = margin
    val photoTop = margin
    val width = photoWidth + margin * 2
    val height = photoHeight + margin + bottom
}
