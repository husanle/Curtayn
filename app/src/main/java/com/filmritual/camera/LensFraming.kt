package com.filmritual.camera

import kotlin.math.roundToInt

/** A field of view is not a camera ID. Native controls always keep their original keys. */
internal data class LensFraming(val lens: Int, val mm: Int?, val fraction: Double = 1.0) {
    val simulated get() = mm != null && fraction < 1.0
}

internal fun CameraState.framingOptions(): List<LensFraming> {
    if (frontCamera || visibility.front || visibility.mainFocal == null) return emptyList()
    return listOf(35, 50).mapNotNull { target -> framingFor(target, cropOffers) }
}

internal fun CameraState.framingFor(mm: Int, exclude: Set<Int> = emptySet()): LensFraming? {
    if (frontCamera || visibility.front || mm <= 0) return null
    val main = visibility.mainFocal ?: return null
    // Respect nominal lens markings (e.g. 35.7 mm for a 35 preset). Report the measured
    // value for close matches. Never enlarge or fabricate a wider field of view.
    val best = lensEquivalents.entries.filter { (id, value) ->
        id in available && id !in exclude && value.isFinite() && value > 0.0 && value <= mm + 1.0
    }.maxWithOrNull(compareBy<Map.Entry<Int, Double>> { it.value }.thenBy { it.key == main }) ?: return null
    return LensFraming(best.key, mm, if (best.value >= mm - .5) 1.0 else best.value / mm)
}

internal data class NativeWindow(val left: Int, val top: Int, val width: Int, val height: Int)

internal fun nativeWindow(width: Int, height: Int, fraction: Double): NativeWindow {
    require(width > 0 && height > 0 && fraction > 0 && fraction <= 1.0)
    val w = (width * fraction).roundToInt().coerceIn(1, width)
    val h = (height * fraction).roundToInt().coerceIn(1, height)
    return NativeWindow((width - w) / 2, (height - h) / 2, w, h)
}

internal fun sensorPoint(position: Float, span: Float, fraction: Double): Float =
    (span * .5f + (position - span * .5f) * fraction.toFloat()).coerceIn(0f, span)

internal fun Double?.mmText(): String? {
    if (this == null || !isFinite() || this <= 0.0) return null
    return String.format(java.util.Locale.US, "%.1f", this).removeSuffix(".0") + "mm"
}

internal fun CameraState.isTelephoto(key: Int): Boolean {
    if (frontCamera || visibility.front) return false
    val main = lensEquivalents[visibility.mainFocal] ?: return false
    val lens = lensEquivalents[key] ?: return false
    return main.isFinite() && main > 0 && lens.isFinite() && lens > main + maxOf(1.0, main * .1)
}

internal fun CameraState.teleCrop(key: Int): LensFraming? {
    if (key !in cropOffers || !isTelephoto(key)) return null
    val target = lensEquivalents[key]?.takeIf { it.isFinite() && it > 0 }?.roundToInt() ?: return null
    if (target == 35 || target == 50) return null
    return framingFor(target, cropOffers)?.takeIf { it.simulated }
}

internal fun CameraState.finderLensText(text: (String) -> String): String {
    val mm = framingMm
    return when {
        mm == null -> text(lensLabel())
        cropFraction < 1.0 -> "${mm}mm · " + text("裁切")
        else -> (lensEquivalents[current].mmText() ?: "${mm}mm") + " · " + text("原生")
    }
}
