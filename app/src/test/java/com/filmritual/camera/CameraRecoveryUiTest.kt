package com.filmritual.camera

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp-xhdpi")
class CameraRecoveryUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun stalledLensOffersCancelThenManualReconnectAndMainOnlyDisablesTests() {
        var cancelled = 0; var reconnected = 0
        val state = mutableStateOf(CameraState(switching = true, message = "正在打开镜头…"))
        compose.setContent { CameraRecoveryOverlay(state.value, true, false, {}, { cancelled++ }, { reconnected++ }) }
        compose.onNodeWithTag("cancel-lens-switch").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, cancelled); state.value = CameraState(message = "预览停止，请重新连接相机") }
        compose.onNodeWithTag("reconnect-camera").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, reconnected); state.value = CameraState(ready = true) }
        compose.onNodeWithTag("camera-recovery").assertDoesNotExist()
    }
}
