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
        var wifiLost = false
        var routerSeen = false
        var preNet = -1
        var lastGoodNet = -1
        var lastWifiAt = 0L
        var n = 0
        while (scope.isActive) {
            val m = NetUtils.wifiMeasure(ctx)
            val t = System.currentTimeMillis()
            // Wi-Fi đang tắt, hoặc đã rời vùng Wi-Fi quá 3 phút: không tính là sự cố
            val away = m != null && m.w == 0 && lastWifiAt != 0L && t - lastWifiAt > 180_000
            if (m == null || away) {
                failStart = 0L
                delay(30_000)
                continue
            }
            if (m.w >= 1) lastWifiAt = t
            MonitorLog.append(ctx, Sample(t, m.router, m.net, m.w))
            val bad = m.w == 0 || m.net < 0
            if (bad) {
                if (failStart == 0L) {
                    failStart = t
                    wifiLost = false
                    routerSeen = false
                    preNet = lastGoodNet
                }
                if (m.w == 0) wifiLost = true
                if (m.router >= 0) routerSeen = true
            } else {
                if (failStart != 0L) {
                    val sec = (t - failStart) / 1000
                    failStart = 0L
                    val cause = if (wifiLost) 1 else if (routerSeen) 0 else 2
                    if (sec >= 10) Alerts.outage(ctx, sec, cause, preNet)
                }
                lastGoodNet = m.net
            }
            if (++n % 400 == 0) MonitorLog.trim(ctx)
            // có lỗi thì đo dày để biết đúng thời gian mất
            delay(if (bad) 5_000 else 30_000)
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
