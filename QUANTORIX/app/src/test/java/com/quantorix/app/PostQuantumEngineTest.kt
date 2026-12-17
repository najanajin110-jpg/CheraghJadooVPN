package com.quantorix.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PostQuantumEngineTest {
    @Test fun mlKem768EncapsulationAndDecapsulationAgree() {
        val result = PostQuantumEngine.selfTest()
        assertTrue(result.passed)
        assertEquals(32, result.sharedSecretBytes)
        assertTrue(result.publicKeyBytes > 0)
        assertTrue(result.encapsulationBytes > 0)
    }
}
