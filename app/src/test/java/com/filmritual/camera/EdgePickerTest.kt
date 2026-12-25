package com.filmritual.camera

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w320dp-h640dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EdgePickerTest {
    @get:Rule val compose = createComposeRule()

    @Test fun switchStylesAndReturnToAutoWithoutChangingTheStock() {
        var film by mutableStateOf(Film.EKTAR)
        var style by mutableStateOf(EdgeStyle.AUTO)
        var override by mutableStateOf<FrameType?>(null)
        compose.setContent {
            val resolved = override ?: FrameType.FILM
            Column {
                FramePicker(UiLanguage.ZH, override, resolved) { override = it }
                if (resolved == FrameType.FILM) EdgePicker(UiLanguage.ZH, film, style) { style = it }
            }
        }
        compose.onNodeWithTag("edge-AUTO").assertIsSelected()
        compose.onNodeWithTag("edge-CINEMA").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithText("KODAK EKTAR 100", substring = true).assertExists()
        compose.onNodeWithText("无边框").performScrollTo().performClick()
        compose.onNodeWithTag("edge-CINEMA").assertDoesNotExist()
        compose.onNodeWithText("自动").performClick()
        compose.onNodeWithTag("edge-AUTO").performScrollTo().performClick()
        compose.runOnIdle { film = Film.DELTA100 }
        compose.onNodeWithText("ILFORD DELTA 100", substring = true).assertExists()
        compose.runOnIdle {
            assertNull(override)
            assertEquals(EdgeStyle.AUTO, style)
        }
    }
}
