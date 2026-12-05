package com.filmritual.camera

import java.util.concurrent.atomic.AtomicReference

/** A mute invalidates queued requests, including callers that captured an older setting. */
internal class SoundGate(initiallyEnabled: Boolean=true) {
    private data class State(val enabled: Boolean,val generation: Long)
    private val state=AtomicReference(State(initiallyEnabled,0))
    val enabled get()=state.get().enabled
    fun setEnabled(enabled: Boolean): Boolean {
        while(true) {
            val before=state.get()
            if(before.enabled==enabled)return false
            if(state.compareAndSet(before,State(enabled,before.generation+1)))return true
        }
    }
    fun ticket(): Long?=state.get().takeIf{it.enabled}?.generation
    fun accepts(ticket: Long): Boolean=state.get().let{it.enabled && it.generation==ticket}
}
