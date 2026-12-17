package com.quantorix.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScamAnalyzerTest {
    @Test fun blankInputRequestsReview() {
        val result = ScamAnalyzer.analyze("   ")
        assertEquals("REVIEW", result.level)
        assertTrue(result.signals.isEmpty())
    }

    @Test fun urgencyAndCredentialRequestAreFlagged() {
        val result = ScamAnalyzer.analyze("URGENT: send your verification code immediately")
        assertEquals("REVIEW", result.level)
        assertTrue(result.signals.size >= 2)
    }

    @Test fun multipleIndependentSignalsProduceHighRisk() {
        val result = ScamAnalyzer.analyze("URGENT: account suspended. Send your OTP and pay with gift card at https://example.invalid")
        assertEquals("HIGH", result.level)
        assertTrue(result.signals.size >= 3)
    }

    @Test fun harmlessTextDoesNotClaimToBeSafe() {
        val result = ScamAnalyzer.analyze("Hello, hope you have a good day.")
        assertEquals("LOW", result.level)
        assertTrue(result.explanation.contains("امن‌بودن پیام را ثابت نمی‌کند"))
    }

    @Test fun persianSignalsAreRecognized() {
        val result = ScamAnalyzer.analyze("فوری، همین الان کد تأیید را ارسال کن")
        assertEquals("REVIEW", result.level)
        assertTrue(result.signals.isNotEmpty())
    }

    @Test fun shortenedLinksAreFlagged() {
        val result = ScamAnalyzer.analyze("برای دیدن جایزه وارد https://bit.ly/abc شو")
        assertTrue(result.signals.any { it.contains("کوتاه‌کننده") })
    }

    @Test fun numericIpLinksAreFlagged() {
        val result = ScamAnalyzer.analyze("ورود: http://192.168.1.20/login")
        assertTrue(result.signals.any { it.contains("IP") })
    }

    @Test fun punycodeDomainsAreFlagged() {
        val result = ScamAnalyzer.analyze("https://xn--e1afmkfd.xn--p1ai")
        assertTrue(result.signals.any { it.contains("Punycode") })
    }

    @Test fun atSignHostConfusionIsFlagged() {
        val result = ScamAnalyzer.analyze("https://trusted.example@evil.example/login")
        assertTrue(result.signals.any { it.contains("@") })
    }

    @Test fun bareDomainWithoutSchemeIsDetected() {
        val result = ScamAnalyzer.analyze("برای ورود به login.example.com/reset برو")
        assertTrue(result.signals.any { it.contains("نشانی اینترنتی") })
    }

    @Test fun emailAddressIsNotMistakenForALink() {
        val result = ScamAnalyzer.analyze("ایمیل پشتیبانی help@example.com است")
        assertTrue(result.signals.none { it.contains("نشانی اینترنتی") })
    }
}
