package com.filmritual.camera

import android.view.KeyEvent

/** Physical key presses behave like one shutter release; holding a key never repeats shots. */
internal class VolumeShutter(private val cameraVisible: () -> Boolean, private val canShoot: () -> Boolean,
    private val focus: () -> Unit, private val shoot: () -> Unit) {
    private val pressed = mutableMapOf<Int, Boolean>()
    fun reset() { pressed.clear() }
    fun handle(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_VOLUME_UP && event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        if (!cameraVisible()) { reset(); return false }
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0 && !pressed.containsKey(event.keyCode)) {
                val armed = canShoot()
                pressed[event.keyCode] = armed
                if (armed) focus()
            }
            KeyEvent.ACTION_UP -> {
                val armed = pressed.remove(event.keyCode) == true
                if (armed && !event.isCanceled && canShoot()) shoot()
            }
            else -> return false
        }
        return true
    }
}
