package com.netpulse.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netpulse.app.AppViewModel
import com.netpulse.app.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SpeedScreen(vm: AppViewModel) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Card(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val upPhase = vm.stage == 3
                SpeedGauge(
                    value = if (upPhase) vm.curUp else vm.curDown,
                    label = stringResource(if (upPhase) R.string.upload else R.string.download),
                )
                Spacer(Modifier.height(8.dp))
                if (vm.curGrade >= 0) {
                    val c = gradeColor(vm.curGrade)
                    Surface(color = c.copy(alpha = 0.15f), shape = RoundedCornerShape(10.dp)) {
                        Text(
                            stringResource(R.string.quality) + ": " + gradeText(vm.curGrade),
                            color = c,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        val label = stringResource(
            when (vm.stage) {
                1 -> R.string.stage_ping
                2 -> R.string.stage_down
                3 -> R.string.stage_up
                else -> R.string.speed_start
            },
        )
        Button(
            onClick = { vm.startSpeed() },
            enabled = !vm.speedRunning,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(label) }

        if (vm.speedError) {
            Text(stringResource(R.string.speed_error), color = gradeColor(0))
        }

        val hasPing = vm.curPing > 0.0
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard(
                stringResource(R.string.download),
                if (vm.curDown > 0.0) String.format("%.1f Mbps", vm.curDown) else "—",
                Modifier.weight(1f),
            )
            StatCard(
                stringResource(R.string.upload),
                if (vm.curUp > 0.0) String.format("%.1f Mbps", vm.curUp) else "—",
                Modifier.weight(1f),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard(
                stringResource(R.string.ping),
                if (hasPing) String.format("%.0f ms", vm.curPing) else "—",
                Modifier.weight(1f),
            )
            StatCard(
                stringResource(R.string.jitter),
                if (hasPing) String.format("%.0f ms", vm.curJitter) else "—",
                Modifier.weight(1f),
            )
            StatCard(
                stringResource(R.string.loss),
                if (hasPing) String.format("%.0f%%", vm.curLoss) else "—",
                Modifier.weight(1f),
            )
        }

        Text(
            stringResource(R.string.history_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        if (vm.history.isEmpty()) {
            Text(stringResource(R.string.history_empty), style = MaterialTheme.typography.bodySmall)
        } else {
            HistoryChart(vm.history.takeLast(12).map { it.down })
            val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
            vm.history.takeLast(5).reversed().forEach { r ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(fmt.format(Date(r.t)), style = MaterialTheme.typography.bodySmall)
                            Text(
                                String.format("%.1f Mbps · %.0f ms", r.down, r.ping),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(gradeText(r.grade), color = gradeColor(r.grade), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryChart(values: List<Double>) {
    val line = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.surfaceVariant
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(130.dp)
            .background(bg, RoundedCornerShape(12.dp)),
    ) {
        if (values.size < 2) return@Canvas
        val mx = values.max().coerceAtLeast(1.0)
        val pad = 16.dp.toPx()
        val w = size.width - 2 * pad
        val h = size.height - 2 * pad
        val pts = values.mapIndexed { i, v ->
            Offset(pad + w * i / (values.size - 1), pad + h * (1 - (v / mx)).toFloat())
        }
        for (i in 0 until pts.size - 1) {
            drawLine(line, pts[i], pts[i + 1], strokeWidth = 3.dp.toPx())
        }
        pts.forEach { drawCircle(line, 4.dp.toPx(), it) }
    }
}
