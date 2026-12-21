package com.filmritual.camera

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun publishPhoto(context: Context, photo: EncodedPhoto, original: ExifInterface?, equivalent: Double?, path: CameraPath?, look: FilmRender): SavedFrame {
    val name = (if (path == null) "LUT_" else "Film_") + SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date()) + ".jpg"
    val temp = photo.file
    val resolver = context.contentResolver
    var pending: Uri? = null
    try {
        val exif = ExifInterface(temp)
        val tags = listOf(ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED, ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_FOCAL_LENGTH, ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, ExifInterface.TAG_EXPOSURE_BIAS_VALUE)
        for (tag in tags) original?.getAttribute(tag)?.let { exif.setAttribute(tag, it) }
        PhotoIdentity.load(context).write(exif, original, imported = path == null)
        exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
        val appName = context.getString(R.string.app_name)
        exif.setAttribute(ExifInterface.TAG_SOFTWARE, appName)
        exif.setAttribute(ExifInterface.TAG_USER_COMMENT, appName + ": " + look.film.brand + " " +
            look.film.label + " / LUT strength " + look.strength + " / added grain " + look.grainAmount + " / grain reference ISO " + look.iso)
        if (equivalent != null && equivalent.isFinite() && equivalent>0 && path != null) {
            exif.setAttribute(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, kotlin.math.round(equivalent).toInt().toString())
            if (original?.getAttribute(ExifInterface.TAG_FOCAL_LENGTH) == null && path.focal.isFinite() && path.focal > 0)
                exif.setAttribute(ExifInterface.TAG_FOCAL_LENGTH, (path.focal * 1000).toInt().toString() + "/1000")
        }
        exif.setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION, photo.width.toString())
        exif.setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION, photo.height.toString())
        exif.saveAttributes()
        // Check the final JPEG itself before exposing it in MediaStore.
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(temp.path, bounds)
        check(bounds.outWidth == photo.width && bounds.outHeight == photo.height) { "JPEG dimensions mismatch" }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, curtaynPhotoDirectory(context))
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        pending = uri
        checkNotNull(resolver.openOutputStream(uri)).use { output -> temp.inputStream().use { it.copyTo(output, 256 * 1024) } }
        check(resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null) == 1)
        pending = null
        return SavedFrame(uri, photo.width, photo.height)
    } finally {
        pending?.let { runCatching { resolver.delete(it, null, null) } }
        temp.delete()
    }
}
