package com.quantorix.app

/**
 * Pure labels used by the sensor/radio diagnostics UI.
 * Sensor readings are intentionally handled only while the screen is visible.
 */
object SensorDiagnostics {
    fun sensorCountLabel(count: Int): String = "$count حسگر"
    fun radioStateLabel(enabled: Boolean?): String = when (enabled) {
        true -> "روشن"
        false -> "خاموش"
        null -> "در دسترس نیست"
    }
}
