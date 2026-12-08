package com.filmritual.camera

import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="zh-rCN-w360dp-h760dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsContrastUiTest {
    @get:Rule val compose=createAndroidComposeRule<MainActivity>()
    @Test fun defaultTextAndSoundLabelRenderBrightOnTheActualDarkSurface() {
        compose.runOnIdle { compose.activity.setContent {
            CurtaynTheme(darkColorScheme(surface=deck,onSurface=paper)) {
                androidx.compose.runtime.CompositionLocalProvider(LocalSettings provides true) {
                    Column(Modifier.background(deck)) {
                        FilmText("默认设置文字")
                        Toggle("声音总开关", false, {})
                        Control("成片", {}, selected = true)
                        FilmText("旧深色标签", color = ink)
                    }
                }
            }
        } }
        val bounds=listOf("默认设置文字","声音总开关","成片","旧深色标签").associateWith { compose.onNodeWithText(it).fetchSemanticsNode().boundsInWindow }
        compose.runOnIdle {
            val view=compose.activity.window.decorView
            val image=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            view.draw(Canvas(image))
            for((label,rect) in bounds) {
                var bright=0
                for(y in rect.top.toInt().coerceAtLeast(0) until rect.bottom.toInt().coerceAtMost(image.height))
                    for(x in rect.left.toInt().coerceAtLeast(0) until rect.right.toInt().coerceAtMost(image.width)) {
                        val c=image.getPixel(x,y)
                        if(Color.alpha(c)>200 && minOf(Color.red(c),Color.green(c),Color.blue(c))>178)bright++
                    }
                assertTrue("Actual rendered text must have bright readable strokes: $label",bright>20)
            }
            File("build/duo-ui/settings-contrast.png").apply{parentFile?.mkdirs()}.outputStream().use{image.compress(Bitmap.CompressFormat.PNG,100,it)}
        }
    }
}
