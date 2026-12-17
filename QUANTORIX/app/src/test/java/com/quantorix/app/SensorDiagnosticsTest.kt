package com.quantorix.app

import org.junit.Assert.assertEquals
import org.junit.Test

class SensorDiagnosticsTest {
    @Test fun sensorCountIsReported() {
        assertEquals("0 حسگر", SensorDiagnostics.sensorCountLabel(0))
        assertEquals("3 حسگر", SensorDiagnostics.sensorCountLabel(3))
    }

    @Test fun radioStateHandlesUnavailableHardware() {
        assertEquals("روشن", SensorDiagnostics.radioStateLabel(true))
        assertEquals("خاموش", SensorDiagnostics.radioStateLabel(false))
        assertEquals("در دسترس نیست", SensorDiagnostics.radioStateLabel(null))
    }
}
