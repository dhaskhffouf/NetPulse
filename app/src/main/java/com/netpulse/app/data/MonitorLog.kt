package com.netpulse.app.data

import android.content.Context
import java.io.File

/** router / net: mili giây, -1 = không phản hồi. */
/** w: 0 = mất Wi-Fi, 1 = Wi-Fi không ra internet, 2 = bình thường. */
data class Sample(val t: Long, val router: Int, val net: Int, val w: Int = 2)

object MonitorLog {
    private fun file(ctx: Context) = File(ctx.applicationContext.filesDir, "monitor.csv")

    @Synchronized
    fun append(ctx: Context, s: Sample) {
        file(ctx).appendText("${s.t},${s.router},${s.net},${s.w}\n")
    }

    @Synchronized
    fun load(ctx: Context, since: Long): List<Sample> {
        val f = file(ctx)
        if (!f.exists()) return emptyList()
        val out = ArrayList<Sample>()
        f.forEachLine { line ->
            val p = line.split(',')
            if (p.size >= 3) {
                val t = p[0].toLongOrNull()
                val r = p[1].toIntOrNull()
                val n = p[2].toIntOrNull()
                val w = p.getOrNull(3)?.toIntOrNull() ?: (if (n != null && n >= 0) 2 else 1)
                if (t != null && r != null && n != null && t >= since) out.add(Sample(t, r, n, w))
            }
        }
        return out
    }

    @Synchronized
    fun trim(ctx: Context, keepMs: Long = 24 * 3600_000L) {
        val keep = load(ctx, System.currentTimeMillis() - keepMs)
        file(ctx).writeText(keep.joinToString("") { "${it.t},${it.router},${it.net},${it.w}\n" })
    }

    @Synchronized
    fun clear(ctx: Context) {
        file(ctx).delete()
    }
}
