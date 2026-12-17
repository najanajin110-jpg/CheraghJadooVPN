package com.quantorix.app

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalPqMessageLabTest {
    @Test fun mlKemAndAesGcmRoundTripRestoresMessage() {
        val text = "QUANTORIX local test"
        val result = LocalPqMessageLab.roundTrip(text)
        assertEquals(text, result.recovered)
        assertEquals(16, result.ciphertextBytes - text.toByteArray().size)
    }
}
