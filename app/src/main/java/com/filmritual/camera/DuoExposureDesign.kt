package com.filmritual.camera

internal val DigitalCamera.exposureDesign get() = when (this) {
    DigitalCamera.GR3 -> ExposureDialDesign.GR3; DigitalCamera.GR2 -> ExposureDialDesign.GR2
    DigitalCamera.GR4 -> ExposureDialDesign.GR4; DigitalCamera.GRD -> ExposureDialDesign.GRD
    DigitalCamera.EOS5D2 -> ExposureDialDesign.EOS5D2; DigitalCamera.G12 -> ExposureDialDesign.G12
    DigitalCamera.M9 -> ExposureDialDesign.M9; DigitalCamera.M240 -> ExposureDialDesign.M240
    DigitalCamera.RD1 -> ExposureDialDesign.RD1; DigitalCamera.CONTAX_N -> ExposureDialDesign.CONTAX_N
    DigitalCamera.X100VI -> ExposureDialDesign.X100VI; DigitalCamera.HASSELBLAD -> ExposureDialDesign.X2D_STYLE
}
internal val InstantCamera.exposureDesign get() = when (this) {
    InstantCamera.MINI90 -> ExposureDialDesign.MINI90; InstantCamera.SQ6 -> ExposureDialDesign.SQ6
    InstantCamera.WIDE300 -> ExposureDialDesign.WIDE300; InstantCamera.SX70 -> ExposureDialDesign.SX70
    InstantCamera.ONESTEP600 -> ExposureDialDesign.ONESTEP600
}
internal val MainActivity.exposureDesign get() = when (medium) {
    RecordingMedium.FILM -> shutter.exposureDesign
    RecordingMedium.INSTANT -> instantCamera.exposureDesign
    RecordingMedium.SD -> digitalCamera.exposureDesign
}

internal val MainActivity.exposureControlBusy get() = busy

internal val DigitalCamera.exposureMount get() = when (this) {
    DigitalCamera.X100VI -> ControlCircle(.5156f, .473f, .78f)
    DigitalCamera.G12 -> ControlCircle(.50f, .50f, .82f)
    DigitalCamera.M9 -> ControlCircle(.5415f, .518f, .50f)
    DigitalCamera.EOS5D2, DigitalCamera.CONTAX_N -> ControlCircle(.50f, .50f, .82f)
    else -> ControlCircle(.50f, .50f, .80f)
}

internal val InstantCamera.exposureMount get() = if (this == InstantCamera.MINI90)
    ControlCircle(.5567f, .544f, .78f) else ControlCircle(controls.mode.x, controls.mode.y, .705f)

internal val DigitalCamera.styleMount get() = when (this) {
    DigitalCamera.GR3 -> ControlCircle(0.15944f, 0.53087f, 0.48000f)
    DigitalCamera.GR2 -> ControlCircle(0.19722f, 0.51652f, 0.48000f)
    DigitalCamera.GR4 -> ControlCircle(0.19093f, 0.50217f, 0.48000f)
    DigitalCamera.GRD -> ControlCircle(0.15315f, 0.46870f, 0.77102f)
    DigitalCamera.EOS5D2 -> ControlCircle(0.17519f, 0.50696f, 0.50816f)
    DigitalCamera.G12 -> ControlCircle(0.18148f, 0.49261f, 0.62082f)
    DigitalCamera.M9 -> ControlCircle(.2211f, .4543f, .72f)
    DigitalCamera.M240 -> ControlCircle(0.19407f, 0.48783f, 0.48938f)
    DigitalCamera.RD1 -> ControlCircle(0.18463f, 0.50696f, 0.65836f)
    DigitalCamera.CONTAX_N -> ControlCircle(0.20981f, 0.47826f, 0.49878f)
    DigitalCamera.HASSELBLAD -> ControlCircle(0.17519f, 0.45435f, 0.92122f)
    DigitalCamera.X100VI -> ControlCircle(0.21296f, 0.47348f, 0.77102f)
}
