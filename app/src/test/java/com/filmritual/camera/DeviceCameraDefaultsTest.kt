package com.filmritual.camera

import android.content.Context
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DeviceCameraDefaultsTest {
    private val preferences = RuntimeEnvironment.getApplication().getSharedPreferences("lens-defaults", Context.MODE_PRIVATE)
    private val normalPackage = "com.filmritual.camera.cube"

    @Test fun firstRunAndUpgradeWithoutAnExplicitChoiceUseCompatibilityForX300Ultra() {
        assertFalse(preferences.contains("compatibleZoom"))
        for (model in listOf("V2547A", "V2547DA", "vivo X300 Ultra", "X300_Ultra", "X300U")) {
            assertTrue(model, loadCompatibleLensSwitching(preferences, "vivo", "vivo", model, normalPackage))
            assertTrue(model, loadCompatibleLensSwitching(preferences, "vivo", "vivo", model, "com.filmritual.camera.duo"))
        }
        assertTrue(loadCompatibleLensSwitching(preferences, "Other", "vivo", "V2547A", normalPackage))
        assertFalse("Loading a default must not silently save a manual override", preferences.contains("compatibleZoom"))
    }
    @Test fun savedOnAndOffChoicesSurviveDevicePolicyChanges() {
        preferences.edit().putBoolean("compatibleZoom", false).commit()
        assertFalse(loadCompatibleLensSwitching(preferences, "vivo", "vivo", "V2547A", normalPackage))
        preferences.edit().putBoolean("compatibleZoom", true).commit()
        assertTrue(loadCompatibleLensSwitching(preferences, "Other", "Other", "Unrecognized", normalPackage))
    }
    @Test fun otherModelsAndBrandsKeepTheirExistingDefaults() {
        assertFalse(loadCompatibleLensSwitching(preferences, "vivo", "vivo", "V2502A", normalPackage))
        assertFalse(loadCompatibleLensSwitching(preferences, "vivo", "vivo", "X300 Pro", normalPackage))
        assertFalse(loadCompatibleLensSwitching(preferences, "OPPO", "OPPO", "V2547A", normalPackage))
        assertFalse(loadCompatibleLensSwitching(preferences, "Samsung", "Samsung", "SM-S9380", normalPackage))
    }
    @Test fun xiaomiNormalDefaultAndK80ExperimentalDefaultArePreserved() {
        assertTrue(loadCompatibleLensSwitching(preferences, "Xiaomi", "Redmi", "24117RK2CC", normalPackage))
        assertFalse(loadCompatibleLensSwitching(preferences, "Xiaomi", "Redmi", "24117RK2CC", "org.codeaurora.snapcam"))
        preferences.edit().putBoolean("compatibleZoom", true).commit()
        assertTrue(loadCompatibleLensSwitching(preferences, "Xiaomi", "Redmi", "24117RK2CC", "org.codeaurora.snapcam"))
    }
}
