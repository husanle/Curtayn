package com.filmritual.camera

import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Exercise the real dialog window, including focus changes between its text fields. */
@RunWith(AndroidJUnit4::class)
class PhotoIdentityUiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private fun nodes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> = buildList {
        add(root)
        for (i in 0 until root.childCount) root.getChild(i)?.let { addAll(nodes(it)) }
    }
    private fun find(description: String, select: (List<AccessibilityNodeInfo>) -> AccessibilityNodeInfo?): AccessibilityNodeInfo {
        val deadline = SystemClock.elapsedRealtime() + 7000
        while (SystemClock.elapsedRealtime() < deadline) {
            SystemClock.sleep(120)
            val root = instrumentation.uiAutomation.rootInActiveWindow ?: continue
            select(nodes(root))?.let { return it }
        }
        throw AssertionError("Missing $description")
    }
    private fun label(text: String): AccessibilityNodeInfo =
        find(text) { all -> all.firstOrNull { it.text?.toString() == text } }
    private fun button(text: String): AccessibilityNodeInfo =
        generateSequence(label(text)) { it.parent }.first { it.isClickable }
    private fun tap(text: String) {
        assertTrue(button(text).performAction(AccessibilityNodeInfo.ACTION_CLICK))
        SystemClock.sleep(300)
    }
    private fun model(text: String) {
        val field = find("Model") { all -> all.filter { it.isEditable }.getOrNull(1) }
        assertTrue(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }))
        SystemClock.sleep(300)
    }
    @Test fun editCancelRestoreAndValidate() {
        assumeTrue(Build.HARDWARE.startsWith("ranchu") || Build.HARDWARE.startsWith("goldfish"))
        val old = PhotoIdentity.load(context)
        try {
            PhotoIdentity().save(context)
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                var zh = false
                scenario.onActivity { app ->
                    zh = app.uiLanguage == UiLanguage.ZH
                    app.setContent {
                        MaterialTheme {
                            CompositionLocalProvider(LocalSettings provides true) { PhotoIdentitySettings(app) }
                        }
                    }
                }
                val row = if (zh) "水印机型" else "Watermark camera"
                val save = if (zh) "保存" else "Save"
                tap(row)
                model("魅族")
                assertFalse(label(save).isEnabled && generateSequence(label(save)) { it.parent }.any { it.isClickable && it.isEnabled })
                model("MEIZU 22")
                tap(save)
                label("MEIZU 22")
                assertEquals("MEIZU 22",PhotoIdentity.load(context).model)
                tap(row)
                model("Another label")
                tap(if (zh) "取消" else "Cancel")
                label("MEIZU 22")
                tap(row)
                tap(if (zh) "恢复设备默认" else "Restore defaults")
                tap(save)
                assertEquals(PhotoIdentity(),PhotoIdentity.load(context))
            }
        } finally { old.save(context) }
    }
}
