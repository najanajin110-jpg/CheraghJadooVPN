package com.quantorix.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.content.pm.ServiceInfo
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class DnsFirewallService : VpnService() {
    private var tun: ParcelFileDescriptor? = null
    private var worker: Thread? = null
    private val running = AtomicBoolean(false)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopFirewall()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running.get()) startFirewall()
        return START_NOT_STICKY
    }

    private fun startFirewall() {
        createNotificationChannel()
        try {
            lastError = null
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            val descriptor = Builder()
                .setSession("QUANTORIX DNS Firewall")
                .setMtu(1500)
                .addAddress(VPN_ADDRESS, 32)
                .addDnsServer(VPN_ADDRESS)
                .addRoute(VPN_ADDRESS, 32)
                .establish()
            if (descriptor == null) {
                lastError = "Android تونل VPN را ایجاد نکرد؛ مجوز VPN را دوباره بررسی کن."
                stopFirewall()
                stopSelf()
                return
            }
            tun = descriptor
            running.set(true)
            isActive = true
            worker = thread(name = "quantorix-dns-firewall", isDaemon = true) { packetLoop(descriptor) }
        } catch (error: Exception) {
            lastError = "راه‌اندازی فایروال ناموفق بود: ${error.localizedMessage ?: error.javaClass.simpleName}"
            stopFirewall()
            stopSelf()
        }
    }

    private fun packetLoop(descriptor: ParcelFileDescriptor) {
        val input = FileInputStream(descriptor.fileDescriptor)
        val output = FileOutputStream(descriptor.fileDescriptor)
        val buffer = ByteArray(32767)
        while (running.get()) {
            try {
                val size = input.read(buffer)
                if (size <= 0) continue
                val packet = buffer.copyOf(size)
                val parsed = parseUdpDns(packet) ?: continue
                val domain = DnsPacket.queryName(parsed.payload, 0, parsed.payload.size) ?: continue
                val dnsResponse = if (isBlocked(domain)) DnsPacket.nxdomain(parsed.payload)
                    else forwardDns(parsed.payload) ?: continue
                output.write(buildIpv4UdpResponse(packet, parsed.udpOffset, dnsResponse))
            } catch (_: Exception) {
                if (running.get()) continue
            }
        }
        try { input.close() } catch (_: Exception) {}
        try { output.close() } catch (_: Exception) {}
    }

    private data class ParsedDns(val udpOffset: Int, val payload: ByteArray)

    private fun parseUdpDns(packet: ByteArray): ParsedDns? {
        if (packet.size < 28 || (packet[0].toInt() ushr 4 and 0xf) != 4) return null
        val ihl = (packet[0].toInt() and 0xf) * 4
        if (ihl != 20 || packet.size < ihl + 8) return null
        if ((packet[9].toInt() and 0xff) != 17) return null
        if ((u16(packet, 6) and 0x3fff) != 0) return null
        val udp = ihl
        val udpLength = u16(packet, udp + 4)
        if (u16(packet, udp + 2) != 53 || udpLength < 8 || udp + udpLength > packet.size) return null
        return ParsedDns(udp, packet.copyOfRange(udp + 8, udp + udpLength))
    }

    private fun forwardDns(query: ByteArray): ByteArray? = try {
        DatagramSocket().use { socket ->
            if (!protect(socket)) return null
            socket.soTimeout = 3500
            val server = InetAddress.getByName(UPSTREAM_DNS)
            socket.send(DatagramPacket(query, query.size, server, 53))
            val response = ByteArray(4096)
            val reply = DatagramPacket(response, response.size)
            socket.receive(reply)
            response.copyOf(reply.length)
        }
    } catch (_: Exception) { null }

    private fun isBlocked(domain: String): Boolean =
        BLOCKED_DOMAINS.any { domain == it || domain.endsWith(".$it") }

    private fun buildIpv4UdpResponse(original: ByteArray, udpOffset: Int, dns: ByteArray): ByteArray {
        val totalLength = 20 + 8 + dns.size
        val out = ByteArray(totalLength)
        out[0] = 0x45
        put16(out, 2, totalLength)
        put16(out, 4, 0)
        put16(out, 6, 0x4000)
        out[8] = 64
        out[9] = 17
        System.arraycopy(original, 16, out, 12, 4)
        System.arraycopy(original, 12, out, 16, 4)
        put16(out, 10, checksum(out, 0, 20))
        put16(out, 20, 53)
        put16(out, 22, u16(original, udpOffset))
        put16(out, 24, 8 + dns.size)
        put16(out, 26, 0)
        System.arraycopy(dns, 0, out, 28, dns.size)
        return out
    }

    private fun checksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var i = offset
        while (i < offset + length - 1) {
            sum += (((data[i].toInt() and 0xff) shl 8) or (data[i + 1].toInt() and 0xff)).toLong()
            i += 2
        }
        if (i < offset + length) sum += ((data[i].toInt() and 0xff) shl 8).toLong()
        while ((sum shr 16) != 0L) sum = (sum and 0xffff) + (sum shr 16)
        return sum.inv().toInt() and 0xffff
    }

    private fun u16(a: ByteArray, i: Int) =
        ((a[i].toInt() and 0xff) shl 8) or (a[i + 1].toInt() and 0xff)

    private fun put16(a: ByteArray, i: Int, value: Int) {
        a[i] = (value ushr 8).toByte()
        a[i + 1] = value.toByte()
    }

    private fun stopFirewall() {
        running.set(false)
        isActive = false
        try { tun?.close() } catch (_: Exception) {}
        tun = null
        worker?.interrupt()
        worker = null
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        stopFirewall()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "QUANTORIX Firewall", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID)
            else Notification.Builder(this)
        return builder.setContentTitle("QUANTORIX DNS Firewall")
            .setContentText("فیلتر DNS انتخابی فعال است.")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val ACTION_START = "com.quantorix.app.DNS_START"
        const val ACTION_STOP = "com.quantorix.app.DNS_STOP"
        const val VPN_ADDRESS = "10.111.0.1"
        @Volatile var isActive: Boolean = false
            private set
        @Volatile var lastError: String? = null
            private set
        private const val UPSTREAM_DNS = "1.1.1.1"
        private const val CHANNEL_ID = "quantorix_dns_firewall"
        private const val NOTIFICATION_ID = 7712
        private val BLOCKED_DOMAINS = setOf(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "adservice.google.com", "adnxs.com", "adsrvr.org", "taboola.com",
            "outbrain.com", "criteo.com", "pubmatic.com", "openx.net",
            "rubiconproject.com", "smartadserver.com", "casalemedia.com",
            "adform.net", "quantserve.com", "scorecardresearch.com", "zedo.com",
            "moatads.com", "serving-sys.com", "app-measurement.com", "adjust.com",
            "appsflyer.com", "mixpanel.com", "segment.io", "amplitude.com",
            "hotjar.com", "fullstory.com", "facebook.net", "connect.facebook.net",
            "analytics.google.com", "googletagmanager.com", "googletagservices.com",
            "ads-twitter.com", "ads.linkedin.com", "amazon-adsystem.com", "media.net",
            "yandex.ru", "omtrdc.net", "demdex.net"
        )
    }
}
