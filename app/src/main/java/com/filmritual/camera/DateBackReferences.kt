package com.filmritual.camera

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal fun DateBackReferenceLinks(app: MainActivity) {
    FilmText("日期背参考")
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        listOf(
            "Canon" to "https://flynngraphics.ca/wp-content/uploads/2021/01/SureShot-Tele-Brochure.pdf#page=7",
            "Nikon" to "https://cdn-10.nikon-cdn.com/pdf/manuals/archive/NiceTouchZoom.pdf",
            "Fujifilm" to "https://manuals.plus/m/c5baa0b1d51631ffe76f7119e12e407db85b7ef609d39835a8428aaf5558fc47.pdf#page=16",
            "Leica" to "https://www.cameramanuals.org/leica_pdf/leica_mini_language.pdf#page=58"
        ).forEach { (name, url) -> TextButton({ app.openUrl(url) }) { FilmText(name) } }
    }
}
