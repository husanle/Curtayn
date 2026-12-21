package com.filmritual.camera

import android.content.Context
import android.os.Build
import androidx.exifinterface.media.ExifInterface

/** Camera labels for metadata readers only. Never used for camera selection or diagnostics. */
internal data class PhotoIdentity(val make: String = "", val model: String = "", val imports: Boolean = false) {
    val valid get() = listOf(make, model).all { it.length <= 64 && it.all { c -> c in ' '..'~' } }
    val custom get() = make.isNotBlank() || model.isNotBlank()

    fun save(context: Context) {
        require(valid)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("make", make.trim()).putString("model", model.trim())
            .putBoolean("imports", imports && custom).apply()
    }

    fun write(exif: ExifInterface, original: ExifInterface?, imported: Boolean) {
        fun field(tag: String, overrideValue: String, device: String) {
            val value = overrideValue.trim().takeIf { valid && (!imported || imports) && it.isNotBlank() }
                ?: original?.getAttribute(tag)?.takeIf { it.isNotBlank() }
                ?: device.takeIf { !imported && it.isNotBlank() && it != Build.UNKNOWN }
            if (value != null) exif.setAttribute(tag, value)
        }
        field(ExifInterface.TAG_MAKE, make, Build.MANUFACTURER)
        field(ExifInterface.TAG_MODEL, model, Build.MODEL)
    }

    companion object {
        private const val PREFS = "photo-identity"
        fun load(context: Context): PhotoIdentity = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).let {
            PhotoIdentity(it.getString("make", "").orEmpty(), it.getString("model", "").orEmpty(), it.getBoolean("imports", false))
        }
    }
}
