package com.quantorix.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DnsPacketTest {
    @Test fun parsesDnsQuestionName() {
        val query = byteArrayOf(
            0x12,0x34,0x01,0x00,0x00,0x01,0x00,0x00,0x00,0x00,0x00,0x00,
            0x03,0x77,0x77,0x77,0x06,0x65,0x78,0x61,0x6d,0x70,0x6c,0x65,
            0x03,0x63,0x6f,0x6d,0x00,0x00,0x01,0x00,0x01
        )
        assertEquals("www.example.com", DnsPacket.queryName(query, 0, query.size))
    }

    @Test fun rejectsResponsePackets() {
        val response = ByteArray(20)
        response[2] = 0x80.toByte()
        assertNull(DnsPacket.queryName(response, 0, response.size))
    }

    @Test fun createsNxDomainResponse() {
        val query = ByteArray(18)
        query[0] = 0x12
        query[1] = 0x34
        query[5] = 1
        val response = DnsPacket.nxdomain(query)
        assertEquals(0x12, response[0].toInt())
        assertEquals(0x83, response[3].toInt() and 0xff)
    }
}
