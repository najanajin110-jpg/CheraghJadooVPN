package com.quantorix.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedTextParserTest {
    @Test fun acceptsPlainTextShare() {
        assertEquals("پیام آزمایشی", SharedTextParser.extract(
            "android.intent.action.SEND", "text/plain", "پیام آزمایشی"
        ))
    }

    @Test fun rejectsOtherActionsAndMimeTypes() {
        assertNull(SharedTextParser.extract("android.intent.action.VIEW", "text/plain", "x"))
        assertNull(SharedTextParser.extract("android.intent.action.SEND", "image/png", "x"))
    }

    @Test fun rejectsBlankText() {
        assertNull(SharedTextParser.extract("android.intent.action.SEND", "text/plain", "  "))
    }
}
