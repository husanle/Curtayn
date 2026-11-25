package com.filmritual.camera

/** Stable pseudo-random label colors: a roll keeps its color after restarting. */
internal fun defaultFilmColor(key: String): Long {
    val colors = longArrayOf(0xffe7b64b, 0xffd67c52, 0xff91b69e, 0xff7daed0,
        0xffbea0d0, 0xffdba4a0, 0xffb8bc75, 0xffd1b99c)
    return colors[Math.floorMod(key.hashCode(), colors.size)]
}
