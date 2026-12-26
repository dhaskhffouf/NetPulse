package com.netpulse.app.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.InetSocketAddress
import java.net.Socket

/** level: 0 = ổn, 1 = chú ý, 2 = nguy cơ */
data class SafeFinding(
    val ip: String,
    val label: String,
    val ports: List<Pair<Int, String>>,
    val level: Int,
    val isNew: Boolean,
)

data class SafeReport(
    val score: Int,
    val checked: Int,
    val items: List<SafeFinding>,
    val wifi: WifiSec?,
    val flags: Set<String>,
)

object SecurityCheck {

    // cổng -> (tên, mức nguy cơ)
    private val RISK = linkedMapOf(
        21 to ("FTP" to 2), 23 to ("Telnet" to 2), 5900 to ("VNC" to 2),
        3306 to ("MySQL" to 2), 1883 to ("MQTT" to 2), 3389 to ("RDP" to 1),
        445 to ("SMB" to 1), 554 to ("RTSP" to 1), 80 to ("HTTP" to 1),
    )

    private fun isOpen(ip: String, port: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress(ip, port), 400) }
        true
    } catch (_: Exception) {
        false
    }

    suspend fun check(hosts: List<Host>, isNew: (Host) -> Boolean, wifi: WifiSec?): SafeReport = coroutineScope {
        val sem = Semaphore(64)
        val targets = hosts.filter { !it.isSelf }
        val results = targets.map { h ->
            async(Dispatchers.IO) {
                val open = RISK.keys.map { p -> p to async { sem.withPermit { isOpen(h.ip, p) } } }
                    .filter { it.second.await() }
                    .map { it.first }
                    // HTTP chỉ đáng chú ý ở router (trang quản trị không mã hóa)
                    .filter { it != 80 || h.isRouter }
                val ports = open.map { it to RISK.getValue(it).first }
                val level = open.maxOfOrNull { RISK.getValue(it).second } ?: 0
                SafeFinding(h.ip, h.name ?: "", ports, level, isNew(h))
            }
        }.awaitAll()

        var score = 100
        val flags = mutableSetOf<String>()
        for (f in results) {
            for ((p, _) in f.ports) {
                val lv = RISK.getValue(p).second
                score -= if (lv == 2) 15 else 5
                if (lv == 2) flags += "danger"
                if (p == 80) flags += "router_http"
                if (p == 554) flags += "camera"
            }
            if (f.isNew) {
                score -= 10
                flags += "strange"
            }
        }
        if (wifi != null) {
            when (wifi.type) {
                "OPEN", "WEP" -> { score -= 30; flags += "wifi_weak" }
                "WPA" -> { score -= 10; flags += "wifi_weak" }
            }
            if (wifi.wps) { score -= 5; flags += "wps" }
        }
        val shown = results.filter { it.ports.isNotEmpty() || it.isNew }
            .sortedWith(compareByDescending<SafeFinding> { it.level }.thenByDescending { it.isNew })
        SafeReport(score.coerceIn(0, 100), targets.size, shown, wifi, flags)
    }
}
