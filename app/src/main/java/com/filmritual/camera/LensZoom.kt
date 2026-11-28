package com.filmritual.camera

import kotlin.math.roundToInt

internal fun compatibleFocals(base: Double, minimum: Float, maximum: Float, native: Set<Int>): Set<Int> {
    if (!base.isFinite() || base <= 0 || !minimum.isFinite() || !maximum.isFinite() || minimum <= 0 || maximum < minimum)
        return emptySet()
    val low = (base * minimum).roundToInt()
    val high = (base * maximum).roundToInt()
    return native.filter { it > 0 && it in low..high }.toSet()
}

/** Names describe detected modules. Logical zoom limits never create entries in this list. */
internal fun nativeLensLabels(native: Set<Int>, main: Int?, front: Boolean = false): Map<Int, String> {
    val ordered = native.filter { it > 0 }.sorted()
    val groups = ordered.groupBy { focal -> when {
        front -> "自拍"
        main == null -> "镜头"
        focal == main -> "主摄"
        focal < main -> "超广角"
        else -> "长焦"
    } }
    return ordered.associateWith { focal ->
        val group = groups.entries.first { focal in it.value }
        group.key + if (group.value.size > 1) " ${group.value.indexOf(focal) + 1}" else ""
    }
}

internal fun CameraState.lensLabel(focal: Int? = current): String = lensLabels[focal]
    ?: if (available.size > 1 && focal in available) "镜头 ${available.sorted().indexOf(focal) + 1}" else "镜头"
