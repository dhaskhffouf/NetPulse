package com.netpulse.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.netpulse.app.MainActivity
import com.netpulse.app.R
import com.netpulse.app.data.Store
import com.netpulse.app.net.NetUtils
import com.netpulse.app.net.WifiHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class NetPulseWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) render(context, manager, id)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val pending = goAsync()
            val app = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    withTimeoutOrNull(9000) { measureQuick(app) }
                } catch (_: Exception) {
                } finally {
                    updateAll(app)
                    pending.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.netpulse.app.WIDGET_REFRESH"

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, NetPulseWidget::class.java))
            for (id in ids) render(ctx, mgr, id)
        }

        private suspend fun measureQuick(ctx: Context) {
            val store = Store(ctx)
            val ps = NetUtils.tcpPing(6)
            val down = NetUtils.download(maxMs = 3500, bytes = 10_000_000)
            val g = NetUtils.grade(down, ps.avg, ps.loss)
            store.addRecord(
                Store.Rec(System.currentTimeMillis(), down, 0.0, ps.avg, ps.jitter, ps.loss, g),
            )
            WifiHelper.current(ctx)?.ssid?.takeIf { it.isNotBlank() }?.let { store.lastSsid = it }
        }

        private fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
            val store = Store(ctx)
            val last = store.history().lastOrNull()
            val v = RemoteViews(ctx.packageName, R.layout.widget_netpulse)

            v.setTextViewText(R.id.w_ssid, store.lastSsid.ifBlank { ctx.getString(R.string.app_name) })
            if (last != null) {
                v.setTextViewText(R.id.w_speed, String.format("%.0f Mbps", last.down))
                val label = when (last.grade) {
                    2 -> ctx.getString(R.string.q_good)
                    1 -> ctx.getString(R.string.q_ok)
                    else -> ctx.getString(R.string.q_bad)
                }
                val color = when (last.grade) {
                    2 -> Color.parseColor("#188038")
                    1 -> Color.parseColor("#E37400")
                    else -> Color.parseColor("#D93025")
                }
                v.setTextViewText(R.id.w_grade, label)
                v.setTextColor(R.id.w_grade, color)
                v.setTextViewText(
                    R.id.w_ping,
                    "Ping ${last.ping.toInt()} ms · " + ctx.getString(R.string.widget_devices, store.lastDevices),
                )
            } else {
                v.setTextViewText(R.id.w_speed, "—")
                v.setTextViewText(R.id.w_grade, "")
                v.setTextViewText(R.id.w_ping, ctx.getString(R.string.widget_no_data))
            }

            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

            val refresh = Intent(ctx, NetPulseWidget::class.java).setAction(ACTION_REFRESH)
            v.setOnClickPendingIntent(
                R.id.w_refresh,
                PendingIntent.getBroadcast(ctx, 0, refresh, flags),
            )

            val open = Intent(ctx, MainActivity::class.java)
                .putExtra("tab", 1)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            v.setOnClickPendingIntent(
                R.id.w_root,
                PendingIntent.getActivity(ctx, 1, open, flags),
            )

            mgr.updateAppWidget(id, v)
        }
    }
}
