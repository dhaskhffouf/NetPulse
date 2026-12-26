package com.netpulse.app

import android.content.Intent
import android.os.Bundle
import android.Manifest
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.netpulse.app.ui.App
import com.netpulse.app.ui.NetPulseTheme
import com.netpulse.app.monitor.MonitorService
import com.netpulse.app.update.UpdateNotifier
import com.netpulse.app.work.Scheduler

class MainActivity : AppCompatActivity() {

    private val vm: AppViewModel by viewModels()
    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            applyTab(intent)
            vm.checkUpdate(manual = false, showDialog = true)
            Scheduler.apply(this)
            MonitorService.sync(this)
            UpdateNotifier.requestPermissionOnce(this) {
                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        setContent {
            NetPulseTheme {
                App(vm)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        vm.recheckIfStale()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        applyTab(intent)
    }

    private fun applyTab(i: Intent?) {
        val t = i?.getIntExtra("tab", -1) ?: -1
        if (t in 0..4) vm.tab = t
        val tp = i?.getIntExtra("tools_page", -1) ?: -1
        if (tp in 0..3) vm.toolsPage = tp
        if (i?.getBooleanExtra(UpdateNotifier.EXTRA_OPEN, false) == true && vm.update != null) vm.updateDialog = true
    }
}
