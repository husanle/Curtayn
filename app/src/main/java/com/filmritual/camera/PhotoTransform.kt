package com.filmritual.camera

import android.graphics.Matrix
import android.graphics.RectF
import androidx.exifinterface.media.ExifInterface

/** Normalize JPEG orientation once. UI mirroring is deliberately separate from saved pixels. */
internal data class PhotoTransform(val rotation: Int = 0, val reflected: Boolean = false) {
    init { require(rotation in listOf(0, 90, 180, 270)) }
    fun matrix(width: Int, height: Int): Matrix = Matrix().apply {
        setRotate(rotation.toFloat())
        val bounds = RectF(0f, 0f, width.toFloat(), height.toFloat())
        mapRect(bounds); postTranslate(-bounds.left, -bounds.top)
        if (reflected) postScale(-1f, 1f, bounds.width()/2, bounds.height()/2)
    }
    companion object {
        fun from(captureRotation: Int, exifOrientation: Int?, normalIsUpright: Boolean = true): PhotoTransform = when (exifOrientation) {
            ExifInterface.ORIENTATION_NORMAL -> PhotoTransform(if (normalIsUpright) 0 else captureRotation)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> PhotoTransform(0, true)
            ExifInterface.ORIENTATION_ROTATE_180 -> PhotoTransform(180)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> PhotoTransform(180, true)
            ExifInterface.ORIENTATION_TRANSPOSE -> PhotoTransform(90, true)
            ExifInterface.ORIENTATION_ROTATE_90 -> PhotoTransform(90)
            ExifInterface.ORIENTATION_TRANSVERSE -> PhotoTransform(270, true)
            ExifInterface.ORIENTATION_ROTATE_270 -> PhotoTransform(270)
            else -> PhotoTransform(captureRotation)
        }
    }
}
