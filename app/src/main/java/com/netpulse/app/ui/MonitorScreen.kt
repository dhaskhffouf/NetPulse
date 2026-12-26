package com.netpulse.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.netpulse.app.data.MonitorLog
import com.netpulse.app.data.Sample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val DAY = 24 * 3600_000L

/** Một đợt mất mạng: thời lượng ước tính (giây) và router có còn phản hồi không. */
private data class Outage(val seconds: Long, val routerOk: Boolean)

private fun outages(s: List<Sample>): List<Outage> {
    val out = mutableListOf<Outage>()
    var start = -1
    for (i in s.indices) {
        if (s[i].net < 0 && start < 0) start = i
        if (s[i].net >= 0 && start >= 0) {
            val sec = (s[i].t - s[start].t) / 1000
            if (sec >= 45) out.add(Outage(sec, (start until i).any { s[it].router >= 0 }))
            start = -1
        }
    }
    return out
}

@Composable
fun MonitorScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    var samples by remember { mutableStateOf<List<Sample>>(emptyList()) }
    LaunchedEffect(vm.monitorOn) {
        while (true) {
            samples = withContext(Dispatchers.IO) { MonitorLog.load(ctx, System.currentTimeMillis() - DAY) }
            delay(5000)
        }
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BackHeader(R.string.tools_monitor) { vm.toolsPage = 0 }

        if (!vm.monitorOn) {
            Text(stringResource(R.string.mon_off))
            Button(onClick = { vm.setMonitor(true) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.mon_turn_on))
            }
        }

        if (samples.isEmpty()) {
            if (vm.monitorOn) Text(stringResource(R.string.mon_empty))
            return@Column
        }

        val fails = samples.count { it.net < 0 }
        val uptime = 100.0 * (samples.size - fails) / samples.size
        val okNet = samples.filter { it.net >= 0 }.map { it.net }
        val okRouter = samples.filter { it.router >= 0 }.map { it.router }
        val avgNet = if (okNet.isEmpty()) 0 else okNet.average().toInt()
        val avgRouter = if (okRouter.isEmpty()) 0 else okRouter.average().toInt()
        val outs = outages(samples)

        Text(
            stringResource(R.string.mon_uptime, String.format("%.1f", uptime)),
            fontWeight = FontWeight.Bold,
            color = if (uptime >= 99) Color(0xFF188038) else if (uptime >= 95) Color(0xFFE37400) else Color(0xFFD93025),
        )

        val lineColor = MaterialTheme.colorScheme.primary
        val grid = MaterialTheme.colorScheme.outlineVariant
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Canvas(Modifier.fillMaxWidth().height(150.dp).padding(10.dp)) {
                val now = System.currentTimeMillis()
                val w = size.width
                val h = size.height
                val top = (okNet.sorted().let { if (it.isEmpty()) 100 else it[(it.size * 0.95).toInt().coerceAtMost(it.size - 1)] })
                    .coerceAtLeast(60).toFloat() * 1.2f
                fun x(t: Long) = w * (1f - (now - t).toFloat() / DAY).coerceIn(0f, 1f)
                fun y(ms: Int) = h - h * (ms / top).coerceIn(0f, 1f)
                drawLine(grid, Offset(0f, h), Offset(w, h), 2f)
                drawLine(grid, Offset(0f, 0f), Offset(w, 0f), 1f)
                var path = Path()
                var open = false
                for (s in samples) {
                    if (s.net < 0) {
                        drawLine(Color(0x66D93025), Offset(x(s.t), 0f), Offset(x(s.t), h), 4f)
                        if (open) {
                            drawPath(path, lineColor, style = Stroke(3f))
                            path = Path()
                            open = false
                        }
                    } else if (!open) {
                        path.moveTo(x(s.t), y(s.net))
                        open = true
                    } else {
                        path.lineTo(x(s.t), y(s.net))
                    }
                }
                if (open) drawPath(path, lineColor, style = Stroke(3f))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("-24h", style = MaterialTheme.typography.labelSmall)
            Text("-12h", style = MaterialTheme.typography.labelSmall)
            Text(stringResource(R.string.mon_now), style = MaterialTheme.typography.labelSmall)
        }

        Text(stringResource(R.string.mon_avg, avgNet, avgRouter))
        Text(stringResource(R.string.mon_outages, outs.size))
        val diag = when {
            outs.isEmpty() -> R.string.mon_diag_ok
            outs.last().routerOk -> R.string.mon_diag_isp
            else -> R.string.mon_diag_lan
        }
        Text(stringResource(R.string.mon_diag, stringResource(diag)), fontWeight = FontWeight.SemiBold)

        OutlinedButton(
            onClick = {
                MonitorLog.clear(ctx)
                samples = emptyList()
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.mon_clear)) }
    }
}
