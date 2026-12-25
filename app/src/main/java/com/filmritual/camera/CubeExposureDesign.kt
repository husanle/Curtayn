package com.filmritual.camera

internal val MainActivity.exposureDesign get() = shutter.exposureDesign
internal val MainActivity.exposureControlBusy get() = movie.busy || roll.phase == Phase.CAPTURING || importingCubes || deleteCubeBusy
