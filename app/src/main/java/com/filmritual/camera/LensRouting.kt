package com.filmritual.camera

/** Use only optically identified catalogue entries; a zoom range never creates a lens. */
internal fun preferAutomaticLogicalRoute(manufacturer: String): Boolean =
    manufacturer.equals("vivo", true) || manufacturer.equals("iQOO", true)

internal fun logicalLensConfirmed(expected: List<CameraPath>, activePhysical: String?, focal: Float?): Boolean =
    activePhysical != null && expected.any { (it.physical ?: it.parent) == activePhysical } ||
        focal != null && focal.isFinite() && focal > 0 && expected.any {
            it.focal.isFinite() && it.focal > 0 && kotlin.math.abs(focal / it.focal - 1f) < .08f
        }

internal fun jpegRotationForSensor(sensorOrientation: Int, surfaceRotation: Int, front: Boolean): Int =
    (sensorOrientation + (if (front) 1 else -1) * surfaceRotation * 90 + 720) % 360
