package com.netpulse.app.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.netpulse.app.AppViewModel
import com.netpulse.app.R
import com.netpulse.app.net.ApInfo
import com.netpulse.app.net.WifiHelper
import kotlin.math.abs

private val ChartColors = listOf(
    Color(0xFF1A73E8), Color(0xFFE37400), Color(0xFF188038),
    Color(0xFFD93025), Color(0xFF9334E6), Color(0xFF12B5CB),
)

@Composable
fun WifiScreen(vm: AppViewModel) {
    if (vm.wifiPage != 0) {
        BackHandler { vm.wifiPage = 0 }
        if (vm.wifiPage == 1) RoomScreen(vm) else QrScreen(vm)
        return
    }
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(WifiHelper.hasLocation(ctx)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (ok) {
            vm.refreshWifi()
            vm.scanAps()
        }
    }

    LaunchedEffect(granted) {
        vm.refreshWifi()
        if (granted && vm.aps.isEmpty()) vm.scanAps()
    }

    val visible = vm.aps
        .filter { (it.freq >= 4900) == vm.band5 }
        .sortedByDescending { it.level }
        .take(10)

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Current connection
        val w = vm.wifi
        Card(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(stringResource(R.string.wifi_current), style = MaterialTheme.typography.labelMedium)
                if (w == null) {
                    Text(stringResource(R.string.wifi_none), fontWeight = FontWeight.Bold)
                } else {
                    Text(
                        w.ssid.ifBlank { "—" },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    val band = if (w.freq >= 4900) "5 GHz" else "2.4 GHz"
                    Text(
                        "$band · ch ${WifiHelper.channelOf(w.freq)} · ${w.linkMbps} Mbps · ${w.rssi} dBm",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.wifiPage = 1 }, modifier = Modifier.weight(1f)) {
                Text("🗺️ " + stringResource(R.string.wifi_rooms), maxLines = 1)
            }
            Button(onClick = { vm.wifiPage = 2 }, modifier = Modifier.weight(1f)) {
                Text("🔳 " + stringResource(R.string.wifi_qr), maxLines = 1)
            }
        }

        // Public IP
        StatCard(
            stringResource(R.string.public_ip),
            vm.pubIp.ifBlank { "—" } + if (vm.pubIsp.isNotBlank()) "\n" + vm.pubIsp else "",
            Modifier.fillMaxWidth(),
        )

        // Analyzer
        Text(
            stringResource(R.string.analyzer_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        if (!granted) {
            Text(stringResource(R.string.location_needed), style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = { launcher.launch(Manifest.permission.ACCESS_FINE_LOCATION) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.grant)) }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = !vm.band5,
                    onClick = { vm.band5 = false },
                    label = { Text(stringResource(R.string.band_24)) },
                )
                FilterChip(
                    selected = vm.band5,
                    onClick = { vm.band5 = true },
                    label = { Text(stringResource(R.string.band_5)) },
                )
                Button(onClick = { vm.scanAps() }, enabled = !vm.apScanning) {
                    Text(stringResource(if (vm.apScanning) R.string.scanning_wifi else R.string.wifi_scan))
                }
            }
            if (visible.isEmpty()) {
                if (!vm.apScanning) {
                    Text(stringResource(R.string.no_networks), style = MaterialTheme.typography.bodySmall)
                }
            } else {
                ChannelChart(visible, vm.band5)
                if (!vm.band5) {
                    Text(
                        stringResource(R.string.rec_channel, recommend(vm.aps.filter { it.freq < 4900 })),
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF188038),
                    )
                }
                visible.forEachIndexed { i, ap ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(10.dp)
                                .background(ChartColors[i % ChartColors.size], CircleShape),
                        )
                        Text(
                            "  " + ap.ssid.ifBlank { stringResource(R.string.hidden_ssid) } +
                                " · ch ${ap.channel} · ${ap.level} dBm",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

/** Picks the least crowded of the non-overlapping 2.4 GHz channels 1, 6, 11. */
private fun recommend(aps: List<ApInfo>): Int {
    var best = 1
    var bestScore = Double.MAX_VALUE
    for (c in listOf(1, 6, 11)) {
        var score = 0.0
        for (ap in aps) {
            val d = abs(ap.channel - c)
            if (d < 5) score += (1.0 - d / 5.0) * (ap.level + 100).coerceAtLeast(1)
        }
        if (score < bestScore) {
            bestScore = score
            best = c
        }
    }
    return best
}

@Composable
private fun ChannelChart(aps: List<ApInfo>, band5: Boolean) {
    val bg = MaterialTheme.colorScheme.surfaceVariant
    val axis = MaterialTheme.colorScheme.onSurfaceVariant
    val minCh = if (band5) 30f else -1f
    val maxCh = if (band5) 170f else 15f
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(170.dp)
            .background(bg, RoundedCornerShape(12.dp)),
    ) {
        val padX = 12.dp.toPx()
        val baseY = size.height - 14.dp.toPx()
        val top = 12.dp.toPx()
        fun x(ch: Float): Float = padX + (size.width - 2 * padX) * (ch - minCh) / (maxCh - minCh)

        drawLine(axis, Offset(padX, baseY), Offset(size.width - padX, baseY), strokeWidth = 1.dp.toPx())
        aps.forEachIndexed { i, ap ->
            val c = ChartColors[i % ChartColors.size]
            val strength = ((ap.level + 100) / 60f).coerceIn(0.12f, 1f)
            val peak = baseY - (baseY - top) * strength
            val ch = ap.channel.toFloat()
            val path = Path().apply {
                moveTo(x(ch - 2f), baseY)
                quadraticBezierTo(x(ch), 2 * peak - baseY, x(ch + 2f), baseY)
                close()
            }
            drawPath(path, c.copy(alpha = 0.30f))
            drawPath(path, c, style = Stroke(width = 2.dp.toPx()))
        }
    }
}
