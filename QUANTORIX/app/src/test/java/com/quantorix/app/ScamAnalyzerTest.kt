package com.quantorix.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScamAnalyzerTest {
    @Test
    fun blankInputRequestsReview() {
        val result = ScamAnalyzer.analyze("   ")
        assertEquals("REVIEW", result.level)
        assertTrue(result.signals.isEmpty())
    }

    @Test
    fun urgencyAndCredentialRequestAreFlagged() {
        val result = ScamAnalyzer.analyze("URGENT: send your verification code immediately")
        assertEquals("REVIEW", result.level)
        assertTrue(result.signals.size >= 2)
    }

    @Test
    fun multipleIndependentSignalsProduceHighRisk() {
        val result = ScamAnalyzer.analyze(
            "URGENT: account suspended. Send your OTP and pay with gift card at https://example.invalid"
        )
        assertEquals("HIGH", result.level)
        assertTrue(result.signals.size >= 3)
    }

    @Test
    fun harmlessTextDoesNotClaimToBeSafe() {
        val result = ScamAnalyzer.analyze("Hello, hope you have a good day.")
        assertEquals("LOW", result.level)
        assertTrue(result.explanation.contains("امن‌بودن پیام را ثابت نمی‌کند"))
    }

    @Test
    fun persianSignalsAreRecognized() {
        val result = ScamAnalyzer.analyze("فوری، همین الان کد تأیید را ارسال کن")
        assertEquals("REVIEW", result.level)
        assertTrue(result.signals.isNotEmpty())
    }
}
