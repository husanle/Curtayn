package com.filmritual.camera

import java.util.Locale

/** Only catalogued stock identifiers may reach the printed margins. */
internal data class FilmRebate(val name: String, val code: String, val kind: String) {
    val brand = name.substringBefore(' ').let {
        when (it) {
            "KODAK", "KODACHROME", "KODACOLOR" -> "Kodak"
            "FUJIFILM", "FUJICOLOR", "FUJICHROME" -> "Fujifilm"
            else -> it.lowercase().replaceFirstChar(Char::uppercase)
        }
    }
}

private const val negative = "彩色负片"
private const val slide = "反转片"
private const val blackWhite = "黑白"
private const val cinema = "电影卷"

// Kodak E-4050, 135 format. Motion film prefixes follow Kodak's KEYKODE ID table.
internal val defaultRebate = FilmRebate("KODAK PORTRA 400", "5056", negative)
private val stocks = mapOf(
    "delta-100" to FilmRebate("ILFORD DELTA 100", "DELTA 100", blackWhite),
    "delta-3200" to FilmRebate("ILFORD DELTA 3200", "DELTA 3200", blackWhite),
    "fuji-fujicolor-100-box" to FilmRebate("FUJIFILM FUJICOLOR 100", "FUJICOLOR 100", negative),
    "fuji-super-g-plus-100" to FilmRebate("FUJIFILM SUPER G PLUS 100", "SUPER G PLUS 100", negative),
    "fuji-premium-400-box" to FilmRebate("FUJIFILM SUPERIA PREMIUM 400", "SUPERIA PREMIUM 400", negative),
    "fuji-pro400-pn400n" to FilmRebate("FUJIFILM PRO 400", "PN400N", negative),
    "fuji-reala-ace" to FilmRebate("FUJIFILM REALA ACE 100", "REALA ACE 100", negative),
    "fuji-provia-400x-box" to FilmRebate("FUJIFILM PROVIA 400X", "RXP", slide),
    "fuji-sensia-100" to FilmRebate("FUJIFILM SENSIA 100", "RA", slide),
    "fuji-sensia-ii-100" to FilmRebate("FUJIFILM SENSIA II 100", "SENSIA II 100", slide),
    "fuji-neopan-400" to FilmRebate("FUJIFILM NEOPAN 400", "400PR", blackWhite),
    "fuji-neopan-acros-100" to FilmRebate("FUJIFILM NEOPAN ACROS 100", "100 ACROS", blackWhite),
    "kodak-colorplus-200" to FilmRebate("KODAK COLORPLUS 200", "COLORPLUS 200", negative),
    "kodacolor-ii-box" to FilmRebate("KODAK KODACOLOR II", "C", negative),
    "kodacolor-x" to FilmRebate("KODAK KODACOLOR-X", "CX", negative),
    "kodak-max-400" to FilmRebate("KODAK MAX 400", "MAX 400", negative),
    "kodak-pro-image-100" to FilmRebate("KODAK PRO IMAGE 100", "PRO IMAGE 100", negative),
    "kodak-elitechrome-100" to FilmRebate("KODAK ELITE CHROME 100", "EB", slide),
    "kodak-tmax-p3200" to FilmRebate("KODAK T-MAX P3200", "P3200TMZ", blackWhite),
    "kodak-technical-pan" to FilmRebate("KODAK TECHNICAL PAN", "TP", blackWhite),
    "fuji-reala-100" to FilmRebate("FUJIFILM SUPERIA REALA 100", "REALA", negative),
    "ilford-delta-400" to FilmRebate("ILFORD DELTA 400", "DELTA 400", blackWhite),
    "ilford-pan-f-plus" to FilmRebate("ILFORD PAN F PLUS 50", "PAN F PLUS 50", blackWhite),
    "ilford-pan-400" to FilmRebate("ILFORD PAN 400", "PAN 400", blackWhite),
    "kentmere-400" to FilmRebate("KENTMERE PAN 400", "PAN 400", blackWhite),
    "fomapan-200-creative" to FilmRebate("FOMAPAN 200 CREATIVE", "200 CREATIVE", blackWhite),
    "fomapan-400-action" to FilmRebate("FOMAPAN 400 ACTION", "400 ACTION", blackWhite),
    "fomapan-100-classic" to FilmRebate("FOMAPAN 100 CLASSIC", "100 CLASSIC", blackWhite),
    "ektar-100" to FilmRebate("KODAK EKTAR 100", "EKTAR 100", negative),
    "kodak-portra-400" to defaultRebate,
    "kodak-portra-160" to FilmRebate("KODAK PORTRA 160", "PORTRA 160", negative),
    "kodak-portra-800" to FilmRebate("KODAK PORTRA 800", "PORTRA 800", negative),
    "kodak-gold-200" to FilmRebate("KODAK GOLD 200", "GB", negative),
    "kodak-ultramax-400" to FilmRebate("KODAK ULTRAMAX 400", "ULTRAMAX 400", negative),
    "kodak-trix-400-shell" to FilmRebate("KODAK TRI-X 400", "400TX", blackWhite),
    "kodak-e100-2018-box" to FilmRebate("KODAK EKTACHROME E100", "E100", slide),
    "kodachrome-64" to FilmRebate("KODACHROME 64", "KR", slide),
    "kodachrome-200" to FilmRebate("KODACHROME 200", "KL", slide),
    "fuji-provia-100f" to FilmRebate("FUJIFILM PROVIA 100F", "RDP III", slide),
    "fuji-velvia-50" to FilmRebate("FUJIFILM VELVIA 50", "RVP 50", slide),
    "fuji-velvia-100" to FilmRebate("FUJIFILM VELVIA 100", "RVP 100", slide),
    "fuji-c200" to FilmRebate("FUJICOLOR C200", "C200", negative),
    "fuji-superia-200" to FilmRebate("FUJICOLOR SUPERIA 200", "S-200", negative),
    "fuji-xtra-400" to FilmRebate("FUJICOLOR SUPERIA 400", "S-400", negative),
    "fuji-pro400l" to FilmRebate("FUJIFILM PRO 400L", "PRO 400L", negative),
    "ilford-hp5-plus" to FilmRebate("ILFORD HP5 PLUS", "HP5 PLUS", blackWhite),
    "ilford-fp4-plus" to FilmRebate("ILFORD FP4 PLUS", "FP4 PLUS", blackWhite),
    "vision3-50d" to FilmRebate("KODAK 5203", "ER 5203", cinema),
    "vision3-250d" to FilmRebate("KODAK 5207", "EN 5207", cinema),
    "vision3-500t" to FilmRebate("KODAK 5219", "EJ 5219", cinema),
    "vision2-250d" to FilmRebate("KODAK 5205", "EQ 5205", cinema),
    "fuji-8552" to FilmRebate("FUJIFILM 8552", "8552", cinema),
    "lomo-color-92" to FilmRebate("LOMOGRAPHY LOMOCHROME COLOR 92", "COLOR 92", negative)
)

private val aliases = mapOf(
    "5207" to "vision3-250d", "250d" to "vision3-250d", "5219" to "vision3-500t",
    "500t" to "vision3-500t", "5203" to "vision3-50d", "50d" to "vision3-50d",
    "5205" to "vision2-250d", "8552" to "fuji-8552", "portra400" to "kodak-portra-400",
    "portra160" to "kodak-portra-160", "portra800" to "kodak-portra-800",
    "gold200" to "kodak-gold-200", "ektar100" to "ektar-100", "trix400" to "kodak-trix-400-shell",
    "400tx" to "kodak-trix-400-shell", "provia100f" to "fuji-provia-100f", "velvia100" to "fuji-velvia-100",
    "velvia50" to "fuji-velvia-50", "hp5" to "ilford-hp5-plus", "fp4" to "ilford-fp4-plus",
    "pro400l" to "fuji-pro400l", "superia200" to "fuji-superia-200", "c200" to "fuji-c200"
)
private val separators = Regex("[^a-z0-9]")

internal fun Film.rebate(): FilmRebate? {
    stocks[key]?.let { return it }
    if (type.contains("数码") || type.contains("即显")) return null
    if (key == "kodak-5207-open") return stocks["vision3-250d"]
    if (key == "kodak-5219-open") return stocks["vision3-500t"]
    if (key.startsWith("bundle-") || key.startsWith("duo-")) {
        val known = identifyFilmStock(this)
        if (known != null) stocks[known.key]?.let { return it }
    }
    val token = label.lowercase(Locale.ROOT).replace(separators, "")
        .removePrefix("kodak").removePrefix("fujifilm").removePrefix("ilford").removePrefix("vision3")
    return aliases.entries.firstOrNull { (prefix, _) ->
        token.startsWith(prefix) && token.getOrNull(prefix.length)?.isDigit() != true
    }?.let { stocks[it.value] }
}
