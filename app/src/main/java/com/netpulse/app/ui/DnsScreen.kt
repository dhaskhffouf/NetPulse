package com.netpulse.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.netpulse.app.AppViewModel
import com.netpulse.app.R

@Composable
fun DnsScreen(vm: AppViewModel) {
    val rows = vm.dnsRows
    val best = rows.firstOrNull { it.ok > 0 }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BackHeader(R.string.tools_dns) { vm.toolsPage = 0 }
        Button(onClick = { vm.runDns() }, enabled = !vm.dnsRunning, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (vm.dnsRunning) R.string.dns_running else R.string.dns_run))
        }
        Text(stringResource(R.string.dns_note), style = MaterialTheme.typography.bodySmall)

        rows.forEach { r ->
            val isBest = r === best && !vm.dnsRunning
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(Modifier.padding(12.dp)) {
                    val title = if (r.name == "system") stringResource(R.string.dns_system) else "${r.ip} ${r.name}"
                    Text(title + if (isBest) "  ✓ " + stringResource(R.string.dns_best) else "", fontWeight = FontWeight.Bold)
                    if (r.ok == 0) {
                        Text(stringResource(R.string.dns_fail), color = Color(0xFFD93025), style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text(stringResource(R.string.dns_avg, r.avg.toInt(), r.ok, r.total), style = MaterialTheme.typography.bodySmall)
                        LinearProgressIndicator(
                            progress = { ((best?.avg ?: r.avg) / r.avg).toFloat().coerceIn(0.05f, 1f) },
                            color = if (isBest) Color(0xFF188038) else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        )
                    }
                }
            }
        }
        if (best != null && best.name != "system" && !vm.dnsRunning && best.privateDns != null) {
            Text(stringResource(R.string.dns_hint, "${best.ip} ${best.name}", best.privateDns), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
