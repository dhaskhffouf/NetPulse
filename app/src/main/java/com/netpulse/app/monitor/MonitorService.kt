package com.netpulse.app.monitor

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.netpulse.app.data.MonitorLog
import com.netpulse.app.data.Sample
import com.netpulse.app.data.Store
import com.netpulse.app.net.NetUtils
import com.netpulse.app.notify.Alerts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Ping router + internet mỗi 30 giây, ghi lại 24 giờ và báo khi mất mạng. */
class MonitorService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceCompat.startForeground(
            this, Alerts.ID_MON, Alerts.monitorNotification(this),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
        if (job?.isActive != true) job = scope.launch { loop() }
        return START_STICKY
    }

    private suspend fun loop() {
        val ctx = applicationContext
        MonitorLog.trim(ctx)
        var failStart = 0L
        var routerOk = false
        var n = 0
        while (scope.isActive) {
            val gw = NetUtils.lanInfo(ctx)?.gateway
            val t = System.currentTimeMillis()
            val router = if (gw != null) NetUtils.pingMs(gw) else -1
            val net = NetUtils.tcpOnce()
            MonitorLog.append(ctx, Sample(t, router, net))
            if (net < 0) {
                if (failStart == 0L) {
                    failStart = t
                    routerOk = false
                }
                if (router >= 0) routerOk = true
            } else if (failStart != 0L) {
                val sec = (t - failStart) / 1000
                failStart = 0L
                if (sec >= 45) Alerts.outage(ctx, sec, routerOk)
            }
            if (++n % 200 == 0) MonitorLog.trim(ctx)
            delay(30_000)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        /** Bật hoặc tắt dịch vụ theo cài đặt. Gọi khi mở app và khi đổi công tắc. */
        fun sync(ctx: Context) {
            val app = ctx.applicationContext
            try {
                val i = Intent(app, MonitorService::class.java)
                if (Store(app).monitorOn) ContextCompat.startForegroundService(app, i) else app.stopService(i)
            } catch (_: Exception) {
            }
        }
    }
}
