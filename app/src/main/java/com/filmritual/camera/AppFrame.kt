package com.filmritual.camera

/** A resolved output has exactly one border. A null user choice follows the medium. */
enum class FrameType { NONE, FILM, INSTANT }

internal fun automaticFrame(perforated: Boolean, instant: Boolean, digital: Boolean): FrameType = when {
    instant -> FrameType.INSTANT
    digital || !perforated -> FrameType.NONE
    else -> FrameType.FILM
}

internal fun FilmRender.movieBorder(choice: FrameType?, automatic: FrameType) =
    copy(instantFrame = false, movieFrame = choice ?: automatic, followMedium = choice == null)

internal val FilmRender.manualFrame get() = movieFrame.takeUnless { followMedium }
internal val FilmRender.hasMovieBorder get() = movieFrame != FrameType.NONE

enum class EdgeStyle { AUTO, KODAK, FUJI, MONO, SLIDE, CINEMA }

internal fun FilmRebate.style() = when {
    kind == "电影卷" -> EdgeStyle.CINEMA
    kind == "反转片" -> EdgeStyle.SLIDE
    kind == "黑白" -> EdgeStyle.MONO
    brand == "Fujifilm" -> EdgeStyle.FUJI
    else -> EdgeStyle.KODAK
}
