package com.netpulse.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.netpulse.app.AppViewModel
import com.netpulse.app.R
import com.netpulse.app.update.Updater

/** Thẻ "Có bản mới" ở đầu màn hình, giữ đến khi cập nhật. */
@Composable
fun UpdateBanner(vm: AppViewModel) {
    val info = vm.update ?: return
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = Modifier.fillMaxWidth().clickable { vm.updateDialog = true },
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.update_available, info.tag),
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(stringResource(R.string.update_view), color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun UpdateDialog(vm: AppViewModel) {
    val info = vm.update
    if (!vm.updateDialog || info == null) return
    val ctx = LocalContext.current
    val downloading = vm.updateProgress >= 0f
    AlertDialog(
        onDismissRequest = { vm.dismissUpdate() },
        title = { Text(stringResource(R.string.update_available, info.tag)) },
        text = {
            Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.update_versions, Updater.installedVersion(ctx), info.tag))
                if (info.notes.isNotEmpty()) {
                    Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                        Text(info.notes, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (downloading) {
                    LinearProgressIndicator(progress = { vm.updateProgress }, modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.update_downloading, (vm.updateProgress * 100).toInt()))
                }
                vm.updateError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.startUpdate() }, enabled = !downloading) {
                Text(stringResource(R.string.update_now))
            }
        },
        dismissButton = {
            TextButton(onClick = { vm.dismissUpdate() }) { Text(stringResource(R.string.update_later)) }
        },
    )
}
