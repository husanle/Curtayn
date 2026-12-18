package com.filmritual.camera

/** Use only optically identified catalogue entries; a zoom range never creates a lens. */
internal fun preferAutomaticLogicalRoute(manufacturer: String): Boolean =
    manufacturer.equals("vivo", true) || manufacturer.equals("iQOO", true)

private fun focalMatches(paths: List<CameraPath>, focal: Float): Boolean = paths.any {
    it.focal.isFinite() && it.focal > 0 && kotlin.math.abs(focal / it.focal - 1f) < .08f
}

internal fun logicalLensConfirmed(expected: List<CameraPath>, activePhysical: String?, focal: Float?,
    others: List<CameraPath> = emptyList()): Boolean {
    // An explicit ID from the wrong sensor cannot be overridden by a similar focal length.
    if (!activePhysical.isNullOrBlank()) return expected.any { (it.physical ?: it.parent) == activePhysical }
    return focal != null && focal.isFinite() && focal > 0 && focalMatches(expected, focal) && !focalMatches(others, focal)
}

internal data class LensReading(val activeId: String?, val focal: Float?, val outputId: String? = null)

/** One instance per binding. A logical zoom acknowledgement says nothing about the lens. */
internal class OpticalTarget(
    private val route: CameraRoute,
    private val expected: List<CameraPath>,
    private val others: List<CameraPath>
) {
    private val pinned = route.path.physical
    private val standalone = !route.logicalZoom && pinned == null

    fun matches(reading: LensReading): Boolean {
        val focal = reading.focal?.takeIf { it.isFinite() && it > 0 }
        // Physical streams have their own results even when the logical result describes the main camera.
        if (pinned != null && reading.outputId == pinned)
            return focal == null || !route.path.focal.isFinite() || focalMatches(listOf(route.path), focal)
        if (standalone) {
            // A standalone camera is opened by its own public ID, at native 1x.
            if (reading.activeId != null && others.any { (it.physical ?: it.parent) == reading.activeId }) return false
            return focal == null || !route.path.focal.isFinite() || focalMatches(expected, focal)
        }
        return logicalLensConfirmed(expected, reading.activeId, focal, others)
    }

    fun acceptsStill(reading: LensReading?, exifFocal: Float?): Boolean {
        if (reading != null && (reading.outputId != null || reading.activeId != null || reading.focal != null))
            return matches(reading)
        if (exifFocal != null && exifFocal.isFinite() && exifFocal > 0) {
            return if (route.logicalZoom) logicalLensConfirmed(expected, null, exifFocal, others)
            else !route.path.focal.isFinite() || focalMatches(expected, exifFocal)
        }
        // A pinned output was already confirmed in preview. An unpinned zoom must prove the still too.
        return !route.logicalZoom
    }
}

internal class OpticalLock(private val target: OpticalTarget?) {
    private var streak = 0
    val confirmed get() = target == null || streak >= 2
    fun observe(reading: LensReading) {
        if (target != null) streak = if (target.matches(reading)) minOf(streak + 1, 2) else 0
    }
}

internal class LensMismatch : IllegalStateException("拍摄时未确认目标镜头，未保存替代照片")

internal fun jpegRotationForSensor(sensorOrientation: Int, surfaceRotation: Int, front: Boolean): Int =
    (sensorOrientation + (if (front) 1 else -1) * surfaceRotation * 90 + 720) % 360
