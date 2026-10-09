package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.os.Build
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.Collections

object NetworkUtils {

    /**
     * Retrieves all valid IPv4 non-loopback IP addresses for current network interfaces (WiFi, Hotspot, Mobile, etc.)
     */
    fun getLocalIpAddresses(): List<String> {
        val ipList = mutableListOf<String>()
        try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (intf in interfaces) {
                if (intf.isUp && !intf.isLoopback) {
                    val addrs = Collections.list(intf.inetAddresses)
                    for (addr in addrs) {
                        if (!addr.isLoopbackAddress && addr is Inet4Address) {
                            val ip = addr.hostAddress
                            if (!ip.isNullOrBlank() && !ipList.contains(ip)) {
                                ipList.add(ip)
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        if (ipList.isEmpty()) {
            ipList.add("127.0.0.1")
        }
        return ipList
    }

    /**
     * Checks if a given port number is in a safe unprivileged range.
     */
    fun isValidPort(port: Int): Boolean {
        return port in 1024..65535
    }
}
