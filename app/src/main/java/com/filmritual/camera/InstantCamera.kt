package com.filmritual.camera

enum class InstantFormat(val title: String, val sheetWidth: Float, val sheetHeight: Float,
    val imageWidth: Float, val imageHeight: Float, val left: Float, val top: Float) {
    MINI("instax mini", 54f, 86f, 46f, 62f, 4f, 4f),
    SQUARE("instax SQUARE", 72f, 86f, 62f, 62f, 5f, 5f),
    WIDE("instax WIDE", 108f, 86f, 99f, 62f, 4.5f, 4.5f),
    POLAROID("Polaroid 600 / SX-70", 88.47f, 107.52f, 76.80f, 78.94f, 5.835f, 5.5f);
    val imageAspect get() = imageWidth / imageHeight
    val paperAspect get() = sheetWidth / sheetHeight
    fun frame(scale: Float, rotation: Int = 0): InstantPaperFrame {
        require(scale > 0 && scale.isFinite() && rotation in listOf(0, 90, 180, 270))
        val sideways = rotation % 180 != 0
        val x = when (rotation) { 90 -> sheetHeight - top - imageHeight; 180 -> sheetWidth - left - imageWidth; 270 -> top; else -> left }
        val y = when (rotation) { 90 -> left; 180 -> sheetHeight - top - imageHeight; 270 -> sheetWidth - left - imageWidth; else -> top }
        return InstantPaperFrame((if (sideways) sheetHeight else sheetWidth) * scale,
            (if (sideways) sheetWidth else sheetHeight) * scale, x * scale, y * scale,
            (if (sideways) imageHeight else imageWidth) * scale, (if (sideways) imageWidth else imageHeight) * scale)
    }
}
data class InstantPaperFrame(val width: Float, val height: Float, val left: Float, val top: Float,
    val photoWidth: Float, val photoHeight: Float)

enum class InstantCamera(val title: String, val brand: String, val asset: String, val format: InstantFormat,
    val description: String) {
    MINI90("instax mini 90", "Fujifilm", "mini90", InstantFormat.MINI, "Neo Classic · 银色快门与 mini 相纸"),
    SQ6("instax SQUARE SQ6", "Fujifilm", "sq6", InstantFormat.SQUARE, "石墨银机身 · SQUARE 方形相纸"),
    WIDE300("instax WIDE 300", "Fujifilm", "wide300", InstantFormat.WIDE, "宽幅握柄机身 · WIDE 相纸"),
    SX70("Polaroid SX-70", "Polaroid", "sx70", InstantFormat.POLAROID, "折叠单反 · 棕色皮纹与红色快门"),
    ONESTEP600("Polaroid OneStep 600", "Polaroid", "onestep600", InstantFormat.POLAROID, "经典盒式机身 · 600 相纸");
    val artwork get() = "duo/instant-cameras/$asset.png"
    val controlsArtwork get() = "duo/instant-controls/" +
        (if (this == MINI90) "mini90-complete-mounted" else asset) + ".png"
    internal val plateHeight get() = when (this) {
        MINI90, WIDE300, SQ6 -> 824
        SX70, ONESTEP600 -> 724
    }
    internal val plateAspect get() = 2172f / plateHeight

    // Positions refer to the assembled panel, before putting the release on the right.
    private val sourceControls get() = when (this) {
        MINI90 -> InstantControlLayout(ControlCircle(.182f, .622f, .27f), ControlCircle(.768f, .51f, .85f),
            ControlCircle(.471f, .542f, .25f), dialFace = ControlCircle(.768f, .51f, .45f))
        SQ6 -> InstantControlLayout(ControlCircle(.166f, .55f, .365f), ControlCircle(.745f, .5f, .90f),
            ControlCircle(.45f, .544f, .24f), dialFace = ControlCircle(.745f, .50f, .42f))
        WIDE300 -> InstantControlLayout(ControlCircle(.218f, .416f, .30f), ControlCircle(.766f, .50f, .91f),
            ControlCircle(.485f, .547f, .20f), dialFace = ControlCircle(.766f, .50f, .53f))
        SX70 -> InstantControlLayout(ControlCircle(.167f, .55f, .43f), ControlCircle(.80f, .53f, .61f), ControlCircle(.478f, .50f, .23f))
        ONESTEP600 -> InstantControlLayout(ControlCircle(.165f, .52f, .40f), ControlCircle(.80f, .47f, .60f), ControlCircle(.50f, .53f, .18f))
    }
    internal val controls get() = sourceControls.let { source ->
        fun ControlCircle.mirror() = copy(x = 1f - x)
        InstantControlLayout(source.shutter.mirror(), source.dial.mirror(), source.mode.mirror(), source.dialFace.mirror())
    }
    val defaultLook get() = when (this) {
        MINI90, SQ6, WIDE300 -> "duo-instax-local"
        SX70 -> "instant-open-px70"
        ONESTEP600 -> "instant-open-px680"
    }
}

internal data class ControlCircle(val x: Float, val y: Float, val diameter: Float)
internal data class InstantControlLayout(
    val shutter: ControlCircle, val dial: ControlCircle, val mode: ControlCircle,
    val dialFace: ControlCircle = dial
)
