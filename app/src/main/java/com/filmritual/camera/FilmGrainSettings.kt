package com.filmritual.camera

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
internal fun FilmGrainSettings(app: MainActivity) {
    Row(Modifier.fillMaxWidth().padding(top=10.dp),horizontalArrangement=Arrangement.SpaceBetween) {
        FilmText("胶片颗粒强度",color=paper,fontSize=13.sp)
        FilmText("${(app.filmGrainAmount*100).roundToInt()}%",color=brass,fontSize=12.sp)
    }
    Slider(app.filmGrainAmount,app::changeFilmGrainAmount,valueRange=0f..2f,enabled=!app.exposureControlBusy)
    FilmText("ISO 拨盘改变颗粒的粗细与密度；这里调整整体强度。",color=muted,fontSize=12.sp)
}
