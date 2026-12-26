package com.netpulse.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netpulse.app.AppViewModel
import com.netpulse.app.R

@Composable
fun SafetyScreen(vm: AppViewModel) {
    val rep = vm.safeReport
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BackHeader(R.string.tools_safety) { vm.toolsPage = 0 }
        Button(onClick = { vm.runSafety() }, enabled = !vm.safeRunning, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (vm.safeRunning) R.string.safe_running else R.string.safe_run))
        }
        if (rep == null) return@Column

        val color = if (rep.score >= 80) Color(0xFF188038) else if (rep.score >= 50) Color(0xFFE37400) else Color(0xFFD93025)
        Box(Modifier.align(Alignment.CenterHorizontally).size(110.dp).border(10.dp, color, CircleShape), contentAlignment = Alignment.Center) {
            Text(rep.score.toString(), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = color)
        }
        Text(
            stringResource(if (rep.score >= 80) R.string.safe_good else if (rep.score >= 50) R.string.safe_mid else R.string.safe_bad),
            color = color,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Text(stringResource(R.string.safe_checked, rep.checked), style = MaterialTheme.typography.bodySmall)
        rep.wifi?.let {
            Text(stringResource(R.string.safe_wifi, it.type) + if (it.wps) " · " + stringResource(R.string.safe_wps) else "")
        }
        if (rep.items.isEmpty()) Text(stringResource(R.string.safe_none))

        rep.items.forEach { f ->
            val lvColor = when (f.level) { 2 -> Color(0xFFD93025); 1 -> Color(0xFFE37400); else -> Color(0xFF188038) }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (f.isNew || f.level == 2) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.surfaceVariant,
                ),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            f.ip + (if (f.label.isNotBlank()) " · ${f.label}" else "") +
                                (if (f.isNew) "  " + stringResource(R.string.dev_strange) else ""),
                            fontWeight = FontWeight.Bold,
                        )
                        if (f.ports.isNotEmpty()) {
                            Text(
                                stringResource(R.string.safe_open_ports, f.ports.joinToString { "${it.second} (${it.first})" }),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    Text(
                        stringResource(when (f.level) { 2 -> R.string.safe_lv_danger; 1 -> R.string.safe_lv_warn; else -> R.string.safe_lv_ok }),
                        color = lvColor,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        val tips = buildList {
            if ("danger" in rep.flags) add(R.string.adv_danger)
            if ("router_http" in rep.flags) add(R.string.adv_router)
            if ("strange" in rep.flags) add(R.string.adv_strange)
            if ("wifi_weak" in rep.flags) add(R.string.adv_wifi)
            if ("wps" in rep.flags) add(R.string.adv_wps)
            if ("camera" in rep.flags) add(R.string.adv_camera)
        }
        if (tips.isNotEmpty()) {
            Text(stringResource(R.string.safe_tips), fontWeight = FontWeight.SemiBold)
            tips.forEach { Text("• " + stringResource(it), style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
