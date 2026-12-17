package com.quantorix.app

import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkStatusTextTest {
    @Test fun internetValidationIsReportedSeparately() {
        assertEquals(
            "اتصال اینترنت توسط Android تأیید شده است.",
            NetworkStatusText.connectionLabel(true, true)
        )
        assertEquals(
            "شبکه وجود دارد، اما دسترسی اینترنت هنوز تأیید نشده است.",
            NetworkStatusText.connectionLabel(true, false)
        )
        assertEquals(
            "شبکهٔ فعال با قابلیت اینترنت گزارش نشده است.",
            NetworkStatusText.connectionLabel(false, false)
        )
    }

    @Test fun transportsAreCombinedWithoutInventingUnknownTypes() {
        assertEquals("Wi‑Fi + VPN", NetworkStatusText.transportLabel(true, false, false, true))
        assertEquals("نامشخص یا بدون اتصال", NetworkStatusText.transportLabel(false, false, false, false))
    }
}
