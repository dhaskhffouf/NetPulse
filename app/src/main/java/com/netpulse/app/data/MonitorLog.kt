package com.netpulse.app.data

import android.content.Context
import java.io.File

/** router / net: mili giây, -1 = không phản hồi. */
data class Sample(val t: Long, val router: Int, val net: Int)

object MonitorLog {
    private fun file(ctx: Context) = File(ctx.applicationContext.filesDir, "monitor.csv")

    @Synchronized
    fun append(ctx: Context, s: Sample) {
        file(ctx).appendText("${s.t},${s.router},${s.net}\n")
    }

    @Synchronized
    fun load(ctx: Context, since: Long): List<Sample> {
        val f = file(ctx)
        if (!f.exists()) return emptyList()
        val out = ArrayList<Sample>()
        f.forEachLine { line ->
            val p = line.split(',')
            if (p.size == 3) {
                val t = p[0].toLongOrNull()
                val r = p[1].toIntOrNull()
                val n = p[2].toIntOrNull()
                if (t != null && r != null && n != null && t >= since) out.add(Sample(t, r, n))
            }
        }
        return out
    }

    @Synchronized
    fun trim(ctx: Context, keepMs: Long = 24 * 3600_000L) {
        val keep = load(ctx, System.currentTimeMillis() - keepMs)
        file(ctx).writeText(keep.joinToString("") { "${it.t},${it.router},${it.net}\n" })
    }

    @Synchronized
    fun clear(ctx: Context) {
        file(ctx).delete()
    }
}
