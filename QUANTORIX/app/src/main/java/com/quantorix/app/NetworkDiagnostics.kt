package com.quantorix.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

data class NetworkSnapshot(
    val hasInternet: Boolean,
    val validated: Boolean,
    val vpnActive: Boolean,
    val metered: Boolean,
    val transport: String
)

object NetworkDiagnostics {
    fun read(context: Context): NetworkSnapshot {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = manager.activeNetwork
        val capabilities = network?.let { manager.getNetworkCapabilities(it) }
        val hasInternet = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val validated = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val wifi = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val cellular = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val ethernet = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        val vpn = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        return NetworkSnapshot(
            hasInternet = hasInternet,
            validated = validated,
            vpnActive = vpn,
            metered = manager.isActiveNetworkMetered,
            transport = NetworkStatusText.transportLabel(wifi, cellular, ethernet, vpn)
        )
    }
}

object NetworkStatusText {
    fun connectionLabel(hasInternet: Boolean, validated: Boolean): String = when {
        !hasInternet -> "شبکهٔ فعال با قابلیت اینترنت گزارش نشده است."
        validated -> "اتصال اینترنت توسط Android تأیید شده است."
        else -> "شبکه وجود دارد، اما دسترسی اینترنت هنوز تأیید نشده است."
    }

    fun transportLabel(wifi: Boolean, cellular: Boolean, ethernet: Boolean, vpn: Boolean): String {
        val labels = buildList {
            if (wifi) add("Wi‑Fi")
            if (cellular) add("شبکهٔ همراه")
            if (ethernet) add("Ethernet")
            if (vpn) add("VPN")
        }
        return labels.takeIf { it.isNotEmpty() }?.joinToString(" + ") ?: "نامشخص یا بدون اتصال"
    }
}
