package com.filmritual.camera

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.SweepGradient

/** Assemble the stationary deck once on the asset loader thread. Coordinates are in the
 * 2172 × 724 artwork space. The film selector and release animate on top of this surface. */
internal fun InstantCamera.loadControlPanel(assets: AssetManager): Bitmap {
    fun decode(name: String) = assets.open(name).use { requireNotNull(BitmapFactory.decodeStream(it)) }
    val plate = decode(controlsArtwork)
    if (plateHeight == plate.height) return plate
    return try {
        val panel = Bitmap.createBitmap(plate.width, plateHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(panel)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val inset = (panel.height - plate.height) / 2
        val h = panel.height.toFloat()
        val w = panel.width.toFloat()
        // Carry the housing past both edges of the original contact sheet. The small
        // stepped lips leave space for the projecting dial without cutting into its rim.
        fun lip(top: Float, bottom: Float, vararg colors: Int) {
            paint.shader = LinearGradient(0f, top, 0f, bottom, colors, null, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, top, w, bottom, paint)
        }
        lip(0f, inset.toFloat(), 0xff161616.toInt(), 0xff444442.toInt(), 0xff262626.toInt(), 0xff0d0d0e.toInt())
        lip(h - inset, h, 0xff0e0e0f.toInt(), 0xff373737.toInt(), 0xff1a1a1b.toInt(), 0xff0b0b0b.toInt())
        paint.shader = null
        canvas.drawBitmap(plate, 0f, inset.toFloat(), paint)
        when (this) {
            InstantCamera.MINI90 -> {
                // Use the entire flash, release and lens of the full mount, but keep the
                // original leather and the small rectangular button between them.
                val button = decode("duo/instant-controls/mini90.png")
                try {
                    // One uniform leather panel keeps the grain consistent on both sides.
                    canvas.drawBitmap(button, Rect(672, 95, 1180, 638),
                        Rect(616, inset, 1293, inset + plate.height), paint)
                } finally { button.recycle() }
            }
            InstantCamera.WIDE300, InstantCamera.SQ6 -> {
                // The original rim runs off the top and bottom. Seat the central disc
                // in a complete circular bezel instead of magnifying the cropped edge.
                val silver = this == InstantCamera.SQ6
                val x = if (silver) 1618f else 1664f
                val y = h / 2
                val radius = if (silver) 375f else 382f
                paint.color = Color.argb(85, 0, 0, 0)
                for (i in 1..5) canvas.drawCircle(x, y + 6, radius + i * 2, paint)
                paint.color = Color.rgb(14, 14, 15)
                canvas.drawCircle(x, y, radius + 3, paint)
                val shades = if (silver) intArrayOf(91, 47, 134, 200, 104, 239, 135, 85, 91)
                    else intArrayOf(33, 17, 26, 19, 47, 60, 33, 27, 33)
                paint.shader = SweepGradient(x, y, shades.map { Color.rgb(it, it, it) }.toIntArray(), null)
                canvas.drawCircle(x, y, radius, paint)
                val face = if (silver) 350f else 358f
                val zoom = face / if (silver) 344f else 342f
                val srcY = if (silver) 373f else 368f
                paint.shader = BitmapShader(plate, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                    setLocalMatrix(Matrix().apply {
                        setScale(zoom, zoom)
                        postTranslate(x - zoom * x, y - zoom * srcY)
                    })
                }
                canvas.drawCircle(x, y, face, paint)
            }
            else -> Unit
        }
        panel
    } finally { plate.recycle() }
}
