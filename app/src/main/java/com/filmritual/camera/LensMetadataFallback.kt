package com.filmritual.camera

import kotlin.math.abs

/** Only fills missing geometry for an already advertised RGB camera; never creates IDs. */
internal fun missingLensEquivalent(manufacturer: String,model: String,device: String,
    focal: Float?,apertures: FloatArray?,primaryFocal: Float?): Double? {
    fun normalized(value: String)=value.lowercase().filter{it.isLetterOrDigit()}
    if(!manufacturer.equals("Xiaomi",true) ||
        (normalized(device)!="ishtar" && normalized(model) !in setOf("xiaomi13ultra","2304fpn6dc","2304fpn6dg")))return null
    if(focal==null || primaryFocal==null || !focal.isFinite() || !primaryFocal.isFinite() || focal<=0 || primaryFocal<=0)return null
    val ratio=focal/primaryFocal
    fun aperture(value: Float)=apertures?.any{it.isFinite() && abs(it-value)<.12f}==true
    // Official 13 Ultra modules: 12 / 23 / 75 / 120 mm. Aperture and measured
    // optical focal length distinguish the two IMX858 telephotos from the main sensor.
    return when {
        ratio>1.5f && aperture(3f)->120.0
        ratio>1.15f && aperture(1.8f)->75.0
        ratio<.7f && aperture(1.8f)->12.0
        else->null
    }
}

internal fun intrinsicLensEquivalent(primaryEquivalent: Double?,ratio: Float?,primaryRatio: Float?): Double? {
    if(primaryEquivalent==null || !primaryEquivalent.isFinite() || primaryEquivalent<=0 ||
        ratio==null || primaryRatio==null || !ratio.isFinite() || !primaryRatio.isFinite() || ratio<=0 || primaryRatio<=0 || abs(ratio-primaryRatio)<.01f)return null
    return primaryEquivalent*ratio/primaryRatio
}
