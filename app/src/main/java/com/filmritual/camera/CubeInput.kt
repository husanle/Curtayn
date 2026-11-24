package com.filmritual.camera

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
