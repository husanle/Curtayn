package com.filmritual.camera

enum class RecordingMedium(val title: String, val caption: String) {
    FILM("胶片", "装一卷，过片，再按快门"),
    INSTANT("拍立得", "选择即显片，拍完就出片"),
    SD("SD 卡", "选择数码相机，随时拍摄")
}

enum class DigitalCamera(val title: String, val brand: String, val plate: String, val description: String, val shortTitle: String) {
    GR3("RICOH GR III", "RICOH", "gr-plate.png", "轻巧街拍 · 黑色树脂与短行程快门", "GR III"),
    M9("Leica M9", "Leica", "m9-plate.png", "数码旁轴 · 黑漆、金属快门与简洁亮框", "M9"),
    EOS5D2("Canon EOS 5D Mark II", "Canon", "canon-plate.png", "经典单反 · 状态窗与握柄快门", "EOS 5D II"),
    X100VI("FUJIFILM X100VI", "Fujifilm", "fuji-plate.png", "银色机顶 · 滚花拨盘与同轴快门", "X100VI"),
    GR2("RICOH GR II", "RICOH", "gr2-plate.png", "经典 GR · 正片、高对比黑白与作者版本", "GR II"),
    GR4("RICOH GR IV", "RICOH", "gr4-plate.png", "新一代 GR · 黄调与绿调电影风格", "GR IV"),
    GRD("RICOH GR Digital", "RICOH", "grd-plate.png", "早期 GR Digital 系列 · LUT 未注明具体代际", "GR DIGITAL"),
    G12("Canon PowerShot G12", "Canon", "g12-plate.png", "经典小型数码 · 叠层拨盘与变焦快门环", "G12"),
    M240("Leica M (Typ 240)", "Leica", "m240-plate.png", "数码 M 旁轴 · 标准、柔和与鲜艳版本", "M 240"),
    RD1("Epson R-D1", "EPSON", "rd1-plate.png", "指针表盘数码旁轴 · 标准与鲜艳版本", "R-D1"),
    CONTAX_N("Contax N Digital", "CONTAX", "contax-n-plate.png", "早期数码单反 · 标准、硬调与柔调版本", "N DIGITAL"),
    HASSELBLAD("哈苏中画幅风格", "Hasselblad", "hasselblad-plate.png", "X2D 控制区参考 · LUT 未注明具体机型", "HASSELBLAD")
}

internal fun canExpose(medium: RecordingMedium, phase: Phase, busy: Boolean, ready: Boolean): Boolean =
    ready && !busy && (medium != RecordingMedium.FILM || phase == Phase.ARMED)

internal fun mediumFor(category: String, name: String, fallback: RecordingMedium = RecordingMedium.SD): RecordingMedium = when {
    category in setOf("数码机身", "机内色彩") -> RecordingMedium.SD
    category.contains("即显") || Regex("instax|polaroid|fp[-_ ]?(100|3000)", RegexOption.IGNORE_CASE).containsMatchIn(name) -> RecordingMedium.INSTANT
    category in setOf("胶片风格", "电影风格") || Regex("portra(?:[_ -]?\\d|\\b)|pt(160|400|800)|kodak|superia|ektar|gold.?200|52(03|07|19)", RegexOption.IGNORE_CASE).containsMatchIn(name) -> RecordingMedium.FILM
    else -> fallback
}

internal fun cameraFor(name: String): DigitalCamera? = when {
    Regex("gr.?3|gr.?iii", RegexOption.IGNORE_CASE).containsMatchIn(name) -> DigitalCamera.GR3
    Regex("gr[-_ ]?(?:2|ii)(?:\\b|_)", RegexOption.IGNORE_CASE).containsMatchIn(name) -> DigitalCamera.GR2
    Regex("gr[-_ ]?(?:4|iv)(?:\\b|_)", RegexOption.IGNORE_CASE).containsMatchIn(name) -> DigitalCamera.GR4
    Regex("grd(?:\\b|_)|gr.?digital", RegexOption.IGNORE_CASE).containsMatchIn(name) -> DigitalCamera.GRD
    Regex("g12", RegexOption.IGNORE_CASE).containsMatchIn(name) -> DigitalCamera.G12
    Regex("m240|m.?typ.?240", RegexOption.IGNORE_CASE).containsMatchIn(name) -> DigitalCamera.M240
    Regex("r[-_ ]?d[-_ ]?1", RegexOption.IGNORE_CASE).containsMatchIn(name) -> DigitalCamera.RD1
    Regex("contax|康泰时", RegexOption.IGNORE_CASE).containsMatchIn(name) -> DigitalCamera.CONTAX_N
    Regex("hasselblad|哈苏", RegexOption.IGNORE_CASE).containsMatchIn(name) -> DigitalCamera.HASSELBLAD
    Regex("m9", RegexOption.IGNORE_CASE).containsMatchIn(name) -> DigitalCamera.M9
    Regex("5d", RegexOption.IGNORE_CASE).containsMatchIn(name) -> DigitalCamera.EOS5D2
    Regex("fuji|富士|acros|classic.?ch|classic.?neg|nostalgic|provia|velvia|eterna", RegexOption.IGNORE_CASE).containsMatchIn(name) -> DigitalCamera.X100VI
    else -> null
}

data class InputBasis(val description: String, val needsAdapter: Boolean) {
    companion object {
        fun inspect(name: String, header: String): InputBasis {
            val tag = Regex("#\\s*LUMIXPHOTOSTYLE\\s+(\\w+)", RegexOption.IGNORE_CASE)
                .find(header)?.groupValues?.get(1)?.uppercase()
            val declared = Regex("^\\s*#\\s*INPUT[_ ]?(?:GAMMA|PROFILE|COLORSPACE|COLOURSPACE)(?:\\s*[:=]\\s*|\\s+)([^\\r\\n]+)$",
                setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)).findAll(header).joinToString(" ") { it.groupValues[1] }
            val specialized = declared.contains("log", true) || Regex("cinelike|cne|linear|hlg|st.?2084|\\bpq\\b|portrait",
                RegexOption.IGNORE_CASE).containsMatchIn(declared)
            return when {
                specialized -> InputBasis("声明了 Log 或专用输入基底，需要适配", true)
                tag == "VLOG" || Regex("v[-_ ]?log|f[-_ ]?log|s[-_ ]?log|n[-_ ]?log|d[-_ ]?log|canon[-_ ]?log|logc", RegexOption.IGNORE_CASE).containsMatchIn(name) -> InputBasis("Log 基底，需要输入适配", true)
                tag == "CNED2" -> InputBasis("松下 Cinelike D2 基底，需要输入适配", true)
                tag == "PORT" -> InputBasis("松下 Portrait 基底，需要输入适配", true)
                tag != null && tag != "STD" -> InputBasis("松下 $tag 基底，需要输入适配", true)
                tag == "STD" -> InputBasis("松下 Standard 基底，手机上作为风格试用", false)
                Regex("#INPUTGAMMA\\s+sRGB", RegexOption.IGNORE_CASE).containsMatchIn(header) -> InputBasis("sRGB 基底", false)
                else -> InputBasis("输入基底未核实，请先试拍", false)
            }
        }
    }
}
