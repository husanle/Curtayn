package com.filmritual.camera

import android.util.Size
import kotlin.math.hypot

internal data class CameraRoute(val path: CameraPath, val logicalZoom: Boolean = false)

/** Retry lighter previews while keeping the still image at the largest advertised size. */
internal enum class LensCaptureProfile(val previewSize: Size?, val previewMaximumPixels: Long?) {
    FULL(null, null), NORMAL_PREVIEW(Size(1280, 960), 2_100_000L), SMALL_PREVIEW(Size(640, 480), 500_000L);
    fun reduced(): LensCaptureProfile? = when (this) { FULL -> NORMAL_PREVIEW; NORMAL_PREVIEW -> SMALL_PREVIEW; SMALL_PREVIEW -> null }
}
internal fun initialLensProfile(auxiliary: Boolean, recovering: Boolean): LensCaptureProfile =
    if (auxiliary || recovering) LensCaptureProfile.NORMAL_PREVIEW else LensCaptureProfile.FULL

/** Never silently lower the JPEG resolution to make a preview combination work. */
internal fun compatibleStillSizes(offered: List<Size>, physical: Set<Size>?, @Suppress("UNUSED_PARAMETER") profile: LensCaptureProfile): List<Size> {
    val usable = offered.filter { it.width > 0 && it.height > 0 }
    val maximum = (physical ?: usable.toSet()).filter { it.width > 0 && it.height > 0 }
        .maxOfOrNull { it.width.toLong() * it.height } ?: return emptyList()
    return usable.filter { (physical == null || it in physical) && it.width.toLong() * it.height == maximum }
        .sortedByDescending { it.width }
}

/** An alternate connection method never adds another lens to the user's catalogue. */
internal fun cameraRoutes(native: List<CameraPath>, primary: CameraPath?, logicalAvailable: Boolean,
    preferLogical: Boolean): List<CameraRoute> {
    val direct = native.distinct().map { CameraRoute(it) }
    val logical = primary?.takeIf { logicalAvailable && it !in native }?.let { listOf(CameraRoute(it, true)) }.orEmpty()
    return if (preferLogical) logical + direct else direct + logical
}

/** Use the physical sensor's own geometry; never borrow the main sensor's field of view. */
internal fun cameraEquivalent(focal: Float?, sensorWidth: Float?, sensorHeight: Float?,
    fx: Float?, fy: Float?, activeWidth: Int?, activeHeight: Int?): Double? {
    fun positive(value: Float?) = value != null && value.isFinite() && value > 0
    if (positive(focal) && positive(sensorWidth) && positive(sensorHeight))
        return 43.2666 * focal!! / hypot(sensorWidth!!.toDouble(), sensorHeight!!.toDouble())
    if (positive(fx) && positive(fy) && activeWidth != null && activeHeight != null && activeWidth > 0 && activeHeight > 0)
        return 43.2666 / hypot(activeWidth / fx!!.toDouble(), activeHeight / fy!!.toDouble())
    return null
}

internal class MaximumResolutionException : IllegalStateException("Camera did not return the requested maximum JPEG resolution")
internal fun jpegMeetsMaximum(actual: Size, expected: Size?): Boolean =
    actual.width > 0 && actual.height > 0 && (expected == null ||
        (expected.width > 0 && expected.height > 0 && maxOf(actual.width,actual.height)>=maxOf(expected.width,expected.height) &&
            minOf(actual.width,actual.height)>=minOf(expected.width,expected.height)))
