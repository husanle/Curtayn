package com.filmritual.camera

import android.util.Size
import kotlin.math.hypot

internal data class CameraRoute(val path: CameraPath, val logicalZoom: Boolean = false)

internal enum class LensCaptureProfile(val maximumPixels: Long?, val highResolution: Boolean) {
    FULL(null, true), COMPATIBLE(12_500_000L, false), MINIMAL(4_000_000L, false);
    fun reduced(): LensCaptureProfile? = when (this) { FULL -> COMPATIBLE; COMPATIBLE -> MINIMAL; MINIMAL -> null }
}

internal fun initialLensProfile(auxiliary: Boolean, recovering: Boolean): LensCaptureProfile =
    if (auxiliary || recovering) LensCaptureProfile.COMPATIBLE else LensCaptureProfile.FULL

internal fun compatibleStillSizes(offered: List<Size>, physical: Set<Size>?, profile: LensCaptureProfile): List<Size> =
    offered.filter { it.width > 0 && it.height > 0 && (physical == null || it in physical) &&
        (profile.maximumPixels == null || it.width.toLong() * it.height <= profile.maximumPixels) }
        .sortedByDescending { it.width.toLong() * it.height }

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
