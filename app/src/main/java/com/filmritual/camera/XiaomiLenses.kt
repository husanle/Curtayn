package com.filmritual.camera

import kotlin.math.abs

internal fun useXiaomiLensRouting(manufacturer: String, brand: String, front: Boolean): Boolean =
    !front && listOf(manufacturer, brand).any { it.trim().lowercase() in setOf("xiaomi", "redmi", "poco") }

internal fun checkExtraRearIds(manufacturer: String, brand: String, front: Boolean): Boolean =
    useXiaomiLensRouting(manufacturer, brand, front) ||
        (!front && listOf(manufacturer, brand).any { it.trim().lowercase() in setOf("vivo", "iqoo", "oppo", "oneplus", "realme") })

/**
 * CameraX can omit a public Camera2 rear ID. It cannot bind that ID directly,
 * but the primary logical camera may still select it. Only retain distinct,
 * measured telephoto modules reachable through that camera's zoom range.
 * The zoom request itself never counts as proof of the active sensor.
 */
internal fun xiaomiTeleTargets(
    primary: CameraPath?, native: List<CameraPath>, camera2Only: List<CameraPath>,
    minZoom: Float?, maxZoom: Float?
): List<CameraPath> {
    val base = primary?.equivalent ?: return emptyList()
    if (primary !in native || !base.isFinite() || base <= 0 ||
        minZoom == null || maxZoom == null || !minZoom.isFinite() || !maxZoom.isFinite() ||
        minZoom <= 0 || maxZoom < minZoom) return emptyList()
    val accepted = mutableListOf<CameraPath>()
    for (candidate in camera2Only) {
        val mm = candidate.equivalent
        if (candidate.physical != null || !mm.isFinite() || mm <= base * 1.1 ||
            !candidate.focal.isFinite() || candidate.focal <= 0 ||
            (mm / base).toFloat() !in minZoom..maxZoom) continue
        if ((native + accepted).any {
            (it.physical ?: it.parent) == candidate.parent ||
                (abs(it.equivalent / mm - 1) < .05 && abs(it.focal / candidate.focal - 1f) < .05f)
        }) continue
        accepted += candidate
    }
    return accepted
}

/** An independent camera ID absent from CameraX is evidence, never a selector. */
internal fun xiaomiTeleRoutes(
    targets: List<CameraPath>, primary: CameraPath?, logicalAvailable: Boolean,
    logicalOnlyIds: Set<String>, preferLogical: Boolean
): List<CameraRoute> {
    if (targets.isEmpty()) return emptyList()
    val direct = targets.filterNot { it.parent in logicalOnlyIds }
    val routes = cameraRoutes(direct, primary, logicalAvailable, preferLogical)
    if (preferLogical || !logicalAvailable) return routes
    // Keep an independent native camera first. If it is unavailable, try the
    // system's lens switch before spending the entire timeout on pinned streams.
    return routes.sortedBy { when {
        it.logicalZoom -> 1
        it.path.physical == null -> 0
        else -> 2
    } }
}
