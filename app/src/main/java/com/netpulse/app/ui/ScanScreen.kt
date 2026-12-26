package com.netpulse.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.netpulse.app.AppViewModel
import com.netpulse.app.R
import com.netpulse.app.net.Host
import com.netpulse.app.net.Kind

@Composable
fun ScanScreen(vm: AppViewModel) {
    var sel by remember { mutableStateOf<Host?>(null) }

    LaunchedEffect(Unit) {
        if (!vm.scannedOnce) vm.startScan()
    }

    Column(Modifier.fillMaxSize().padding(14.dp)) {
        val lan = vm.lan
        Text(
            if (lan != null) {
                stringResource(R.string.scan_network, lan.ip, lan.gateway ?: "-")
            } else {
                stringResource(R.string.no_wifi)
            },
            style = MaterialTheme.typography.bodySmall,
        )
        val label = if (vm.scanning) {
            stringResource(R.string.scan_scanning, vm.scanDone, 254)
        } else {
            stringResource(R.string.scan_start)
        }
        Button(
            onClick = { vm.startScan() },
            enabled = !vm.scanning,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        ) { Text(label) }

        if (vm.scanning) {
            LinearProgressIndicator(
                progress = { vm.scanDone / 254f },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
        }
        if (vm.hosts.isNotEmpty()) {
            Text(
                stringResource(R.string.scan_found, vm.hosts.size),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(vm.hosts, key = { it.ip }) { h ->
                HostCard(h, vm.names[h.ip], vm.isNew(h)) { sel = h }
            }
        }
    }

    sel?.let { h ->
        var text by remember(h.ip) { mutableStateOf(vm.names[h.ip] ?: "") }
        AlertDialog(
            onDismissRequest = { sel = null },
            title = { Text(h.ip) },
            text = {
                Column {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text(stringResource(R.string.device_name_hint)) },
                        singleLine = true,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = {
                        vm.openPorts(h.ip)
                        sel = null
                    }) { Text(stringResource(R.string.scan_ports_btn)) }
                    if (!h.isSelf && !h.isRouter) {
                        Spacer(Modifier.height(6.dp))
                        val strange = vm.isNew(h)
                        OutlinedButton(onClick = {
                            vm.setTrust(h, strange)
                            sel = null
                        }) { Text(stringResource(if (strange) R.string.dev_trust else R.string.dev_untrust)) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.rename(h.ip, text.trim())
                    sel = null
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { sel = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun HostCard(h: Host, custom: String?, isNew: Boolean, onClick: () -> Unit) {
    val kindText = stringResource(kindLabel(h.kind))
    val sub = when {
        !custom.isNullOrBlank() -> custom
        h.isSelf -> stringResource(R.string.device_this)
        h.isRouter -> stringResource(R.string.device_router)
        h.name != null && h.kind != Kind.UNKNOWN -> "$kindText · ${h.name}"
        h.name != null -> h.name
        h.kind != Kind.UNKNOWN -> kindText
        else -> stringResource(R.string.device_unnamed)
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = if (isNew) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(h.kind.icon, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(end = 10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(h.ip, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    if (isNew) {
                        Text(
                            "  " + stringResource(R.string.dev_strange),
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                Text(
                    (if (!custom.isNullOrBlank()) "✎ " else "") + sub,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                )
            }
            Text("${h.ms} ms", color = Color(0xFF188038), fontWeight = FontWeight.SemiBold)
        }
    }
}
