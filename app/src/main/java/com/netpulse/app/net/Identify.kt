package com.netpulse.app.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap

enum class Kind(val icon: String) {
    ROUTER("📶"), PHONE("📱"), COMPUTER("💻"), TV("📺"), PRINTER("🖨️"),
    CAMERA("📷"), SPEAKER("🔊"), IOT("🔌"), UNKNOWN("❓"),
}

data class Ident(val name: String?, val kind: Kind)

/** Nhận diện loại thiết bị: SSDP/UPnP, NetBIOS, mDNS (hỏi thẳng từng máy) và các cổng đặc trưng. */
object Identify {

    /** Gửi M-SEARCH một lần cho cả mạng; trả về IP → chuỗi mô tả (SERVER + ST). */
    suspend fun ssdp(): Map<String, String> = withContext(Dispatchers.IO) {
        val out = ConcurrentHashMap<String, String>()
        try {
            DatagramSocket().use { s ->
                s.soTimeout = 400
                val msg = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\n" +
                    "MAN: \"ssdp:discover\"\r\nMX: 1\r\nST: ssdp:all\r\n\r\n").toByteArray()
                val group = InetAddress.getByName("239.255.255.250")
                repeat(2) { s.send(DatagramPacket(msg, msg.size, group, 1900)) }
                val end = System.currentTimeMillis() + 1800
                val buf = ByteArray(2048)
                val serverRe = Regex("(?im)^server:\\s*(.+)$")
                val stRe = Regex("(?im)^st:\\s*(.+)$")
                while (System.currentTimeMillis() < end) {
                    try {
                        val p = DatagramPacket(buf, buf.size)
                        s.receive(p)
                        val ip = p.address.hostAddress ?: continue
                        val txt = String(p.data, 0, p.length)
                        val server = serverRe.find(txt)?.groupValues?.get(1)?.trim() ?: ""
                        val st = stRe.find(txt)?.groupValues?.get(1)?.trim() ?: ""
                        out[ip] = (out[ip] ?: "") + " $server $st"
                    } catch (_: SocketTimeoutException) {
                    }
                }
            }
        } catch (_: Exception) {
        }
        out.toMap()
    }

    private fun netbios(ip: String): String? = try {
        DatagramSocket().use { s ->
            s.soTimeout = 400
            val q = ByteArray(50)
            q[5] = 1
            q[12] = 0x20
            q[13] = 'C'.code.toByte()
            q[14] = 'K'.code.toByte()
            for (i in 15..44) q[i] = 'A'.code.toByte()
            q[47] = 0x21
            q[49] = 1
            s.send(DatagramPacket(q, q.size, InetAddress.getByName(ip), 137))
            val buf = ByteArray(1024)
            val p = DatagramPacket(buf, buf.size)
            s.receive(p)
            var result: String? = null
            if (p.length >= 58) {
                val n = buf[56].toInt() and 0xff
                for (i in 0 until n) {
                    val o = 57 + i * 18
                    if (o + 18 > p.length) break
                    val suffix = buf[o + 15].toInt() and 0xff
                    val flags = ((buf[o + 16].toInt() and 0xff) shl 8) or (buf[o + 17].toInt() and 0xff)
                    if (suffix == 0 && (flags and 0x8000) == 0) {
                        result = String(buf, o, 15, Charsets.US_ASCII).trim()
                        break
                    }
                }
            }
            result?.takeIf { it.isNotBlank() }
        }
    } catch (_: Exception) {
        null
    }

    /** Đọc tên DNS (có nén) bắt đầu tại start; trả về vị trí ngay sau tên trong luồng gốc. */
    private fun readName(b: ByteArray, start: Int, sb: StringBuilder?): Int {
        var pos = start
        var end = -1
        var jumps = 0
        while (pos < b.size) {
            val l = b[pos].toInt() and 0xff
            if (l == 0) {
                pos++
                break
            }
            if ((l and 0xC0) == 0xC0) {
                if (pos + 1 >= b.size) break
                if (end < 0) end = pos + 2
                pos = ((l and 0x3F) shl 8) or (b[pos + 1].toInt() and 0xff)
                if (++jumps > 10) break
                continue
            }
            if (pos + 1 + l > b.size) break
            sb?.append(String(b, pos + 1, l)); sb?.append('.')
            pos += l + 1
        }
        return if (end >= 0) end else pos
    }

    /** mDNS "legacy unicast": hỏi PTR ngược trực tiếp tới máy, thiết bị Apple/Chromecast/máy in thường trả lời. */
    private fun mdnsName(ip: String): String? = try {
        val arpa = ip.split('.').reversed().joinToString(".") + ".in-addr.arpa"
        val q = ByteArrayOutputStream()
        q.write(byteArrayOf(0x12, 0x34, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        for (l in arpa.split('.')) {
            q.write(l.length)
            q.write(l.toByteArray())
        }
        q.write(0)
        q.write(byteArrayOf(0, 12, 0, 1))
        val data = q.toByteArray()
        DatagramSocket().use { s ->
            s.soTimeout = 500
            s.send(DatagramPacket(data, data.size, InetAddress.getByName(ip), 5353))
            val buf = ByteArray(1500)
            val p = DatagramPacket(buf, buf.size)
            s.receive(p)
            val b = buf.copyOf(p.length)
            var result: String? = null
            if (b.size > 12) {
                val an = ((b[6].toInt() and 0xff) shl 8) or (b[7].toInt() and 0xff)
                var pos = readName(b, 12, null) + 4
                for (i in 0 until an) {
                    if (pos + 10 > b.size) break
                    pos = readName(b, pos, null)
                    if (pos + 10 > b.size) break
                    val type = ((b[pos].toInt() and 0xff) shl 8) or (b[pos + 1].toInt() and 0xff)
                    val rdlen = ((b[pos + 8].toInt() and 0xff) shl 8) or (b[pos + 9].toInt() and 0xff)
                    pos += 10
                    if (type == 12) {
                        val sb = StringBuilder()
                        readName(b, pos, sb)
                        result = sb.toString().trimEnd('.').removeSuffix(".local")
                        break
                    }
                    pos += rdlen
                }
            }
            result?.takeIf { it.isNotBlank() }
        }
    } catch (_: Exception) {
        null
    }

    private fun isOpen(ip: String, port: Int, ms: Int = 250): Boolean = try {
        Socket().use { it.connect(InetSocketAddress(ip, port), ms) }
        true
    } catch (_: Exception) {
        false
    }

    private fun has(text: String, vararg words: String) = words.any { text.contains(it) }

    suspend fun identify(ip: String, dnsName: String?, ssdp: Map<String, String>, isRouter: Boolean): Ident =
        coroutineScope {
            val nb = async(Dispatchers.IO) { netbios(ip) }
            val md = async(Dispatchers.IO) { mdnsName(ip) }
            val ports = intArrayOf(62078, 554, 9100, 631, 8008, 8009, 3389, 445, 7000)
            val probes = ports.map { p -> p to async(Dispatchers.IO) { isOpen(ip, p) } }
            val netbiosName = nb.await()
            val name = dnsName ?: md.await() ?: netbiosName
            val open = probes.filter { it.second.await() }.map { it.first }.toSet()
            val s = (ssdp[ip] ?: "").lowercase()
            val n = (name ?: "").lowercase()
            val both = "$n $s"
            val kind = when {
                isRouter -> Kind.ROUTER
                62078 in open || has(n, "iphone", "ipad", "android", "galaxy", "oppo", "xiaomi", "redmi",
                    "realme", "vivo", "huawei", "pixel", "poco", "-phone", "sm-") -> Kind.PHONE
                554 in open || has(both, "camera", "ipcam", "hikvision", "dahua", "ezviz", "imou", "ipc-", "-ipc") -> Kind.CAMERA
                9100 in open || 631 in open || has(both, "printer", "epson", "canon", "brother", "laserjet", "officejet") -> Kind.PRINTER
                has(both, "speaker", "echo", "alexa", "homepod", "sonos", "google-home", "nest-") -> Kind.SPEAKER
                8008 in open || 8009 in open || 7000 in open ||
                    has(both, "bravia", "webos", "tizen", "roku", "chromecast", "androidtv", "mediarenderer", "dlna", "smarttv", "-tv", "tv-") -> Kind.TV
                3389 in open || 445 in open || netbiosName != null ||
                    has(n, "laptop", "desktop", "macbook", "imac", "windows", "ubuntu", "thinkpad", "win-") -> Kind.COMPUTER
                s.isNotBlank() || has(n, "esp", "tuya", "sonoff", "plug", "bulb", "yeelight") -> Kind.IOT
                else -> Kind.UNKNOWN
            }
            Ident(name, kind)
        }
}
