package com.filmritual.camera

import kotlin.math.roundToInt

internal fun compatibleFocals(base: Double, minimum: Float, maximum: Float, native: Set<Int>, equivalents: Map<Int, Double> = emptyMap()): Set<Int> {
    if (!base.isFinite() || base <= 0 || !minimum.isFinite() || !maximum.isFinite() || minimum <= 0 || maximum < minimum)
        return emptySet()
    val low = (base * minimum).roundToInt()
    val high = (base * maximum).roundToInt()
    return native.filter { key -> (equivalents[key] ?: key.toDouble()).let { it.isFinite() && it > 0 && it.roundToInt() in low..high } }.toSet()
}

/** Names describe detected modules. Logical zoom limits never create entries in this list. */
internal fun nativeLensLabels(native: Set<Int>, main: Int?, front: Boolean = false, equivalents: Map<Int, Double> = emptyMap()): Map<Int, String> {
    fun equivalent(key: Int) = equivalents[key] ?: key.toDouble()
    val ordered = native.filter { equivalent(it) > 0 }.sortedBy(::equivalent)
    val groups = ordered.groupBy { focal -> when {
        front -> "自拍"
        main == null -> "镜头"
        focal == main -> "主摄"
        kotlin.math.abs(equivalent(focal) - equivalent(main)) <= maxOf(1.0, equivalent(main) * .1) -> "镜头"
        equivalent(focal) < equivalent(main) -> "超广角"
        else -> "长焦"
    } }
    return ordered.associateWith { focal ->
        val group = groups.entries.first { focal in it.value }
        group.key + if (group.value.size > 1) " ${group.value.indexOf(focal) + 1}" else ""
    } + native.filter{!equivalent(it).isFinite()}.sorted().mapIndexed{index,key->key to if(key==main)"主摄" else "镜头 ${index+1}"}.toMap()
}

internal fun CameraState.lensButtonLabel(focal: Int?): String =
    lensLabels[focal] ?: if (available.size > 1 && focal in available)
        "镜头 ${available.sortedBy { lensEquivalents[it] ?: it.toDouble() }.indexOf(focal) + 1}" else "镜头"

internal fun CameraState.lensLabel(focal: Int? = current): String {
    val label = lensButtonLabel(focal)
    val main = visibility.mainFocal
    val base = lensEquivalents[main]
    val view = lensEquivalents[focal]
    return if (!frontCamera && focal != main && base != null && base.isFinite() && base > 0 && view != null && view.isFinite() && view > 0)
        label + " " + String.format(java.util.Locale.US,"%.1f×",view/base) else label
}
