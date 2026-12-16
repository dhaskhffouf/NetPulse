package com.netpulse.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.netpulse.app.ui.App
import com.netpulse.app.ui.NetPulseTheme

class MainActivity : AppCompatActivity() {

    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) applyTab(intent)
        setContent {
            NetPulseTheme {
                App(vm)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        applyTab(intent)
    }

    private fun applyTab(i: Intent?) {
        val t = i?.getIntExtra("tab", -1) ?: -1
        if (t in 0..4) vm.tab = t
    }
}
