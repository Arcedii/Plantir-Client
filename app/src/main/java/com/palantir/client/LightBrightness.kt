package com.palantir.client

import android.app.Activity
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.WindowManager
import kotlin.math.ln

class LightBrightness(private val activity: Activity) : SensorEventListener {
    private val sensorManager = activity.getSystemService(SensorManager::class.java)
    private val lightSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)
    private var smoothed = 0.45f
    private var running = false

    val available: Boolean
        get() = lightSensor != null

    fun start() {
        if (running || lightSensor == null || sensorManager == null) return
        running = true
        sensorManager.registerListener(this, lightSensor, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        if (!running) return
        running = false
        sensorManager?.unregisterListener(this)
        activity.window.attributes = activity.window.attributes.apply {
            screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val lux = event?.values?.firstOrNull() ?: return
        val target = luxToBrightness(lux)
        smoothed = (smoothed * 0.82f) + (target * 0.18f)
        activity.window.attributes = activity.window.attributes.apply {
            screenBrightness = smoothed.coerceIn(MIN_BRIGHTNESS, 1f)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        private const val MIN_BRIGHTNESS = 0.06f

        fun luxToBrightness(lux: Float): Float {
            val safe = lux.coerceIn(0f, 12_000f)
            val curve = ln(safe + 1f) / ln(12_001f)
            return (MIN_BRIGHTNESS + curve * (1f - MIN_BRIGHTNESS)).coerceIn(MIN_BRIGHTNESS, 1f)
        }
    }
}
