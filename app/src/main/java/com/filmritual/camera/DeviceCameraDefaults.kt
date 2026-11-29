package com.filmritual.camera

import android.content.SharedPreferences
import java.util.Locale

/** X300 Ultra needs logical switching according to a user device test.
 * Chinese model IDs: https://www.vivo.com.cn/vivo/param/x300ultra
 * Saved explicit choices always take precedence, including a saved false value.
 */
internal fun loadCompatibleLensSwitching(preferences: SharedPreferences, manufacturer: String,
    brand: String, model: String, packageName: String): Boolean {
    val normalizedModel = model.filterNot { it.isWhitespace() || it == '-' || it == '_' }
        .lowercase(Locale.ROOT).removePrefix("vivo")
    val vivo = manufacturer.trim().equals("vivo", true) || brand.trim().equals("vivo", true)
    val x300Ultra = vivo && normalizedModel in setOf("v2547a", "v2547da", "x300ultra", "x300u")
    val preferred = packageName != "org.codeaurora.snapcam" &&
        (manufacturer.trim().equals("Xiaomi", true) || x300Ultra)
    return preferences.getBoolean("compatibleZoom", preferred)
}
