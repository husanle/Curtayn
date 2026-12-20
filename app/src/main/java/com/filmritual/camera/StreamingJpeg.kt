package com.filmritual.camera

import android.graphics.Bitmap
import java.io.Closeable
import java.io.File
import android.media.Image
import android.os.Build
import android.hardware.DataSpace
import java.nio.ByteBuffer

internal const val PHOTO_JPEG_QUALITY = 100

/** A bounded-memory scanline encoder. A partially written file is never published. */
internal class StreamingJpeg(file: File, width: Int, height: Int, quality: Int = PHOTO_JPEG_QUALITY) : Closeable {
    private var handle = nativeOpen(file.absolutePath, width, height, quality).also { check(it != 0L) { "无法创建照片编码器" } }
    fun write(bitmap: Bitmap, rows: Int = bitmap.height) { check(handle != 0L && nativeWrite(handle, bitmap, rows)) { "照片逐行编码失败" } }
    fun finish() { val id = handle; handle = 0; check(id != 0L && nativeClose(id, true)) { "照片编码未完成" } }
    override fun close() { val id = handle; handle = 0; if (id != 0L) nativeClose(id, false) }
    private external fun nativeOpen(path: String, width: Int, height: Int, quality: Int): Long
    private external fun nativeWrite(handle: Long, bitmap: Bitmap, rows: Int): Boolean
    private external fun nativeClose(handle: Long, finish: Boolean): Boolean
    private external fun nativeYuvBand(bitmap: Bitmap,top: Int,rows: Int,y: ByteBuffer,u: ByteBuffer,v: ByteBuffer,
        yRow: Int,yPixel: Int,uRow: Int,uPixel: Int,vRow: Int,vPixel: Int,full: Boolean,bt709: Boolean): Boolean
    companion object {
        init { System.loadLibrary("curtayn_photo") }
        fun encodeYuv(image: Image,file: File) {
            check(image.format==android.graphics.ImageFormat.YUV_420_888 && image.planes.size==3)
            check(image.cropRect==android.graphics.Rect(0,0,image.width,image.height)) { "最高像素 YUV 被系统裁切" }
            val planes=image.planes
            val dataSpace=if(Build.VERSION.SDK_INT>=33)image.dataSpace else 0
            // Android dataspace encodes standard in bits 16..21 and range in bits 27..29.
            val standard=dataSpace and (63 shl 16)
            check(standard in setOf(0,1 shl 16,2 shl 16,3 shl 16,4 shl 16,5 shl 16)) { "高像素 YUV 的色彩空间尚未适配" }
            val full=Build.VERSION.SDK_INT>=33 && (dataSpace and (7 shl 27))==DataSpace.RANGE_FULL
            val bt709=Build.VERSION.SDK_INT>=33 && standard==DataSpace.STANDARD_BT709
            val band=Bitmap.createBitmap(image.width,minOf(64,image.height),Bitmap.Config.ARGB_8888)
            try {
                StreamingJpeg(file,image.width,image.height).use { writer ->
                    for(top in 0 until image.height step band.height) {
                        val rows=minOf(band.height,image.height-top)
                        check(writer.nativeYuvBand(band,top,rows,planes[0].buffer.slice(),planes[1].buffer.slice(),planes[2].buffer.slice(),
                            planes[0].rowStride,planes[0].pixelStride,planes[1].rowStride,planes[1].pixelStride,planes[2].rowStride,planes[2].pixelStride,full,bt709)) { "无法读取全尺寸 YUV" }
                        writer.write(band,rows)
                    }
                    writer.finish()
                }
            }finally{band.recycle()}
        }
    }
}

internal data class EncodedPhoto(val file: File, val width: Int, val height: Int)
