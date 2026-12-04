package com.filmritual.camera

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QuickSetupsTest {
    @Test fun fourNamedSlotsCanOverwriteRenameAndClearWithoutSharingMutableSettings() {
        val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("quick-test", 0).apply { edit().clear().commit() }
        val library = QuickSetupLibrary(prefs)
        assertEquals(List<QuickSetup?>(4) { null }, library.slots)
        val fields = mutableMapOf("automatic" to "false", "iso" to "400")
        val setup = QuickSetup("  Street  ", RecordingMedium.FILM, Shutter.FM2.name, Film.EKTAR.key, fields)
        for (i in 0..3) library.save(i, setup.copy(name = "C${i + 1}"))
        fields["iso"] = "800"
        library.save(0, setup.copy(name = "Night"))
        library.rename(1, "Travel")
        library.clear(2)
        val restored = QuickSetupLibrary(prefs)
        assertEquals("Night", restored.slots[0]?.name)
        assertEquals("800", restored.slots[0]?.settings?.get("iso"))
        assertEquals("Travel", restored.slots[1]?.name)
        assertEquals("400", restored.slots[1]?.settings?.get("iso"))
        assertNull(restored.slots[2]); assertEquals("C4", restored.slots[3]?.name)
        prefs.edit().putString("quick-setups-v1", "[{\"medium\":\"INVALID\"}]").commit()
        assertEquals(List<QuickSetup?>(4) { null }, QuickSetupLibrary(prefs).slots)
    }
}
