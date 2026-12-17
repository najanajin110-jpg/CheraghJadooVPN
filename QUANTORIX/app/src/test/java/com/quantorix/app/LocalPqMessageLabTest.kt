package com.quantorix.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalPqMessageLabTest {
    @Test fun mlKemAndAesGcmRoundTripRestoresMessage() {
        val text = "QUANTORIX local test"
        val result = LocalPqMessageLab.roundTrip(text)
        assertEquals(text, result.recovered)
        assertEquals(16, result.ciphertextBytes - text.toByteArray().size)
    }

    @Test fun manuallyTransferredMlKemEnvelopeDecryptsOnRecipient() {
        val recipient = LocalPqMessageLab.createRecipientSession()
        val message = "Encrypted test from another device"
        val envelope = LocalPqMessageLab.encryptForRecipient(recipient.publicKeyText, message)
        assertEquals(message, LocalPqMessageLab.decryptForRecipient(recipient, envelope))
    }

    @Test fun tamperedEnvelopeFailsAuthentication() {
        val recipient = LocalPqMessageLab.createRecipientSession()
        val envelope = LocalPqMessageLab.encryptForRecipient(recipient.publicKeyText, "integrity check")
        val pieces = envelope.split(".").toMutableList()
        val last = pieces.last()
        pieces[3] = (if (last[0] == 'A') "B" else "A") + last.drop(1)
        assertTrue(runCatching { LocalPqMessageLab.decryptForRecipient(recipient, pieces.joinToString(".")) }.isFailure)
    }
}
