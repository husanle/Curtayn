package com.filmritual.camera

/** Log/HDR encodings need a transform; ordinary camera photo styles can be tried on SDR. */
data class InputBasis(val description: String, val needsAdapter: Boolean) {
    companion object {
        private val encodedInput = Regex("log|aces.?cc|linear|hlg|st.?2084|\\bpq\\b", RegexOption.IGNORE_CASE)
        private val logName = Regex("v[-_ ]?log|f[-_ ]?log|s[-_ ]?log|n[-_ ]?log|d[-_ ]?log|canon[-_ ]?log|logc", RegexOption.IGNORE_CASE)

        fun inspect(name: String, header: String): InputBasis {
            val tag = Regex("#\\s*LUMIXPHOTOSTYLE\\s+([^\\s#]+)", RegexOption.IGNORE_CASE)
                .find(header)?.groupValues?.get(1)?.uppercase()
            val declared = Regex("^\\s*#\\s*INPUT[_ ]?(?:GAMMA|PROFILE|COLORSPACE|COLOURSPACE)(?:\\s*[:=]\\s*|\\s+)([^\\r\\n]+)$",
                setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)).findAll(header).joinToString(" ") { it.groupValues[1] }
            return when {
                encodedInput.containsMatchIn(declared) -> InputBasis("声明了 Log 或专用输入基底，需要适配", true)
                (tag != null && encodedInput.containsMatchIn(tag)) || logName.containsMatchIn(name) ->
                    InputBasis("Log 或 HDR 基底，需要输入适配", true)
                tag == "STD" -> InputBasis("松下 Standard 基底，手机上作为风格试用", false)
                tag != null -> InputBasis("松下 $tag 照片风格基底，手机上作为风格试用", false)
                declared.contains("sRGB", true) -> InputBasis("sRGB 基底", false)
                else -> InputBasis("输入基底未核实，请先试拍", false)
            }
        }

        /** Old indexes stored only this explanation, rather than the original CUBE header. */
        fun reassessStored(description: String, blocked: Boolean): InputBasis {
            val photoStyle = description.startsWith("松下 ") && !encodedInput.containsMatchIn(description) &&
                (description.contains("基底") || description.contains("Cinelike", true) || description.contains("Portrait", true))
            if (blocked && photoStyle) {
                return InputBasis(description.replace("需要输入适配", "手机上作为风格试用"), false)
            }
            return InputBasis(description, blocked)
        }
    }
}
