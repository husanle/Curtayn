package com.filmritual.camera

internal enum class DialPlacement { LEFT, RIGHT }
internal enum class ExposureWheel { TOP, REAR, LIGHT_DARK, AUXILIARY }
/** AUXILIARY is an app addition, not an original camera control. */
internal enum class ExposureDialDesign(val wheel: ExposureWheel, val artwork: Int,
    val placement: DialPlacement, val ink: Long, val accent: Long, val pitch: Float,
    val indexAngle: Float = -90f, val direction: Float = 1f, val centerLabel: String = "",
    val degreesPerEv: Float = 40f) {
    X100VI(ExposureWheel.TOP, R.drawable.exposure_flat_silver, DialPlacement.RIGHT, 0xff242421, 0xffece6ce, 1.10f, 180f, -1f),
    G12(ExposureWheel.TOP, R.drawable.exposure_flat_black, DialPlacement.LEFT, 0xffeeeeea, 0xffecb84f, .94f, 0f, -1f),
    EOS5D2(ExposureWheel.REAR, R.drawable.exposure_rear_wheel, DialPlacement.RIGHT, 0xffe6e6e0, 0xffc7d3d9, .86f, centerLabel = "SET"),
    GR2(ExposureWheel.AUXILIARY, R.drawable.exposure_rear_wheel, DialPlacement.RIGHT, 0xffe6e9df, 0xffd0d5c6, 1.28f, centerLabel = "±"),
    GR3(ExposureWheel.REAR, R.drawable.exposure_rear_wheel, DialPlacement.RIGHT, 0xffe6e9df, 0xffd0d5c6, 1.26f, centerLabel = "ADJ."),
    GR4(ExposureWheel.REAR, R.drawable.exposure_rear_wheel, DialPlacement.RIGHT, 0xffe6e9df, 0xffd0d5c6, 1.24f, centerLabel = "ADJ"),
    GRD(ExposureWheel.AUXILIARY, R.drawable.exposure_flat_black, DialPlacement.RIGHT, 0xffdfe2d7, 0xffcbd3c0, 1.30f),
    M9(ExposureWheel.REAR, R.drawable.exposure_rear_wheel, DialPlacement.RIGHT, 0xffe8e4da, 0xffbc5648, .78f),
    M240(ExposureWheel.REAR, R.drawable.exposure_rear_wheel, DialPlacement.RIGHT, 0xffe8e4da, 0xffbc5648, .80f),
    RD1(ExposureWheel.TOP, R.drawable.exposure_flat_silver, DialPlacement.RIGHT, 0xff292f2b, 0xff78957d, 1.03f, 180f, -1f, "AE"),
    CONTAX_N(ExposureWheel.TOP, R.drawable.exposure_flat_silver, DialPlacement.LEFT, 0xff252729, 0xff859980, .88f, 180f, -1f, "●"),
    X2D_STYLE(ExposureWheel.REAR, R.drawable.exposure_rear_wheel, DialPlacement.RIGHT, 0xffe6e6e0, 0xffd8b962, .72f),
    M6(ExposureWheel.AUXILIARY, R.drawable.exposure_flat_silver, DialPlacement.LEFT, 0xff262523, 0xffb84f42, .78f),
    ZEISS_ZM(ExposureWheel.TOP, R.drawable.exposure_flat_silver, DialPlacement.RIGHT, 0xff25303a, 0xff7190ac, 1.14f, 180f, -1f, "A"),
    NIKON_SP(ExposureWheel.AUXILIARY, R.drawable.exposure_flat_silver, DialPlacement.LEFT, 0xff292922, 0xffdbc16e, .97f),
    FM2(ExposureWheel.AUXILIARY, R.drawable.exposure_flat_black, DialPlacement.LEFT, 0xffebebda, 0xffdbc16e, .98f),
    CANON_P(ExposureWheel.AUXILIARY, R.drawable.exposure_flat_silver, DialPlacement.LEFT, 0xff272726, 0xffc5b88f, 1.05f),
    AE1(ExposureWheel.AUXILIARY, R.drawable.exposure_flat_silver, DialPlacement.LEFT, 0xff272726, 0xffb6c3cb, .93f),
    K1000(ExposureWheel.AUXILIARY, R.drawable.exposure_flat_black, DialPlacement.LEFT, 0xffe8ddc1, 0xffc7b28a, .91f),
    OPTIMA(ExposureWheel.AUXILIARY, R.drawable.exposure_flat_black, DialPlacement.LEFT, 0xffe0dfd8, 0xffd06149, 1.34f),
    MINI90(ExposureWheel.AUXILIARY, R.drawable.exposure_flat_silver, DialPlacement.LEFT, 0xff272727, 0xffc6c1af, 1.07f),
    SQ6(ExposureWheel.AUXILIARY, R.drawable.exposure_flat_black, DialPlacement.LEFT, 0xffded8cb, 0xffc4a994, 1.06f),
    WIDE300(ExposureWheel.AUXILIARY, R.drawable.exposure_rear_wheel, DialPlacement.LEFT, 0xffeeeeea, 0xffd0d1bf, .98f),
    SX70(ExposureWheel.LIGHT_DARK, R.drawable.exposure_rear_wheel, DialPlacement.LEFT, 0xffe8e2d7, 0xffd2b798, .82f),
    ONESTEP600(ExposureWheel.LIGHT_DARK, R.drawable.exposure_flat_black, DialPlacement.LEFT, 0xffe8e4dc, 0xffd4ba91, .88f);
}
internal val Shutter.exposureDesign get() = when (this) {
    Shutter.LEICA -> ExposureDialDesign.M6; Shutter.ZEISS -> ExposureDialDesign.ZEISS_ZM
    Shutter.NIKON -> ExposureDialDesign.NIKON_SP; Shutter.FM2 -> ExposureDialDesign.FM2
    Shutter.CANON -> ExposureDialDesign.CANON_P; Shutter.AE1 -> ExposureDialDesign.AE1
    Shutter.PENTAX -> ExposureDialDesign.K1000; Shutter.AGFA -> ExposureDialDesign.OPTIMA
}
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
