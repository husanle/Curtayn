package com.filmritual.camera

import android.graphics.Canvas

/** The same no-stretch placement is used for every decoded JPEG tile and native rendering tests. */
internal fun Canvas.beginPhotoPlacement(orientation: PhotoOrientation, instant: InstantPrintLayout?, left: Int, top: Int): Int {
    val saved = save()
    if (instant != null) clipRect(left, top, left + instant.photoWidth, top + instant.photoHeight)
    translate((orientation.shiftX + left - (instant?.cropLeft ?: 0)).toFloat(),
        (orientation.shiftY + top - (instant?.cropTop ?: 0)).toFloat())
    rotate(orientation.rotation.toFloat())
    return saved
}
