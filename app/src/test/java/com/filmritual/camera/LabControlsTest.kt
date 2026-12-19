package com.filmritual.camera

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="zh-rCN-w360dp-h760dp-xhdpi")
class LabControlsTest {
    @get:Rule val compose=createAndroidComposeRule<MainActivity>()

    @Test fun lockingRerollAndRemovingAreIndependentOnNarrowScreens() {
        val app = compose.activity
        compose.runOnIdle { app.setContent {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                LabPanel(UiLanguage.ZH,app.lab,app.frameSeed,app::changeLab,1f,{})
            }
        } }
        fun tap(label: String) { compose.onNodeWithText(label).performScrollTo().performClick() }
        tap("片边漏光")
        tap("片角亮斑")
        tap("左")
        tap("单处")
        tap("逐张随机")
        compose.runOnIdle {
            assertEquals(app.frameSeed,app.lab.fixed)
            val marks=app.currentRender().finish.marks(789)
            assertEquals(12,marks.size)
            assertEquals(1f,marks[0],0f)
            assertEquals(0f,marks[1],0f)
        }
        val original=app.lab
        tap("颗粒")
        tap("换一组颗粒")
        compose.runOnIdle {
            assertNotEquals(original.grainKey,app.lab.grainKey)
            assertArrayEquals(original.marks(1),app.lab.marks(1),0f)
        }
        tap("冲洗缺陷")
        tap("移除此项")
        compose.runOnIdle { assertFalse(app.lab.active) }
        tap("已锁定")
        tap("随机组合")
        compose.runOnIdle {
            assertNull(app.lab.fixed)
            assertTrue(app.lab.automatic)
            assertTrue(app.currentRender().finish.active)
        }
    }
}
