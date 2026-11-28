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
    val shutterX: Float, val shutterY: Float, val description: String) {
    MINI90("instax mini 90", "Fujifilm", "mini90", InstantFormat.MINI, .30f, .46f, "Neo Classic · 银色快门与 mini 相纸"),
    SQ6("instax SQUARE SQ6", "Fujifilm", "sq6", InstantFormat.SQUARE, .26f, .40f, "石墨银机身 · SQUARE 方形相纸"),
    WIDE300("instax WIDE 300", "Fujifilm", "wide300", InstantFormat.WIDE, .15f, .38f, "宽幅握柄机身 · WIDE 相纸"),
    SX70("Polaroid SX-70", "Polaroid", "sx70", InstantFormat.POLAROID, .33f, .61f, "折叠单反 · 棕色皮纹与红色快门"),
    ONESTEP600("Polaroid OneStep 600", "Polaroid", "onestep600", InstantFormat.POLAROID, .235f, .69f, "经典盒式机身 · 600 相纸");
    val artwork get() = "duo/instant-cameras/$asset.png"
    val defaultLook get() = when (this) {
        MINI90, SQ6, WIDE300 -> "duo-instax-local"
        SX70 -> "instant-open-px70"
        ONESTEP600 -> "instant-open-px680"
    }
}
