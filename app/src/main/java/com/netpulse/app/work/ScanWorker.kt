package com.netpulse.app.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.netpulse.app.data.Store
import com.netpulse.app.net.NetUtils
import com.netpulse.app.net.WifiHelper
import com.netpulse.app.net.keys
import com.netpulse.app.notify.Alerts
import java.util.concurrent.TimeUnit

/** Quét mạng nền định kỳ; báo khi có thiết bị chưa từng được tin cậy. */
class ScanWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val store = Store(ctx)
        val info = NetUtils.lanInfo(ctx) ?: return Result.success()
        val found = NetUtils.collectHosts(info)
        if (found.isEmpty()) return Result.success()
        store.lastDevices = found.size

        if (!store.baselineDone) {
            store.addTrusted(found.flatMap { it.keys() })
            store.baselineDone = true
            return Result.success()
        }
        val trusted = store.trusted()
        val alerted = store.alerted()
        val fresh = found.filter { h ->
            !h.isSelf && !h.isRouter &&
                h.keys().none { it in trusted } && h.keys().none { it in alerted }
        }
        if (fresh.isNotEmpty()) {
            val ssid = WifiHelper.current(ctx)?.ssid?.takeIf { it.isNotBlank() }
                ?: store.lastSsid.ifBlank { "Wi-Fi" }
            Alerts.strangers(ctx, ssid, fresh.map { it.ip + (it.name?.let { n -> " · $n" } ?: "") })
            store.addAlerted(fresh.flatMap { it.keys() })
        }
        return Result.success()
    }
}

object Scheduler {
    fun apply(ctx: Context) {
        val store = Store(ctx)
        val wm = WorkManager.getInstance(ctx.applicationContext)
        if (store.bgScan) {
            val req = PeriodicWorkRequestBuilder<ScanWorker>(store.bgInterval.toLong(), TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                .build()
            wm.enqueueUniquePeriodicWork("bgscan", ExistingPeriodicWorkPolicy.UPDATE, req)
        } else {
            wm.cancelUniqueWork("bgscan")
        }
    }
}
