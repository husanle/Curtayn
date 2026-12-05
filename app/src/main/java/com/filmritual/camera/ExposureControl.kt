package com.filmritual.camera

import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp

@Composable
internal fun MountedExposureDial(app: MainActivity, modifier: Modifier, innerFraction: Float = 0f,
    embeddedArtwork: Boolean = false) {
    Box(modifier) {
        if (!embeddedArtwork) Canvas(Modifier.fillMaxSize()) {
            drawIntoCanvas { output ->
                val c=output.nativeCanvas; val w=size.minDimension;val x=size.width/2;val y=size.height/2
                // A fixed installation collar and recessed seam belong to the body, not the rotating face.
                val path=Path().apply { fillType=Path.FillType.EVEN_ODD
                    addCircle(x,y,w*.497f,Path.Direction.CW);addCircle(x,y,w*.477f,Path.Direction.CW) }
                val dark=app.exposureDesign.ink and 0xffffff > 0x888888
                val p=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader=LinearGradient(x-w*.4f,y-w*.5f,x+w*.4f,y+w*.5f,
                        if(dark) intArrayOf(0xff93948b.toInt(),0xff363933.toInt(),0xff0a0c09.toInt(),0xff51564b.toInt())
                        else intArrayOf(0xfff1f0e3.toInt(),0xff9a9d92.toInt(),0xff383c34.toInt(),0xffb3b6a8.toInt()),null,Shader.TileMode.CLAMP)
                }
                c.drawPath(path,p);p.shader=null;p.style=Paint.Style.STROKE;p.strokeWidth=w*.005f;p.color=0xff070907.toInt()
                c.drawCircle(x,y,w*.481f,p)
            }
        }
        ExposureDial(app.exposureBias, app.camera.exposureRange, app.exposureDesign,
            app.camera.ready && !app.exposureControlBusy && app.camera.exposureRange.supported, app::changeExposureBias,
            Modifier.fillMaxSize().then(if (embeddedArtwork) Modifier else Modifier.padding(2.dp)), innerFraction, drawBase = !embeddedArtwork)
    }
}
