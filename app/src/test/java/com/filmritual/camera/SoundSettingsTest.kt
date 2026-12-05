package com.filmritual.camera

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class SoundSettingsTest {
    @Test fun persistedMuteAndTheSettingsSwitchReachTheAudioPlayer() {
        val context=ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("film-ritual",Context.MODE_PRIVATE).edit().putBoolean("audio",false).commit()
        val controller=Robolectric.buildActivity(MainActivity::class.java).setup()
        try {
            val activity=controller.get()
            val feedback=MainActivity::class.java.getDeclaredField("feedback").apply{isAccessible=true}.get(activity) as Feedback
            assertFalse(activity.audio);assertFalse(feedback.audioEnabled)
            activity.hearShutter();activity.hearDial()
            assertFalse("Audition actions must not override mute",feedback.audioEnabled)
            activity.toggleAudio(true);assertTrue(feedback.audioEnabled)
            activity.toggleAudio(false);assertFalse(feedback.audioEnabled)
        }finally{controller.pause().stop().destroy()}
    }
}
