package com.netpulse.app.net

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress

/** name = "system" hoặc tên nhà cung cấp; privateDns = tên máy chủ để nhập vào "DNS riêng tư". */
data class DnsRes(
    val name: String,
    val ip: String,
    val avg: Double,
    val ok: Int,
    val total: Int,
    val privateDns: String?,
)

object DnsBench {
    private val DOMAINS = listOf("google.com", "facebook.com", "youtube.com", "zalo.me", "tiktok.com")

    private val PUBLIC = listOf(
        Triple("Cloudflare", "1.1.1.1", "one.one.one.one"),
        Triple("Google", "8.8.8.8", "dns.google"),
        Triple("Quad9", "9.9.9.9", "dns.quad9.net"),
    )

    fun systemDns(ctx: Context): String? = try {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val lp = cm.getLinkProperties(cm.activeNetwork)
        lp?.dnsServers?.firstOrNull { it is Inet4Address }?.hostAddress
    } catch (_: Exception) {
        null
    }

    private fun query(server: String, domain: String): Double? = try {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x5A, 0x1F, 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0))
        for (l in domain.split('.')) {
            out.write(l.length)
            out.write(l.toByteArray())
        }
        out.write(0)
        out.write(byteArrayOf(0, 1, 0, 1))
        val d = out.toByteArray()
        DatagramSocket().use { s ->
            s.soTimeout = 1500
            val t0 = System.nanoTime()
            s.send(DatagramPacket(d, d.size, InetAddress.getByName(server), 53))
            val b = ByteArray(512)
            s.receive(DatagramPacket(b, b.size))
            (System.nanoTime() - t0) / 1e6
        }
    } catch (_: Exception) {
        null
    }

    private fun measure(name: String, ip: String, pd: String?): DnsRes {
        // vòng 1 làm nóng bộ nhớ đệm, vòng 2 mới tính
        for (d in DOMAINS) query(ip, d)
        val times = DOMAINS.mapNotNull { query(ip, it) }
        val avg = if (times.isEmpty()) 0.0 else times.average()
        return DnsRes(name, ip, avg, times.size, DOMAINS.size, pd)
    }

    suspend fun run(ctx: Context, onResult: (DnsRes) -> Unit) = coroutineScope {
        val list = mutableListOf<Triple<String, String, String?>>()
        val sys = systemDns(ctx)
        if (sys != null && PUBLIC.none { it.second == sys }) list.add(Triple("system", sys, null))
        PUBLIC.forEach { list.add(Triple(it.first, it.second, it.third)) }
        list.map { (n, ip, pd) ->
            async(Dispatchers.IO) { onResult(measure(n, ip, pd)) }
        }.awaitAll()
    }
}
