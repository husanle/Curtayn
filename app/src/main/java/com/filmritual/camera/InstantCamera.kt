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
    val controlsArtwork get() = "duo/instant-controls/$asset.png"
    // The full dial accepts gestures. Only the matte face turns inside the stationary metal trim.
    // On the mini 90 the artwork cuts off the bottom of the lens, so its real axis sits lower.
    private val sourceControls get() = when (this) {
        MINI90 -> InstantControlLayout(ControlCircle(.19f, .64f, .36f), ControlCircle(.77f, .52f, .96f), ControlCircle(.45f, .55f, .18f),
            dialFace = ControlCircle(.785f, .705f, .56f))
        SQ6 -> InstantControlLayout(ControlCircle(.167f, .56f, .42f), ControlCircle(.75f, .50f, .91f), ControlCircle(.45f, .55f, .18f),
            dialFace = ControlCircle(.75f, .51f, .47f))
        WIDE300 -> InstantControlLayout(ControlCircle(.218f, .42f, .35f), ControlCircle(.76f, .50f, .92f), ControlCircle(.487f, .55f, .18f),
            dialFace = ControlCircle(.766f, .49f, .60f))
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
