package com.netpulse.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.netpulse.app.R

@Composable
fun gradeText(g: Int): String = when (g) {
    2 -> stringResource(R.string.q_good)
    1 -> stringResource(R.string.q_ok)
    0 -> stringResource(R.string.q_bad)
    else -> "—"
}

fun gradeColor(g: Int): Color = when (g) {
    2 -> Color(0xFF188038)
    1 -> Color(0xFFE37400)
    0 -> Color(0xFFD93025)
    else -> Color.Gray
}

@Composable
fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}

fun kindLabel(k: com.netpulse.app.net.Kind): Int = when (k) {
    com.netpulse.app.net.Kind.ROUTER -> R.string.device_router
    com.netpulse.app.net.Kind.PHONE -> R.string.kind_phone
    com.netpulse.app.net.Kind.COMPUTER -> R.string.kind_computer
    com.netpulse.app.net.Kind.TV -> R.string.kind_tv
    com.netpulse.app.net.Kind.PRINTER -> R.string.kind_printer
    com.netpulse.app.net.Kind.CAMERA -> R.string.kind_camera
    com.netpulse.app.net.Kind.SPEAKER -> R.string.kind_speaker
    com.netpulse.app.net.Kind.IOT -> R.string.kind_iot
    com.netpulse.app.net.Kind.UNKNOWN -> R.string.device_unnamed
}

/** Thẻ lớn bấm được, dùng cho menu công cụ. */
@Composable
fun ToolCard(icon: String, title: Int, sub: Int, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(icon, style = MaterialTheme.typography.headlineSmall)
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), fontWeight = FontWeight.Bold)
                Text(stringResource(sub), style = MaterialTheme.typography.bodySmall)
            }
            Text("›", style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
fun BackHeader(title: Int, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text("‹ " + stringResource(R.string.back)) }
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}
