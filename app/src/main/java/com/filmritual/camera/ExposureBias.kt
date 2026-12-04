package com.filmritual.camera

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** Camera indices remain authoritative; UI detents approach one third EV without inventing steps. */
data class ExposureDialRange(val minimumIndex: Int = 0, val maximumIndex: Int = 0, val step: Float = 0f) {
    val supported get() = step.isFinite() && step > 0f && minimumIndex <= 0 && maximumIndex >= 0 && minimumIndex < maximumIndex
    private val stride get() = if (supported) (1f / (3f * step)).roundToInt().coerceAtLeast(1) else 1
    val detent get() = if (supported) step * stride else 1f / 3f
    val minimum get() = if (supported) ceil((maxOf(minimumIndex.toDouble(), -3.0 / step) - .0001) / stride).toInt() * stride * step else 0f
    val maximum get() = if (supported) floor((minOf(maximumIndex.toDouble(), 3.0 / step) + .0001) / stride).toInt() * stride * step else 0f
    fun quantize(value: Float): Float {
        if (!supported || !value.isFinite()) return 0f
        return ((value / detent).roundToInt() * detent).coerceIn(minimum, maximum).let { if (kotlin.math.abs(it) < .0001f) 0f else it }
    }
}
internal fun normalizedExposureBias(value: Float): Float = if (value.isFinite()) value.coerceIn(-3f, 3f) else 0f
internal fun biasedExposureIndex(meterEv: Float, bias: Float, step: Float, minimum: Int, maximum: Int): Int? =
    meteringExposureIndex(meterEv + normalizedExposureBias(bias), step, minimum, maximum)
