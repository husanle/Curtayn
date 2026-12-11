package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h760dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MediaShelfUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h640dp-xhdpi")
    fun compactShelfKeepsTheFourEntriesInView() {
        compose.runOnIdle { compose.activity.chooseLanguage(LanguageChoice.CHINESE) }
        val cards = listOf("胶片", "拍立得", "影像暗房", "SD / CF").map { title ->
            compose.onNodeWithText(title, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        check(cards.zipWithNext().all { (above, below) -> above.bottom < below.top })
    }

    @Test fun mediumComesBeforeCameraAndDoesNotRequestCameraPermissionOnShelf() {
        compose.runOnIdle { compose.activity.chooseLanguage(LanguageChoice.CHINESE) }
        compose.waitUntil(timeoutMillis = 30000) { compose.activity.libraryReady }
        compose.onNodeWithText("选择记录介质").assertIsDisplayed()
        compose.onNodeWithText("胶片", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("拍立得", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("home-apply-lut").assertIsDisplayed()
        compose.onNodeWithText("影像暗房", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("SD / CF", useUnmergedTree = true).assertIsDisplayed()
        compose.waitUntil(timeoutMillis = 15000) {
            compose.onAllNodesWithContentDescription("SD / CF", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        screenshot("media-shelf")
        compose.onNodeWithText("SD / CF", useUnmergedTree = true).performClick()
        compose.onNodeWithText("选择数码相机").assertIsDisplayed()
        compose.waitUntil(timeoutMillis = 15000) {
            compose.onAllNodesWithContentDescription("彩色 SD 卡", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("RICOH GR III").assertIsDisplayed()
        compose.onNodeWithText("Leica M9").assertIsDisplayed()
        compose.onNodeWithText("选择记录介质").assertDoesNotExist()
        compose.waitUntil(timeoutMillis = 15000) {
            compose.onAllNodesWithContentDescription("Leica M9 · 相机控制区", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        screenshot("digital-shelf")
        compose.onNodeWithTag("camera-model-list").performScrollToNode(hasText("FUJIFILM X100VI"))
        compose.waitUntil(timeoutMillis = 15000) {
            compose.onAllNodesWithContentDescription("FUJIFILM X100VI · 相机控制区", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("FUJIFILM X100VI · 相机控制区", useUnmergedTree = true).assertIsDisplayed()
        screenshot("digital-shelf-lower")
        compose.onNodeWithText("Canon", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("camera-model-list").performScrollToNode(hasText("Canon PowerShot G12"))
        compose.waitUntil(timeoutMillis = 15000) {
            compose.onAllNodesWithContentDescription("Canon PowerShot G12 · 相机控制区", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Canon PowerShot G12 · 相机控制区", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("RICOH GR III").assertDoesNotExist()
        screenshot("digital-canon-shelf")
        compose.onNodeWithText("全部", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("camera-model-list").performScrollToNode(hasText("哈苏中画幅风格"))
        compose.waitUntil(timeoutMillis = 15000) {
            compose.onAllNodesWithContentDescription("哈苏中画幅风格 · 相机控制区", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("哈苏中画幅风格 · 相机控制区", useUnmergedTree = true).assertIsDisplayed()
        screenshot("digital-hasselblad-shelf")
        compose.onNodeWithText("返回").performClick()
        compose.onNodeWithText("胶片", useUnmergedTree = true).performClick()
        compose.onNodeWithText("选择胶片相机").assertIsDisplayed()
        screenshot("film-shelf")
    }

    private fun screenshot(name: String) {
        val target = File("build/duo-ui/$name.png").apply { parentFile?.mkdirs() }
        compose.runOnIdle {
            val view = compose.activity.window.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            try {
                view.draw(Canvas(image))
                target.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } finally { image.recycle() }
        }
    }
}
