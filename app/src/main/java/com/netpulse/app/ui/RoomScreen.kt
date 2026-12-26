package com.netpulse.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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

private fun rssiColor(r: Int) = when {
    r >= -60 -> Color(0xFF188038)
    r >= -72 -> Color(0xFFE37400)
    else -> Color(0xFFD93025)
}

@Composable
fun RoomScreen(vm: AppViewModel) {
    var name by remember { mutableStateOf("") }
    val rooms = vm.rooms.sortedByDescending { it.rssi }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BackHeader(R.string.wifi_rooms) { vm.wifiPage = 0 }
        Text(stringResource(R.string.room_hint), style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.room_name_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { vm.measureRoom(name.trim()) },
            enabled = name.isNotBlank() && !vm.roomMeasuring,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(if (vm.roomMeasuring) R.string.room_measuring else R.string.room_measure)) }
        if (vm.roomMeasuring) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        if (vm.roomError) Text(stringResource(R.string.room_no_wifi), color = MaterialTheme.colorScheme.error)

        rooms.forEach { r ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(r.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("${r.rssi} dBm", color = rssiColor(r.rssi), fontWeight = FontWeight.Bold)
                        TextButton(onClick = { vm.deleteRoom(r.name) }) { Text("✕") }
                    }
                    LinearProgressIndicator(
                        progress = { ((r.rssi + 95) / 55f).coerceIn(0.03f, 1f) },
                        color = rssiColor(r.rssi),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        if (rooms.size >= 2) {
            Text(stringResource(R.string.room_weakest, rooms.last().name), fontWeight = FontWeight.SemiBold)
        } else if (rooms.isEmpty()) {
            Text(stringResource(R.string.room_empty))
        }
    }
}
