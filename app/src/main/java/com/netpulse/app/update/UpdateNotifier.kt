package com.netpulse.app.update

import android.Manifest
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

/** Thông báo hệ thống "Có bản mới" — mỗi phiên bản chỉ báo một lần. */
object UpdateNotifier {
    private const val CHANNEL = "update"
    private const val NOTIF_ID = 4201
    const val EXTRA_OPEN = "open_update"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("netpulse_update", Context.MODE_PRIVATE)

    /** Xin quyền POST_NOTIFICATIONS (Android 13+) đúng một lần. */
    fun requestPermissionOnce(ctx: Context, launch: () -> Unit) {
        if (Build.VERSION.SDK_INT < 33) return
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) return
        val p = prefs(ctx)
        if (p.getBoolean("asked", false)) return
        p.edit().putBoolean("asked", true).apply()
        launch()
    }

    fun notifyOnce(ctx: Context, info: Updater.Info) {
        val p = prefs(ctx)
        if (p.getString("notified_tag", "") == info.tag) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) return

        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, ctx.getString(R.string.update_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            ctx,
            0,
            Intent(ctx, MainActivity::class.java)
                .putExtra(EXTRA_OPEN, true)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(ctx.getString(R.string.update_available, info.tag))
            .setContentText(ctx.getString(R.string.update_tap))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIF_ID, n)
        p.edit().putString("notified_tag", info.tag).apply()
    }
}
