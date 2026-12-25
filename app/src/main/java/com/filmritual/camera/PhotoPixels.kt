package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Rect
import androidx.exifinterface.media.ExifInterface
import java.io.Closeable
import java.io.File
import kotlin.math.roundToInt

// Fewer region decodes and synchronous GPU readbacks, capped at 16 MiB per output band.
internal fun outputBandRows(width: Int, height: Int): Int =
    minOf(1024, height, (4 * 1024 * 1024 / width).coerceAtLeast(1))

internal class PhotoPixels private constructor(
    private val regions: BitmapRegionDecoder?,
    private val bitmap: Bitmap?,
    val transform: PhotoTransform,
    private val ownsBitmap: Boolean = true
) : Closeable {
    constructor(regions: BitmapRegionDecoder, transform: PhotoTransform) : this(regions, null, transform)
    val width = regions?.width ?: checkNotNull(bitmap).width
    val height = regions?.height ?: checkNotNull(bitmap).height

    fun decodeRegion(rect: Rect, options: BitmapFactory.Options): Bitmap {
        val part = regions?.decodeRegion(rect, options)
        if (part != null && !part.hasAlpha() && part.config == Bitmap.Config.ARGB_8888) return part
        // Flatten transparent PNG/WebP over paper before applying the LUT.
        val source = part ?: checkNotNull(bitmap)
        try {
            val tile = Bitmap.createBitmap(rect.width(), rect.height(), Bitmap.Config.ARGB_8888)
            tile.eraseColor(Color.WHITE)
            Canvas(tile).drawBitmap(source, if (part == null) rect else null, Rect(0, 0, tile.width, tile.height), null)
            return tile
        } finally { part?.recycle() }
    }

    override fun close() { regions?.recycle(); if (ownsBitmap) bitmap?.recycle() }

    fun thumbnail(): PhotoPixels {
        val source = checkNotNull(bitmap)
        val scale = 256f / maxOf(width, height)
        if (scale >= 1f) return borrowed()
        val small = Bitmap.createScaledBitmap(source, (width * scale).roundToInt().coerceAtLeast(1),
            (height * scale).roundToInt().coerceAtLeast(1), true)
        return PhotoPixels(null, small, transform)
    }

    fun borrowed() = PhotoPixels(null, checkNotNull(bitmap), transform, ownsBitmap = false)

    companion object {
        fun movieFrame(frame: Bitmap) = PhotoPixels(null, frame, PhotoTransform(), ownsBitmap = false)
        @Suppress("DEPRECATION")
        fun open(file: File, original: ExifInterface?, preview: Boolean): PhotoPixels {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            val pixels = bounds.outWidth.toLong() * bounds.outHeight
            val budget = minOf(24_000_000L, Runtime.getRuntime().maxMemory() / 16)
            if (!preview && (bounds.outMimeType == "image/jpeg" || pixels > budget)) {
                val decoder = runCatching { BitmapRegionDecoder.newInstance(file.path, false) }.getOrNull()
                if (decoder != null) return PhotoPixels(decoder, PhotoTransform.from(0,
                    original?.getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)))
            }
            // ImageDecoder applies EXIF and container orientation itself, including HEIF.
            val image = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                if (preview) {
                    val scale = minOf(1f, 1152f / maxOf(w, h))
                    decoder.setTargetSize((w * scale).roundToInt().coerceAtLeast(1), (h * scale).roundToInt().coerceAtLeast(1))
                } else require(w.toLong() * h <= budget) { "Image exceeds the device decoder budget" }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            }
            return PhotoPixels(null, image, PhotoTransform())
        }
    }
}
