package com.filmritual.camera

/** Shared stock identity for the shelf; authors and recipes remain separate variants. */
internal data class FilmStock(val key: String, val brand: String, val label: String, val iso: Int, val artwork: String? = null) {
    val source: String get() = when (key) {
        "vision3-50d" -> "https://www.kodak.com/en/motion/product/camera-films/50d-5203-7203/"
        "vision3-250d" -> "https://www.kodak.com/en/motion/product/camera-films/250d-5207-7207/"
        "vision3-500t" -> "https://www.kodak.com/en/motion/product/camera-films/500t-5219-7219/"
        "lomo-color-92" -> "https://shop.lomography.com/us/lomochrome-color-92-35-mm-iso-400"
        else -> ""
    }
}

internal fun identifyFilmStock(film: Film, group: String = ""): FilmStock? {
    val name = (film.label + " " + group).lowercase().replace(Regex("[^a-z0-9]"), "")
    return when {
        "250d" in name || "5207" in name -> FilmStock("vision3-250d", "Kodak", "250D / 5207", 250, "duo/film-250d.png")
        "500t" in name || "5219" in name -> FilmStock("vision3-500t", "Kodak", "500T / 5219", 500, "duo/film-500t.png")
        "50d" in name || "5203" in name -> FilmStock("vision3-50d", "Kodak", "50D / 5203", 50, "duo/film-50d.png")
        "5205" in name -> FilmStock("vision2-250d", "Kodak", "250D / 5205", 250)
        "8552" in name -> FilmStock("fuji-8552", "Fujifilm", "8552E 风格", 250)
        "lomo92" in name || "lomochromecolor92" in name -> FilmStock("lomo-color-92", "Lomography", "LomoChrome Color ’92", 400, "duo/film-lomo92.png")
        "pr400l" in name || "pro400l" in name -> FilmStock("fuji-pro400l", "Fujifilm", "Pro400L", 400)
        "portra400" in name || "pt400" in name -> FilmStock("kodak-portra-400", "Kodak", "Portra 400", 400)
        "portra800" in name || "pt800" in name -> FilmStock("kodak-portra-800", "Kodak", "Portra 800", 800)
        "portra160" in name || "pt160" in name -> FilmStock("kodak-portra-160", "Kodak", "Portra 160", 160)
        "gold200" in name -> FilmStock("kodak-gold-200", "Kodak", "Gold 200", 200)
        "ultramax400" in name || Regex("^u400|u400u2").containsMatchIn(name) -> FilmStock("kodak-ultramax-400", "Kodak", "UltraMax 400", 400)
        "trix400" in name || "tx400" in name -> FilmStock("kodak-trix-400-shell", "Kodak", "Tri-X 400", 400)
        "ektar100" in name -> FilmStock("ektar-100", "Kodak", "Ektar 100", 100)
        "ek100l" in name || "ektachromee100" in name -> FilmStock("kodak-e100-2018-box", "Kodak", "Ektachrome E100", 100)
        "kodachrome200" in name -> FilmStock("kodachrome-200", "Kodak", "Kodachrome 200", 200)
        "kodachrome" in name -> FilmStock("kodachrome-64", "Kodak", "Kodachrome", 64)
        "superia200" in name -> FilmStock("fuji-superia-200", "Fujifilm", "Superia 200", 200)
        "xtra400" in name || "xt400" in name -> FilmStock("fuji-xtra-400", "Fujifilm", "Superia X-TRA 400", 400)
        "c100u2" in name || "u2c100" in name -> FilmStock("fuji-fujicolor-100-box", "Fujifilm", "Fujicolor 100", 100)
        "provia100f" in name -> FilmStock("fuji-provia-100f", "Fujifilm", "Provia 100F", 100)
        "c200" in name -> FilmStock("fuji-c200", "Fujifilm", "C200", 200)
        else -> null
    }
}

internal fun canonicalFilmBrand(brand: String): String = when {
    brand.contains("柯达") || brand.contains("kodak", true) -> "Kodak"
    brand.contains("富士") || brand.contains("fuji", true) -> "Fujifilm"
    brand.contains("宝丽来") || brand.contains("宝丽莱") || brand.contains("polaroid", true) -> "Polaroid"
    brand.contains("lomo", true) -> "Lomography"
    brand.contains("gloam", true) -> "待确认品牌"
    else -> brand
}
