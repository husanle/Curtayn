package com.filmritual.camera

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

internal val LocalSettings = staticCompositionLocalOf { false }

internal val LocalTranslator = staticCompositionLocalOf<(String) -> String> { { it } }

@Composable
internal fun FilmText(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified, fontWeight: FontWeight? = null, fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified, lineHeight: TextUnit = TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE, overflow: TextOverflow = TextOverflow.Clip, softWrap: Boolean = true) {
    val settings = LocalSettings.current
    val foreground = when {
        !settings -> color
        color == brass -> Color(0xffffd78b)
        color == muted -> Color(0xffe7e5df)
        else -> Color.White
    }
    val size = if (settings && fontSize.isSp && fontSize.value < 14f) 14.sp else fontSize
    val height = if (settings && lineHeight.isSp && lineHeight.value < 18f) 18.sp else lineHeight
    Text(LocalTranslator.current(text), modifier, color = foreground, fontSize = size, fontWeight = fontWeight,
        fontFamily = fontFamily, letterSpacing = letterSpacing, lineHeight = height, maxLines = maxLines,
        overflow = overflow, softWrap = softWrap)
}
