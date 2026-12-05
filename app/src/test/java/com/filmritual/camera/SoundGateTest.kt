package com.filmritual.camera

import org.junit.Assert.*
import org.junit.Test

class SoundGateTest {
    @Test fun muteCancelsAlreadyQueuedSoundAndCapturedTrueCannotOverrideIt() {
        val gate=SoundGate();val queued=gate.ticket()!!
        gate.setEnabled(false)
        assertNull(gate.ticket());assertFalse(gate.accepts(queued))
    }
    @Test fun turningSoundBackOnDoesNotReplayOldShutterOrDetentRequests() {
        val gate=SoundGate();val before=gate.ticket()!!
        gate.setEnabled(false);gate.setEnabled(true)
        assertFalse(gate.accepts(before));assertTrue(gate.accepts(gate.ticket()!!))
    }
    @Test fun restoringAnAlreadyEnabledSettingDoesNotCancelCurrentPlayback() {
        val gate=SoundGate();val ticket=gate.ticket()!!
        assertFalse(gate.setEnabled(true));assertTrue(gate.accepts(ticket))
    }
}
