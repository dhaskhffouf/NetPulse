package com.netpulse.app.net

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/** type: WPA | SAE | WEP | nopass */
data class WifiQr(val ssid: String, val pass: String, val type: String)

object QrWifi {

    fun parse(raw: String): WifiQr? {
        if (!raw.startsWith("WIFI:", ignoreCase = true)) return null
        val body = raw.substring(5)
        val fields = mutableListOf<String>()
        val sb = StringBuilder()
        var esc = false
        for (c in body) {
            when {
                esc -> { sb.append(c); esc = false }
                c == '\\' -> esc = true
                c == ';' -> { fields.add(sb.toString()); sb.clear() }
                else -> sb.append(c)
            }
        }
        if (sb.isNotEmpty()) fields.add(sb.toString())
        val m = fields.mapNotNull {
            val i = it.indexOf(':')
            if (i <= 0) null else it.substring(0, i).uppercase() to it.substring(i + 1)
        }.toMap()
        val ssid = m["S"] ?: return null
        return WifiQr(ssid, m["P"] ?: "", m["T"] ?: "nopass")
    }

    private fun esc(s: String) = s.replace("\\", "\\\\").replace(";", "\\;")
        .replace(",", "\\,").replace(":", "\\:").replace("\"", "\\\"")

    fun build(ssid: String, pass: String, open: Boolean): String =
        if (open || pass.isEmpty()) "WIFI:T:nopass;S:${esc(ssid)};;"
        else "WIFI:T:WPA;S:${esc(ssid)};P:${esc(pass)};;"

    fun bitmap(text: String, size: Int = 720): Bitmap {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 2))
        val px = IntArray(size * size)
        for (y in 0 until size) for (x in 0 until size) {
            px[y * size + x] = if (m.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bmp.setPixels(px, 0, size, 0, 0, size, size)
        return bmp
    }
}
