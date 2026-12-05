package com.filmritual.camera

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class FeedbackMuteNativeTest {
    private fun queue(feedback: Feedback)=Feedback::class.java.getDeclaredField("output").apply{isAccessible=true}.get(feedback) as ExecutorService
    @Suppress("UNCHECKED_CAST")
    private fun tracks(feedback: Feedback)=Feedback::class.java.getDeclaredField("tracks").apply{isAccessible=true}.get(feedback) as MutableMap<String,AudioTrack>
    @Test fun muteBlocksEveryMechanicalSoundEvenWhenAuditionRequestsAudio() {
        val feedback=Feedback(InstrumentationRegistry.getInstrumentation().targetContext)
        val queue=queue(feedback)
        try {
            feedback.audioEnabled=false
            feedback.exposed(Shutter.FM2,false,true);feedback.wind(Advance.NIKON,false,true)
            feedback.ratchet(Advance.NIKON,false,true);feedback.detent(DialStyle.BLACK,false,true)
            feedback.exposureDetent(1f,false,true)
            queue.submit{}.get(5,TimeUnit.SECONDS)
            assertTrue("Muted requests must not even create an AudioTrack",tracks(feedback).isEmpty())
        }finally{feedback.close();assertTrue(queue.awaitTermination(5,TimeUnit.SECONDS))}
    }
    @Test fun muteImmediatelyStopsAnActiveTrackAndUnmuteDoesNotResumeIt() {
        val feedback=Feedback(InstrumentationRegistry.getInstrumentation().targetContext)
        val queue=queue(feedback)
        val samples=ByteArray(64000) // Silent PCM: this test emits no audible signal.
        val track=AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(32000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(samples.size).build()
        tracks(feedback)["silent-fixture"]=track
        try {
            assertEquals(samples.size,track.write(samples,0,samples.size));track.setVolume(0f);track.play()
            assertEquals(AudioTrack.PLAYSTATE_PLAYING,track.playState)
            feedback.audioEnabled=false;assertEquals(AudioTrack.PLAYSTATE_STOPPED,track.playState)
            feedback.audioEnabled=true;assertEquals(AudioTrack.PLAYSTATE_STOPPED,track.playState)
        }finally{feedback.close();assertTrue(queue.awaitTermination(5,TimeUnit.SECONDS))}
    }
}
