package com.netpulse.app.net

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

data class WifiNow(val ssid: String, val rssi: Int, val freq: Int, val linkMbps: Int)

data class WifiSec(val type: String, val wps: Boolean)

data class ApInfo(val ssid: String, val channel: Int, val freq: Int, val level: Int)

object WifiHelper {

    fun hasLocation(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    @Suppress("DEPRECATION")
    fun current(ctx: Context): WifiNow? {
        return try {
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val i = wm.connectionInfo ?: return null
            if (i.networkId == -1) return null
            var ssid = if (hasLocation(ctx)) (i.ssid ?: "").trim('"') else ""
            if (ssid == "<unknown ssid>") ssid = ""
            WifiNow(ssid, i.rssi, i.frequency, i.linkSpeed)
        } catch (e: Exception) {
            null
        }
    }

    /** Kiểu bảo mật của Wi-Fi đang kết nối (cần quyền vị trí để đọc kết quả quét). */
    @Suppress("DEPRECATION")
    fun security(ctx: Context): WifiSec? {
        return try {
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val bssid = wm.connectionInfo?.bssid ?: return null
            val cap = wm.scanResults.firstOrNull { it.BSSID.equals(bssid, ignoreCase = true) }
                ?.capabilities ?: return null
            val type = when {
                cap.contains("SAE") -> "WPA3"
                cap.contains("WPA2") || cap.contains("RSN") -> "WPA2"
                cap.contains("WPA") -> "WPA"
                cap.contains("WEP") -> "WEP"
                else -> "OPEN"
            }
            WifiSec(type, cap.contains("WPS"))
        } catch (e: Exception) {
            null
        }
    }

    fun channelOf(freq: Int): Int = when {
        freq == 2484 -> 14
        freq in 2412..2472 -> (freq - 2407) / 5
        freq in 5000..5900 -> (freq - 5000) / 5
        freq >= 5955 -> (freq - 5950) / 5
        else -> 0
    }

    @Suppress("DEPRECATION")
    suspend fun scan(ctx: Context): List<ApInfo> {
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        try {
            wm.startScan()
        } catch (_: Exception) {
        }
        delay(2500)
        val results = try {
            wm.scanResults
        } catch (_: SecurityException) {
            emptyList()
        }
        return results
            .map { ApInfo(it.SSID ?: "", channelOf(it.frequency), it.frequency, it.level) }
            .filter { it.channel > 0 }
    }
}
