package com.netpulse.app.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.netpulse.app.MainActivity
import com.netpulse.app.R

/** Thông báo cảnh báo thiết bị lạ, mất mạng và thông báo của dịch vụ giám sát. */
object Alerts {
    private const val CH_ALERT = "alert"
    private const val CH_MON = "monitor"
    const val ID_MON = 4300
    private const val ID_STRANGE = 4301
    private const val ID_OUTAGE = 4302

    private fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_ALERT, ctx.getString(R.string.alert_channel), NotificationManager.IMPORTANCE_HIGH),
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_MON, ctx.getString(R.string.monitor_channel), NotificationManager.IMPORTANCE_LOW),
        )
    }

    private fun canNotify(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    private fun open(ctx: Context, tab: Int, toolsPage: Int, req: Int): PendingIntent =
        PendingIntent.getActivity(
            ctx,
            req,
            Intent(ctx, MainActivity::class.java)
                .putExtra("tab", tab)
                .putExtra("tools_page", toolsPage)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun strangers(ctx: Context, ssid: String, lines: List<String>) {
        if (!canNotify(ctx) || lines.isEmpty()) return
        channels(ctx)
        val text = lines.joinToString("\n")
        val n = NotificationCompat.Builder(ctx, CH_ALERT)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(ctx.getString(R.string.alert_strange_title, ssid))
            .setContentText(lines.first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open(ctx, 0, -1, 1))
            .setAutoCancel(true)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(ID_STRANGE, n)
    }

    /** cause: 0 = nhà mạng, 1 = mất Wi-Fi, 2 = router không phản hồi. */
    fun outage(ctx: Context, seconds: Long, cause: Int, preNet: Int) {
        if (!canNotify(ctx)) return
        channels(ctx)
        val reason = ctx.getString(
            when (cause) {
                0 -> R.string.outage_isp
                1 -> R.string.outage_wifi
                else -> R.string.outage_lan
            },
        ) + if (preNet >= 0) " · " + ctx.getString(R.string.outage_before, preNet) else ""
        val n = NotificationCompat.Builder(ctx, CH_ALERT)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(ctx.getString(R.string.outage_title, seconds))
            .setContentText(reason)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reason))
            .setContentIntent(open(ctx, 2, 1, 2))
            .setAutoCancel(true)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(ID_OUTAGE, n)
    }

    fun monitorNotification(ctx: Context): Notification {
        channels(ctx)
        return NotificationCompat.Builder(ctx, CH_MON)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(ctx.getString(R.string.app_name))
            .setContentText(ctx.getString(R.string.monitoring_text))
            .setContentIntent(open(ctx, 2, 1, 3))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }
}
