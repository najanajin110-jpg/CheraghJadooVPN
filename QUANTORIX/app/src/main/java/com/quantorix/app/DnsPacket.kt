package com.quantorix.app

internal object DnsPacket {
    fun queryName(packet: ByteArray, offset: Int, length: Int): String? {
        if (length < 17 || offset < 0 || offset + length > packet.size) return null
        val end = offset + length
        val flags = u16(packet, offset + 2)
        if ((flags and 0x8000) != 0 || (flags and 0x7800) != 0) return null
        if (u16(packet, offset + 4) < 1) return null
        var p = offset + 12
        val labels = mutableListOf<String>()
        while (p < end) {
            val n = packet[p++].toInt() and 0xff
            if (n == 0) break
            if ((n and 0xc0) != 0 || n > 63 || p + n > end) return null
            val label = packet.copyOfRange(p, p + n).toString(Charsets.US_ASCII)
            if (label.any { it.code !in 33..126 }) return null
            labels += label
            p += n
            if (labels.sumOf { it.length + 1 } > 253) return null
        }
        if (labels.isEmpty() || p + 4 > end) return null
        return labels.joinToString(".").lowercase()
    }

    fun nxdomain(query: ByteArray): ByteArray {
        val response = query.copyOf()
        response[2] = 0x81.toByte()
        response[3] = 0x83.toByte()
        for (i in 6..11) response[i] = 0
        return response
    }

    private fun u16(a: ByteArray, i: Int) =
        ((a[i].toInt() and 0xff) shl 8) or (a[i + 1].toInt() and 0xff)
}
