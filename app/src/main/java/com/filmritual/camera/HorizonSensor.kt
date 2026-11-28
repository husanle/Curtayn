package com.filmritual.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.round

internal data class HorizonReading(val angle: Float, val error: Float) {
    val aligned get() = abs(error) <= 1f
}

/** Gravity projected into display coordinates; a flat phone has no reliable horizon. */
internal fun horizonReading(x: Float, y: Float, displayRotation: Int = 0): HorizonReading? {
    if (!x.isFinite() || !y.isFinite() || hypot(x, y) < 2.5f) return null
    val (sx, sy) = when (displayRotation) { 1 -> y to -x; 2 -> -x to -y; 3 -> -y to x; else -> x to y }
    val angle = Math.toDegrees(atan2(sx.toDouble(), sy.toDouble())).toFloat()
    return HorizonReading(angle, angle - round(angle / 90f) * 90f)
}

internal class HorizonSensor(context: Context, private val rotation: () -> Int,
    private val onChange: (HorizonReading?) -> Unit) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val sensor = manager.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var registered = false
    private var initialized = false
    private var x = 0f; private var y = 0f
    fun start() {
        if (!registered) registered = sensor?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) } ?: false
        if (!registered) onChange(null)
    }
    fun stop() { manager.unregisterListener(this); registered = false; initialized = false; onChange(null) }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    override fun onSensorChanged(event: SensorEvent) {
        val weight = if (!initialized) 1f else if (event.sensor.type == Sensor.TYPE_GRAVITY) .45f else .18f
        x += (event.values[0] - x) * weight; y += (event.values[1] - y) * weight
        initialized = true
        onChange(horizonReading(x, y, rotation()))
    }
}
