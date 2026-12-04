package com.filmritual.camera

import android.content.Context
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CameraWorkflowTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    @Test fun physicalVolumeReleaseFiresOnceAndRespectsManualReadinessAndDialogs() {
        var visible = true; var ready = true; var focused = 0; var shots = 0
        val control = VolumeShutter({ visible }, { ready }, { focused++ }, { shots++ })
        val up = KeyEvent.KEYCODE_VOLUME_UP
        fun event(action: Int, repeat: Int = 0, flags: Int = 0) = KeyEvent(1, 2, action, up, repeat, 0, 0, 0, flags)
        assertTrue(control.handle(event(KeyEvent.ACTION_DOWN)))
        control.handle(event(KeyEvent.ACTION_DOWN, 3))
        control.handle(event(KeyEvent.ACTION_UP)); control.handle(event(KeyEvent.ACTION_UP))
        assertEquals(1, focused); assertEquals(1, shots)
        ready = false; control.handle(event(KeyEvent.ACTION_DOWN)); ready = true
        control.handle(event(KeyEvent.ACTION_UP)); assertEquals(1, shots)
        control.handle(event(KeyEvent.ACTION_DOWN)); control.handle(event(KeyEvent.ACTION_UP, flags = KeyEvent.FLAG_CANCELED))
        assertEquals(1, shots)
        control.handle(event(KeyEvent.ACTION_DOWN)); visible = false
        assertFalse(control.handle(event(KeyEvent.ACTION_UP))); visible = true
        control.handle(event(KeyEvent.ACTION_UP)); assertEquals(1, shots)
        assertFalse(control.handle(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)))
    }
    @Test fun lookArrangementPersistsStarsUsageAndCustomOrderWithoutLosingNewLooks() {
        val prefs = context.getSharedPreferences("arrangement-test", 0).apply { edit().clear().commit() }
        val a = LookArrangement(prefs)
        val known = listOf("a", "b", "c")
        a.toggleStar("c"); assertEquals(listOf("c", "a", "b"), a.sort(known) { it })
        a.used("b"); a.used("b"); a.choose(LookOrder.FREQUENT, known)
        assertEquals(listOf("b", "c", "a"), a.sort(known) { it })
        a.move("a", -1, known); assertEquals(listOf("b", "a", "c"), a.sort(known) { it })
        a.first("c", known)
        val restored = LookArrangement(prefs)
        assertEquals(listOf("c", "b", "a", "new"), restored.sort(known + "new") { it })
        assertEquals(listOf("c", "a"), restored.sort(listOf("a", "c")) { it })
        restored.choose(LookOrder.ORIGINAL, known); assertEquals(known, restored.sort(known) { it })
        prefs.edit().putString("look-organization-v1", "broken").commit()
        assertEquals(LookOrganization(), LookArrangement(prefs).state)
    }
}
