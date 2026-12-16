package com.netpulse.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import com.netpulse.app.AppViewModel
import com.netpulse.app.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(vm: AppViewModel) {
    val titles = listOf(
        R.string.tab_scan,
        R.string.tab_speed,
        R.string.tab_tools,
        R.string.tab_wifi,
        R.string.tab_settings,
    )
    val icons = listOf("📡", "⚡", "🛠️", "📶", "⚙️")

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.app_name) + " · " + stringResource(titles[vm.tab]))
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        },
        bottomBar = {
            NavigationBar {
                titles.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = vm.tab == i,
                        onClick = { vm.tab = i },
                        icon = { Text(icons[i]) },
                        label = { Text(stringResource(t), maxLines = 1, fontSize = 11.sp) },
                    )
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            UpdateBanner(vm)
            Box(Modifier.weight(1f).fillMaxWidth()) {
            when (vm.tab) {
                0 -> ScanScreen(vm)
                1 -> SpeedScreen(vm)
                2 -> ToolsScreen(vm)
                3 -> WifiScreen(vm)
                else -> SettingsScreen(vm)
            }
            }
            UpdateDialog(vm)
        }
    }
}
