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
    private var pcPercent: Int = -1

    val available: Boolean
        get() = lightSensor != null

    fun start() {
        if (pcPercent >= 0) {
            applyWindowBrightness(percentToBrightness(pcPercent))
            return
        }
        if (running || lightSensor == null || sensorManager == null) return
        running = true
        sensorManager.registerListener(this, lightSensor, SensorManager.SENSOR_DELAY_UI)
    }

    fun pauseForSleep() {
        if (running) {
            running = false
            sensorManager?.unregisterListener(this)
        }
        pcPercent = -1
        applyWindowBrightness(0.02f)
    }

    fun stop() {
        if (running) {
            running = false
            sensorManager?.unregisterListener(this)
        }
        pcPercent = -1
        activity.window.attributes = activity.window.attributes.apply {
            screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
    }

    fun applyPcPercent(percent: Int) {
        if (percent < 0) {
            if (pcPercent >= 0) {
                pcPercent = -1
                start()
            }
            return
        }
        pcPercent = percent.coerceIn(0, 100)
        if (running) {
            running = false
            sensorManager?.unregisterListener(this)
        }
        applyWindowBrightness(percentToBrightness(pcPercent))
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (pcPercent >= 0) return
        val lux = event?.values?.firstOrNull() ?: return
        val target = luxToBrightness(lux)
        smoothed = (smoothed * 0.82f) + (target * 0.18f)
        applyWindowBrightness(smoothed.coerceIn(MIN_BRIGHTNESS, 1f))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun applyWindowBrightness(value: Float) {
        activity.window.attributes = activity.window.attributes.apply {
            screenBrightness = value.coerceIn(MIN_BRIGHTNESS, 1f)
        }
    }

    companion object {
        private const val MIN_BRIGHTNESS = 0.06f

        fun percentToBrightness(percent: Int): Float {
            val ratio = percent.coerceIn(0, 100) / 100f
            return (MIN_BRIGHTNESS + ratio * (1f - MIN_BRIGHTNESS)).coerceIn(MIN_BRIGHTNESS, 1f)
        }

        fun luxToBrightness(lux: Float): Float {
            val safe = lux.coerceIn(0f, 12_000f)
            val curve = ln(safe + 1f) / ln(12_001f)
            return (MIN_BRIGHTNESS + curve * (1f - MIN_BRIGHTNESS)).coerceIn(MIN_BRIGHTNESS, 1f)
        }
    }
}
