package com.filmritual.camera

import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlbumDirectoryTest {
    @Test fun xiaomiDuoNeverUsesTheOldK80CubeFolderOrStandardDuoFolder() {
        val originalFolders = mapOf("com.filmritual.camera.duo" to "Pictures/Curtayn Duo",
            "com.filmritual.camera.cube" to "Pictures/Curtayn CUBE",
            "org.codeaurora.snapcam" to "Pictures/Curtayn Duo Xiaomi",
            "org.codeaurora.snapcam.dev" to "Pictures/Curtayn Duo Xiaomi")
        for ((pkg, folder) in originalFolders) {
            val context = object : ContextWrapper(ApplicationProvider.getApplicationContext()) {
                override fun getPackageName() = pkg
            }
            assertEquals(folder, curtaynPhotoDirectory(context))
            assertEquals(folder == "Pictures/Curtayn Duo Xiaomi", context.isDuoXiaomi)
        }
    }
}
