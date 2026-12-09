package com.filmritual.camera

import kotlin.math.abs

/** Only fills missing geometry for an already advertised RGB camera; never creates IDs. */
internal fun missingLensEquivalent(manufacturer: String,model: String,device: String,
    focal: Float?,apertures: FloatArray?,primaryFocal: Float?): Double? {
    fun normalized(value: String)=value.lowercase().filter{it.isLetterOrDigit()}
    if(focal==null || primaryFocal==null || !focal.isFinite() || !primaryFocal.isFinite() || focal<=0 || primaryFocal<=0)return null
    val name=normalized(model);val code=normalized(device)
    val ratio=focal/primaryFocal
    fun aperture(value: Float)=apertures?.any{it.isFinite() && abs(it-value)<.08f}==true
    if(manufacturer.equals("Xiaomi",true)) return when {
        code=="thor" || name in setOf("xiaomi12sultra","2203121c") -> when {
            ratio>1.3f && aperture(4.1f)->120.0
            ratio<.7f && aperture(2.2f)->13.0
            else->null
        }
        code=="ishtar" || name in setOf("xiaomi13ultra","2304fpn6dc","2304fpn6dg") -> when {
            ratio>1.5f && aperture(3f)->120.0
            ratio>1.15f && aperture(1.8f)->75.0
            ratio<.7f && aperture(1.8f)->12.0
            else->null
        }
        code=="aurora" || name in setOf("xiaomi14ultra","24030pn60c","24030pn60g") -> when {
            ratio>1.5f && aperture(2.5f)->120.0
            ratio>1.15f && aperture(1.8f)->75.0
            ratio<.7f && aperture(1.8f)->12.0
            else->null
        }
        code=="xuanyuan" || name in setOf("xiaomi15ultra","25010pn30c","25010pn30g") -> when {
            ratio>1.5f && aperture(2.6f)->100.0
            ratio>1.15f && aperture(1.8f)->70.0
            ratio<.7f && aperture(2.2f)->14.0
            else->null
        }
        else->null
    }
    if(manufacturer.equals("vivo",true) && (name.contains("x200pro") || name in setOf("v2413","v2413a")))return when {
        ratio>1.4f && aperture(2.67f)->85.0
        ratio<.7f && aperture(2f)->15.0
        else->null
    }
    return null
}

internal fun intrinsicLensEquivalent(primaryEquivalent: Double?,ratio: Float?,primaryRatio: Float?): Double? {
    if(primaryEquivalent==null || !primaryEquivalent.isFinite() || primaryEquivalent<=0 ||
        ratio==null || primaryRatio==null || !ratio.isFinite() || !primaryRatio.isFinite() || ratio<=0 || primaryRatio<=0 || abs(ratio-primaryRatio)<.01f)return null
    return primaryEquivalent*ratio/primaryRatio
}
