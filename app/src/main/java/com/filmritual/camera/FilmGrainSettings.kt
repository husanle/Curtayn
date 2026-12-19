package com.filmritual.camera

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
internal fun FilmIsoSettings(app: MainActivity) {
    var showStops by remember { mutableStateOf(false) }
    val iso = app.filmIso
    val enabled = app.canAdjustIso
    Column(Modifier.fillMaxWidth().testTag("iso-settings")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton({ app.stepIso(-1) }, Modifier.testTag("iso-down"), enabled && iso > isoStops.first()) {
                FilmText("−", color = brass, fontSize = 20.sp)
            }
            TextButton({ showStops = true }, Modifier.testTag("iso-current").weight(1f), enabled) {
                FilmText("ISO $iso ▾", color = brass, fontFamily = mono, fontSize = 15.sp)
            }
            TextButton({ app.stepIso(1) }, Modifier.testTag("iso-up"), enabled && iso < isoStops.last()) {
                FilmText("+", color = brass, fontSize = 20.sp)
            }
        }
        if (!enabled && app.picker != null) {
            FilmText(if (app.uiLanguage == UiLanguage.ZH) "请先完成选卷" else "Finish choosing a film first.", color = muted)
        }
    }
    if (showStops) IsoDialog(app) { showStops = false }
}

@Composable
internal fun GrainOffAction(app: MainActivity) {
    if (app.rollGrainAmount == 0f) {
        TextButton({ app.adjustLabGrain(1f) }, Modifier.testTag("iso-enable-grain"), app.canAdjustIso) {
            FilmText(if (app.uiLanguage == UiLanguage.ZH) "颗粒已关闭 · 点此开启" else "Grain off · Tap to enable", color = brass)
        }
    }
}

@Composable
internal fun FilmGrainSettings(app: MainActivity) {
    val amount = app.rollGrainAmount
    Row(Modifier.fillMaxWidth().padding(top=10.dp),horizontalArrangement=Arrangement.SpaceBetween) {
        FilmText("胶片颗粒强度",color=paper,fontSize=13.sp)
        FilmText("${(amount*100).roundToInt()}%",color=brass,fontSize=12.sp)
    }
    Slider(amount,app::adjustLabGrain,Modifier.testTag("iso-grain"),valueRange=0f..app.labGrainLimit,enabled=app.canAdjustIso)
    GrainOffAction(app)
    FilmText(if (app.uiLanguage == UiLanguage.ZH) "ISO 越高，颗粒越粗。亮度由曝光补偿调节。"
        else "Higher ISO increases grain. Use exposure compensation for brightness.", color = muted, fontSize = 12.sp)
}
