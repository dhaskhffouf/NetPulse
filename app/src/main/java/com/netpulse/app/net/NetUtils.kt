package com.netpulse.app.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import kotlin.math.abs

data class LanInfo(val ip: String, val prefix: Int, val gateway: String?)

data class Host(
    val ip: String,
    val name: String?,
    val ms: Long,
    val isSelf: Boolean,
    val isRouter: Boolean,
    val kind: Kind = Kind.UNKNOWN,
)

/** Khóa nhận diện thiết bị: IP và tên máy (nếu có), vì IP có thể đổi khi DHCP cấp lại. */
fun Host.keys(): List<String> = listOfNotNull(ip, name?.lowercase())

/** Kết quả một lần đo qua Wi-Fi. w: 0 = mất Wi-Fi, 1 = có Wi-Fi nhưng không ra internet, 2 = bình thường. */
data class Meas(val router: Int, val net: Int, val w: Int)

data class PingStat(val avg: Double, val jitter: Double, val loss: Double)

object NetUtils {

    // ---------- LAN ----------

    fun lanInfo(ctx: Context): LanInfo? {
        return try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val net = cm.activeNetwork ?: return null
            val lp = cm.getLinkProperties(net) ?: return null
            val la = lp.linkAddresses.firstOrNull { it.address is Inet4Address } ?: return null
            val ip = la.address.hostAddress ?: return null
            val gw = lp.routes
                .firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
                ?.gateway?.hostAddress
            LanInfo(ip, la.prefixLength, gw)
        } catch (e: Exception) {
            null
        }
    }

    suspend fun scan(
        info: LanInfo,
        onProgress: (Int, Int) -> Unit,
        onFound: (Host) -> Unit,
    ) = coroutineScope {
        val base = info.ip.substringBeforeLast('.')
        val total = 254
        var done = 0
        val lock = Any()
        val sem = Semaphore(48)
        val sd = async(Dispatchers.IO) { Identify.ssdp() }
        (1..254).map { i ->
            async(Dispatchers.IO) {
                sem.withPermit {
                    val ip = "$base.$i"
                    val isSelf = ip == info.ip
                    val ms = if (isSelf) 0L else probe(ip)
                    if (ms >= 0) {
                        val dns = if (isSelf) null else resolveName(ip)
                        val isRouter = ip == info.gateway
                        val id = if (isSelf) Ident(null, Kind.PHONE) else Identify.identify(ip, dns, sd.await(), isRouter)
                        onFound(Host(ip, id.name, ms, isSelf, isRouter, id.kind))
                    }
                    val d = synchronized(lock) { ++done }
                    onProgress(d, total)
                }
            }
        }.awaitAll()
    }

    /** Quét và gom danh sách thiết bị (dùng cho quét nền và kiểm tra an toàn). */
    suspend fun collectHosts(info: LanInfo, onProgress: (Int, Int) -> Unit = { _, _ -> }): List<Host> {
        val list = java.util.Collections.synchronizedList(mutableListOf<Host>())
        scan(info, onProgress) { list.add(it) }
        return list.toList()
    }

    /** Đo riêng qua Wi-Fi (kể cả khi 4G đang chạy). Trả về null nếu Wi-Fi đang tắt. */
    fun wifiMeasure(ctx: Context): Meas? {
        val app = ctx.applicationContext
        val wm = app.getSystemService(Context.WIFI_SERVICE) as WifiManager
        if (!wm.isWifiEnabled) return null
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.allNetworks.firstOrNull {
            cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        } ?: return Meas(-1, -1, 0)
        val validated = cm.getNetworkCapabilities(net)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val gw = cm.getLinkProperties(net)?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }?.gateway?.hostAddress
        val router = if (gw != null) routerPing(net, gw) else -1
        return Meas(router, tcpVia(net), if (validated) 2 else 1)
    }

    private fun routerPing(net: Network, gw: String): Int {
        for (port in intArrayOf(80, 443, 53, 8080)) {
            val t0 = System.nanoTime()
            try {
                net.socketFactory.createSocket().use { it.connect(InetSocketAddress(gw, port), 300) }
                return ((System.nanoTime() - t0) / 1_000_000).toInt()
            } catch (e: ConnectException) {
                // "Connection refused" nghĩa là router vẫn sống, chỉ đóng cổng này.
                if (e.message?.contains("refused", ignoreCase = true) == true) {
                    return ((System.nanoTime() - t0) / 1_000_000).toInt()
                }
            } catch (_: Exception) {
            }
        }
        return -1
    }

    private fun tcpVia(net: Network): Int {
        for (h in listOf("1.1.1.1", "8.8.8.8")) {
            val t0 = System.nanoTime()
            try {
                net.socketFactory.createSocket().use { it.connect(InetSocketAddress(h, 443), 1500) }
                return ((System.nanoTime() - t0) / 1_000_000).toInt()
            } catch (_: Exception) {
            }
        }
        return -1
    }

    /** Ping nhanh một IP trong mạng LAN: mili giây hoặc -1. */
    fun pingMs(ip: String): Int = probe(ip).let { if (it >= 0) it.toInt() else -1 }

    /** Một lần đo TCP ra internet (1.1.1.1 rồi 8.8.8.8): mili giây hoặc -1. */
    fun tcpOnce(): Int {
        for (h in listOf("1.1.1.1", "8.8.8.8")) {
            val t0 = System.nanoTime()
            try {
                Socket().use { it.connect(InetSocketAddress(h, 443), 1500) }
                return ((System.nanoTime() - t0) / 1_000_000).toInt()
            } catch (_: Exception) {
            }
        }
        return -1
    }

    private fun probe(ip: String): Long {
        val t0 = System.nanoTime()
        try {
            if (InetAddress.getByName(ip).isReachable(300)) {
                return (System.nanoTime() - t0) / 1_000_000
            }
        } catch (_: Exception) {
        }
        for (port in intArrayOf(80, 443, 445, 22, 62078)) {
            val t1 = System.nanoTime()
            try {
                Socket().use { it.connect(InetSocketAddress(ip, port), 200) }
                return (System.nanoTime() - t1) / 1_000_000
            } catch (e: ConnectException) {
                // "Connection refused" means the host is alive but the port is closed.
                if (e.message?.contains("refused", ignoreCase = true) == true) {
                    return (System.nanoTime() - t1) / 1_000_000
                }
            } catch (_: Exception) {
            }
        }
        return -1
    }

    private fun resolveName(ip: String): String? = try {
        val n = InetAddress.getByName(ip).canonicalHostName
        if (n == ip) null else n
    } catch (_: Exception) {
        null
    }

    // ---------- Tools ----------

    suspend fun ping(host: String, count: Int, onLine: (String) -> Unit) =
        withContext(Dispatchers.IO) {
            val p = ProcessBuilder("ping", "-c", count.toString(), "-W", "3", host)
                .redirectErrorStream(true)
                .start()
            // Destroy the process as soon as the coroutine is cancelled (Stop button).
            val watcher = launch {
                try {
                    awaitCancellation()
                } finally {
                    p.destroy()
                }
            }
            try {
                p.inputStream.bufferedReader().use { r ->
                    while (true) {
                        val line = r.readLine() ?: break
                        onLine(line)
                    }
                }
            } catch (_: IOException) {
            } finally {
                watcher.cancel()
                p.destroy()
            }
        }

    private fun runCmd(cmd: List<String>): String {
        val p = ProcessBuilder(cmd).redirectErrorStream(true).start()
        return try {
            p.inputStream.bufferedReader().readText()
        } finally {
            p.destroy()
        }
    }

    suspend fun trace(host: String, onHop: (String) -> Unit) = withContext(Dispatchers.IO) {
        val ipRe = Regex("""[Ff]rom\s+(?:\S+\s+\()?(\d+\.\d+\.\d+\.\d+)""")
        val timeRe = Regex("""time=([\d.]+)""")
        for (ttl in 1..20) {
            ensureActive()
            val out = try {
                runCmd(listOf("ping", "-c", "1", "-t", ttl.toString(), "-W", "2", host))
            } catch (e: IOException) {
                onHop("Error: ${e.message}")
                break
            }
            val ip = ipRe.find(out)?.groupValues?.get(1)
            val t = timeRe.find(out)?.groupValues?.get(1)
            val line = if (ip != null) {
                "$ttl  $ip" + (if (t != null) "  $t ms" else "")
            } else {
                "$ttl  *"
            }
            onHop(line)
            if (out.contains("bytes from")) break
        }
    }

    val PORTS: Map<Int, String> = linkedMapOf(
        21 to "FTP", 22 to "SSH", 23 to "Telnet", 25 to "SMTP", 53 to "DNS",
        80 to "HTTP", 110 to "POP3", 139 to "NetBIOS", 143 to "IMAP", 443 to "HTTPS",
        445 to "SMB", 554 to "RTSP", 1883 to "MQTT", 3306 to "MySQL", 3389 to "RDP",
        5900 to "VNC", 8080 to "HTTP-Alt", 8443 to "HTTPS-Alt",
    )

    suspend fun portScan(host: String, onResult: (Int, String, Boolean) -> Unit) =
        coroutineScope {
            PORTS.entries.map { e ->
                async(Dispatchers.IO) {
                    val open = try {
                        Socket().use { it.connect(InetSocketAddress(host, e.key), 500) }
                        true
                    } catch (_: Exception) {
                        false
                    }
                    onResult(e.key, e.value, open)
                }
            }.awaitAll()
        }

    suspend fun dns(host: String): List<String> = withContext(Dispatchers.IO) {
        InetAddress.getAllByName(host).map { it.hostAddress ?: "" }
    }

    // ---------- Internet quality ----------

    suspend fun tcpPing(n: Int = 10): PingStat = withContext(Dispatchers.IO) {
        val hosts = listOf("1.1.1.1", "8.8.8.8")
        val times = mutableListOf<Double>()
        var fail = 0
        for (i in 0 until n) {
            val t0 = System.nanoTime()
            try {
                Socket().use { it.connect(InetSocketAddress(hosts[i % 2], 443), 1500) }
                times.add((System.nanoTime() - t0) / 1e6)
            } catch (_: Exception) {
                fail++
            }
            delay(80)
        }
        val avg = if (times.isEmpty()) 0.0 else times.sum() / times.size
        var jit = 0.0
        if (times.size > 1) {
            for (i in 1 until times.size) jit += abs(times[i] - times[i - 1])
            jit /= (times.size - 1)
        }
        PingStat(avg, jit, fail * 100.0 / n)
    }

    suspend fun download(
        maxMs: Long = 8000,
        bytes: Long = 50_000_000,
        onProgress: (Double) -> Unit = {},
    ): Double = withContext(Dispatchers.IO) {
        val c = URL("https://speed.cloudflare.com/__down?bytes=$bytes").openConnection() as HttpURLConnection
        c.connectTimeout = 5000
        c.readTimeout = 5000
        try {
            val t0 = System.nanoTime()
            var total = 0L
            var lastEmit = 0.0
            c.inputStream.use { s ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val r = s.read(buf)
                    if (r < 0) break
                    total += r
                    val el = (System.nanoTime() - t0) / 1e9
                    if (el > 0.3 && el - lastEmit >= 0.1) {
                        lastEmit = el
                        onProgress(total * 8 / el / 1e6)
                    }
                    if (el * 1000 > maxMs) break
                    ensureActive()
                }
            }
            val el = (System.nanoTime() - t0) / 1e9
            if (el <= 0.0) 0.0 else total * 8 / el / 1e6
        } finally {
            c.disconnect()
        }
    }

    suspend fun upload(
        maxMs: Long = 8000,
        sizeBytes: Int = 50_000_000,
        onProgress: (Double) -> Unit = {},
    ): Double = withContext(Dispatchers.IO) {
        val c = URL("https://speed.cloudflare.com/__up").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        c.setChunkedStreamingMode(64 * 1024)
        c.connectTimeout = 5000
        c.readTimeout = 15000
        try {
            val buf = ByteArray(64 * 1024)
            val t0 = System.nanoTime()
            var sent = 0L
            var lastEmit = 0.0
            c.outputStream.use { o ->
                while (sent < sizeBytes) {
                    o.write(buf, 0, buf.size)
                    sent += buf.size
                    val el = (System.nanoTime() - t0) / 1e9
                    if (el > 0.3 && el - lastEmit >= 0.1) {
                        lastEmit = el
                        onProgress(sent * 8 / el / 1e6)
                    }
                    if (el * 1000 > maxMs) break
                    ensureActive()
                }
            }
            val el = (System.nanoTime() - t0) / 1e9
            c.responseCode
            if (el <= 0.0) 0.0 else sent * 8 / el / 1e6
        } finally {
            c.disconnect()
        }
    }

    /** 2 = good, 1 = average, 0 = poor */
    fun grade(down: Double, ping: Double, loss: Double): Int = when {
        down >= 25 && ping <= 60 && loss <= 1 -> 2
        down >= 5 && ping <= 150 && loss <= 5 -> 1
        else -> 0
    }

    suspend fun publicIp(): Pair<String, String> = withContext(Dispatchers.IO) {
        val c = URL("https://ipwho.is/").openConnection() as HttpURLConnection
        c.connectTimeout = 5000
        c.readTimeout = 5000
        try {
            val j = JSONObject(c.inputStream.bufferedReader().readText())
            val ip = j.optString("ip")
            val isp = j.optJSONObject("connection")?.optString("isp") ?: ""
            val city = j.optString("city")
            ip to listOf(isp, city).filter { it.isNotBlank() }.joinToString(" · ")
        } finally {
            c.disconnect()
        }
    }
}
