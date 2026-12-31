package com.netpulse.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

private const val DAY = 24 * 3600_000L
private const val GAP = 120_000L // khoảng trống lớn hơn mức này = không có dữ liệu liên tục

/** cause: 0 = nhà mạng, 1 = mất Wi-Fi, 2 = router không phản hồi. */
private data class Incident(
    val start: Long,
    val end: Long,
    val seconds: Long,
    val cause: Int,
    val before: Sample?,
    val during: Sample,
    val after: Sample?,
    val ongoing: Boolean,
)

private fun isBad(s: Sample) = s.w == 0 || s.net < 0

private fun incidents(s: List<Sample>): List<Incident> {
    val out = mutableListOf<Incident>()
    var i = 0
    while (i < s.size) {
        if (!isBad(s[i])) {
            i++
            continue
        }
        var j = i
        while (j + 1 < s.size && isBad(s[j + 1]) && s[j + 1].t - s[j].t <= GAP) j++
        val next = s.getOrNull(j + 1)
        val closed = next != null && !isBad(next) && next.t - s[j].t <= GAP
        val ongoing = next == null
        val endT = if (closed) next!!.t else s[j].t
        val sec = (endT - s[i].t) / 1000
        val range = s.subList(i, j + 1)
        if (sec >= 10 || ongoing) {
            val cause = when {
                range.any { it.w == 0 } -> 1
                range.any { it.router >= 0 } -> 0
                else -> 2
            }
            val bestRouter = range.map { it.router }.filter { it >= 0 }.minOrNull() ?: -1
            val before = s.getOrNull(i - 1)?.takeIf { s[i].t - it.t <= GAP }
            out.add(
                Incident(
                    s[i].t, endT, sec, cause, before,
                    Sample(s[i].t, bestRouter, -1, range.minOf { it.w }),
                    if (closed) next else null, ongoing,
                ),
            )
        }
        i = j + 1
    }
    return out
}

private fun ms(v: Int) = if (v < 0) "✕" else "$v ms"
private fun pair(s: Sample?) = if (s == null) "—" else "${ms(s.net)} / ${ms(s.router)}"
private fun clock(t: Long, pattern: String = "HH:mm") = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(t))

@Composable
private fun wifiText(w: Int) = stringResource(
    when (w) {
        0 -> R.string.pt_wifi_0
        1 -> R.string.pt_wifi_1
        else -> R.string.pt_wifi_2
    },
)

@Composable
private fun IncidentText(inc: Incident) {
    Text(
        if (inc.ongoing) stringResource(R.string.inc_ongoing, clock(inc.start))
        else stringResource(R.string.inc_title, clock(inc.start), inc.seconds),
        fontWeight = FontWeight.Bold,
    )
    Text(
        stringResource(
            when (inc.cause) {
                0 -> R.string.inc_cause_isp
                1 -> R.string.inc_cause_wifi
                else -> R.string.inc_cause_router
            },
        ),
        style = MaterialTheme.typography.bodySmall,
    )
    Text(
        stringResource(R.string.inc_ping, pair(inc.before), pair(inc.during), pair(inc.after)),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
fun MonitorScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    var samples by remember { mutableStateOf<List<Sample>>(emptyList()) }
    var selStart by remember { mutableStateOf<Long?>(null) }
    var selPt by remember { mutableStateOf<Sample?>(null) }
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

        val now = System.currentTimeMillis()
        val span = (now - samples.first().t).coerceIn(10 * 60_000L, DAY)
        val spanMin = (span / 60_000L).toInt()
        val spanLabel = if (spanMin >= 120) "${spanMin / 60}h" else "${spanMin}m"

        val bad = samples.count { isBad(it) }
        val uptime = 100.0 * (samples.size - bad) / samples.size
        val okNet = samples.filter { !isBad(it) }.map { it.net }
        val okRouter = samples.filter { it.router >= 0 }.map { it.router }
        val avgNet = if (okNet.isEmpty()) 0 else okNet.average().toInt()
        val avgRouter = if (okRouter.isEmpty()) 0 else okRouter.average().toInt()
        val incs = incidents(samples)

        Text(
            stringResource(R.string.mon_uptime, spanLabel, String.format("%.1f", uptime)),
            fontWeight = FontWeight.Bold,
            color = if (uptime >= 99) Color(0xFF188038) else if (uptime >= 95) Color(0xFFE37400) else Color(0xFFD93025),
        )

        val lineColor = MaterialTheme.colorScheme.primary
        val grid = MaterialTheme.colorScheme.outlineVariant
        val marker = MaterialTheme.colorScheme.onSurface
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .padding(10.dp)
                    .pointerInput(samples.size, incs.size, span) {
                        detectTapGestures { off ->
                            val w = size.width.toFloat()
                            val tapT = now - ((1f - off.x / w) * span).toLong()
                            val tol = (span * 24f / w).toLong()
                            val inc = incs.firstOrNull { tapT >= it.start - tol && tapT <= it.end + tol }
                            if (inc != null) {
                                selStart = inc.start
                                selPt = null
                            } else {
                                val p = samples.minByOrNull { abs(it.t - tapT) }
                                selStart = null
                                selPt = if (p != null && abs(p.t - tapT) <= tol * 3) p else null
                            }
                        }
                    },
            ) {
                val w = size.width
                val h = size.height
                val top = okNet.sorted().let { if (it.isEmpty()) 100 else it[(it.size * 0.95).toInt().coerceAtMost(it.size - 1)] }
                    .coerceAtLeast(60).toFloat() * 1.2f
                fun x(t: Long) = w * (1f - (now - t).toFloat() / span).coerceIn(0f, 1f)
                fun y(v: Int) = h - h * (v / top).coerceIn(0f, 1f)
                drawLine(grid, Offset(0f, h), Offset(w, h), 2f)
                drawLine(grid, Offset(0f, 0f), Offset(w, 0f), 1f)
                for (inc in incs) {
                    val x0 = x(inc.start)
                    val x1 = max(x(inc.end), x0 + 8f)
                    val sel = inc.start == selStart
                    drawRect(Color(if (sel) 0xCCD93025 else 0x66D93025), Offset(x0, 0f), Size(x1 - x0, h))
                }
                var path = Path()
                var open = false
                var lastT = 0L
                for (s in samples) {
                    if (isBad(s) || (open && s.t - lastT > GAP)) {
                        if (open) {
                            drawPath(path, lineColor, style = Stroke(3f))
                            path = Path()
                            open = false
                        }
                    }
                    if (!isBad(s)) {
                        if (!open) {
                            path.moveTo(x(s.t), y(s.net))
                            open = true
                        } else {
                            path.lineTo(x(s.t), y(s.net))
                        }
                    }
                    lastT = s.t
                }
                if (open) drawPath(path, lineColor, style = Stroke(3f))
                selPt?.let { drawLine(marker, Offset(x(it.t), 0f), Offset(x(it.t), h), 3f) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("-$spanLabel", style = MaterialTheme.typography.labelSmall)
            Text(stringResource(R.string.mon_now), style = MaterialTheme.typography.labelSmall)
        }

        // Chi tiết điểm / sự cố đang chạm
        val selInc = incs.firstOrNull { it.start == selStart }
        val pt = selPt
        if (selInc != null || pt != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.inverseSurface),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(12.dp)) {
                    CompositionLocalColor(MaterialTheme.colorScheme.inverseOnSurface) {
                        if (selInc != null) {
                            IncidentText(selInc)
                        } else if (pt != null) {
                            Text(clock(pt.t, "HH:mm:ss"), fontWeight = FontWeight.Bold)
                            Text(
                                stringResource(R.string.mon_sel_point, ms(pt.net), ms(pt.router), wifiText(pt.w)),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        } else {
            Text(stringResource(R.string.mon_tap_hint), style = MaterialTheme.typography.bodySmall)
        }

        Text(stringResource(R.string.mon_avg, avgNet, avgRouter))
        val diag = when {
            incs.isEmpty() -> R.string.mon_diag_ok
            incs.last().cause == 0 -> R.string.mon_diag_isp
            incs.last().cause == 1 -> R.string.mon_diag_wifi
            else -> R.string.mon_diag_router
        }
        Text(stringResource(R.string.mon_diag, stringResource(diag)), fontWeight = FontWeight.SemiBold)

        Text(stringResource(R.string.mon_recent, incs.size), fontWeight = FontWeight.SemiBold)
        incs.takeLast(20).reversed().forEach { inc ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (inc.start == selStart) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(12.dp)) { IncidentText(inc) }
            }
        }
        if (incs.isNotEmpty()) Text(stringResource(R.string.mon_legend), style = MaterialTheme.typography.labelSmall)

        OutlinedButton(
            onClick = {
                MonitorLog.clear(ctx)
                samples = emptyList()
                selStart = null
                selPt = null
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.mon_clear)) }
    }
}

/** Đổi màu chữ mặc định cho khối con (dùng trên thẻ nền tối). */
@Composable
private fun CompositionLocalColor(color: Color, content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.material3.LocalContentColor provides color,
        content = content,
    )
}
