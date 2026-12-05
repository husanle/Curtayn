package com.filmritual.camera

/** Grain-only rendering profiles; the selected film LUT remains responsible for colour.
 * These are visual approximations, not measured reproductions of a named emulsion. */
internal data class GrainProfile(val density: Float,val radius: Float,val clumping: Float,val chromatic: Float) {
    companion object {
        fun forFilm(film: Film): GrainProfile {
            val name=film.key.lowercase()
            return when {
                film.monochrome && ("delta" in name || "tmax" in name || "acros" in name) -> GrainProfile(.90f,.83f,.18f,0f)
                film.monochrome -> GrainProfile(1.10f,1.15f,.46f,0f)
                "ektar" in name || "velvia" in name || "provia" in name -> GrainProfile(.82f,.83f,.16f,.10f)
                "portra" in name || "pro400" in name -> GrainProfile(.94f,.95f,.25f,.12f)
                "500t" in name || "5219" in name || "ultramax" in name -> GrainProfile(1.05f,1.13f,.36f,.18f)
                else -> GrainProfile(1f,1f,.28f,.14f)
            }
        }
    }
}
