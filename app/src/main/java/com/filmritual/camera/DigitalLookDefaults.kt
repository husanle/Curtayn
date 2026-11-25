package com.filmritual.camera

internal fun recommendedDigitalLook(looks: List<LutPreset>, camera: DigitalCamera, savedKey: String?): LutPreset? =
    looks.firstOrNull { it.film.key == savedKey && !it.needsAdapter }
        ?: looks.firstOrNull { camera in it.defaultFor && !it.needsAdapter }
        ?: looks.firstOrNull { camera in it.cameras && !it.needsAdapter }
