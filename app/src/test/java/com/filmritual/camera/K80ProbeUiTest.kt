package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h760dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class K80ProbeUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun missingWideIsDisabledAndARealCandidateCanBeTested() {
        compose.waitUntil(timeoutMillis = 30000) { compose.activity.libraryReady }
        val state = mutableStateOf(CameraState(ready = true, current = 25, available = setOf(25),
            visibility = CameraVisibility(true, setOf("0", "1"), setOf("0"), emptySet(), 25)))
        var chosen: Int? = null
        var shared = false
        var copied = false
        compose.runOnIdle {
            compose.activity.chooseLanguage(LanguageChoice.CHINESE)
            compose.activity.setContent { MaterialTheme { Column(Modifier.fillMaxSize().background(ink)) {
                K80ProbePanel(state.value, true, false, onTest = {
                    chosen = it; state.value = state.value.copy(current = it)
                }, onRescan = {}, onCopy = { copied = true }, onShare = { shared = true })
            } } }
        }
        compose.onNodeWithText("仍只检测到主摄").assertIsDisplayed()
        compose.onNodeWithTag("k80-test-wide").assertIsNotEnabled()
        compose.onNodeWithText("复制结果").performClick()
        compose.onNodeWithText("分享报告").performClick()
        compose.runOnIdle {
            assertTrue(copied && shared)
            state.value = state.value.copy(available = setOf(16, 25))
        }
        compose.onNodeWithText("发现超广角候选，可以点击测试").assertIsDisplayed()
        compose.onNodeWithTag("k80-test-wide").assertIsEnabled().performClick()
        compose.onNodeWithText("已选超广角候选，请确认画面变宽").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(16, chosen)
            val view = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            File("build/k80-ui/probe-panel.png").apply { parentFile!!.mkdirs() }.outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            bitmap.recycle()
        }
    }
}
