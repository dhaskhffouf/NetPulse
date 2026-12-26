package com.netpulse.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.compose.material3.Switch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.netpulse.app.AppViewModel
import com.netpulse.app.R

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val tags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
    val current = when {
        tags.startsWith("vi") -> "vi"
        tags.startsWith("en") -> "en"
        else -> ""
    }

    fun setLang(tag: String) {
        AppCompatDelegate.setApplicationLocales(
            if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList()
            else LocaleListCompat.forLanguageTags(tag),
        )
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun askNotif() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val version = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
    } catch (_: Exception) {
        ""
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            stringResource(R.string.settings_language),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = current == "vi",
                onClick = { setLang("vi") },
                label = { Text(stringResource(R.string.lang_vi)) },
            )
            FilterChip(
                selected = current == "en",
                onClick = { setLang("en") },
                label = { Text(stringResource(R.string.lang_en)) },
            )
            FilterChip(
                selected = current == "",
                onClick = { setLang("") },
                label = { Text(stringResource(R.string.lang_system)) },
            )
        }

        HorizontalDivider()
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.set_bgscan), modifier = Modifier.weight(1f))
            Switch(checked = vm.bgScan, onCheckedChange = {
                vm.updateBgScan(it)
                if (it) askNotif()
            })
        }
        if (vm.bgScan) {
            Text(stringResource(R.string.set_interval), style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 60).forEach { m ->
                    FilterChip(
                        selected = vm.bgInterval == m,
                        onClick = { vm.updateBgInterval(m) },
                        label = { Text(stringResource(R.string.set_minutes, m)) },
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.set_monitor), modifier = Modifier.weight(1f))
            Switch(checked = vm.monitorOn, onCheckedChange = {
                vm.setMonitor(it)
                if (it) askNotif()
            })
        }

        HorizontalDivider()
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.settings_theme))
            Text(
                stringResource(R.string.theme_system),
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
        }

        HorizontalDivider()
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.clear_history))
            TextButton(onClick = { vm.clearHistory() }) { Text(stringResource(R.string.clear)) }
        }

        HorizontalDivider()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.version))
            Text(version)
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val msg = vm.updateMsg?.let { stringResource(it) }
                ?: vm.update?.let { stringResource(R.string.update_available, it.tag) }
                ?: ""
            Text(msg, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.checkUpdate(manual = true, showDialog = true) }, enabled = !vm.updateChecking) {
                Text(stringResource(if (vm.updateChecking) R.string.update_checking else R.string.update_check))
            }
        }
    }
}
