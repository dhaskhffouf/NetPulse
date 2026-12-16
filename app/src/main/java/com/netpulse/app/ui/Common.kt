package com.netpulse.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
