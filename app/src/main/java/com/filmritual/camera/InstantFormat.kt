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
