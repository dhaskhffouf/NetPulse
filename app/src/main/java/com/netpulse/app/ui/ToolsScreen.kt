package com.netpulse.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netpulse.app.AppViewModel
import com.netpulse.app.R

@Composable
fun ToolsScreen(vm: AppViewModel) {
    if (vm.toolsPage != 0) {
        BackHandler { vm.toolsPage = 0 }
        when (vm.toolsPage) {
            1 -> MonitorScreen(vm)
            2 -> SafetyScreen(vm)
            else -> DnsScreen(vm)
        }
        return
    }
    val modes = listOf(R.string.tool_ping, R.string.tool_trace, R.string.tool_ports, R.string.tool_dns)

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ToolCard("📈", R.string.tools_monitor, R.string.tools_monitor_sub) { vm.toolsPage = 1 }
        ToolCard("🛡️", R.string.tools_safety, R.string.tools_safety_sub) { vm.toolsPage = 2 }
        ToolCard("🌐", R.string.tools_dns, R.string.tools_dns_sub) { vm.toolsPage = 3 }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            modes.forEachIndexed { i, m ->
                FilterChip(
                    selected = vm.toolMode == i,
                    onClick = { vm.setMode(i) },
                    label = { Text(stringResource(m), maxLines = 1, fontSize = 12.sp) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        OutlinedTextField(
            value = vm.toolHost,
            onValueChange = { vm.toolHost = it },
            label = { Text(stringResource(R.string.host_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        if (vm.toolRunning) {
            Button(onClick = { vm.stopTool() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.stop))
            }
        } else {
            Button(
                onClick = { vm.runTool() },
                enabled = vm.toolHost.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.run)) }
        }

        if (vm.toolMode == 2) {
            vm.portRows.forEach { (port, name, open) ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("$port  $name", fontWeight = if (open) FontWeight.Bold else FontWeight.Normal)
                        Text(
                            stringResource(if (open) R.string.port_open else R.string.port_closed),
                            color = if (open) Color(0xFF188038) else Color.Gray,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        } else if (vm.toolLines.isNotEmpty()) {
            Text(
                vm.toolLines.joinToString("\n"),
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                color = Color(0xFF9BE28F),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF101828), RoundedCornerShape(10.dp))
                    .padding(10.dp),
            )
        }
    }
}
