package com.netpulse.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Cập nhật OTA qua GitHub Releases (giống Mốc Video). */
object Updater {
    const val REPO = "dhaskhffouf/NetPulse"
    const val RECHECK_MS = 3 * 60 * 60 * 1000L

    data class Info(val tag: String, val notes: String, val url: String, val size: Long)

    fun installedVersion(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
    } catch (_: Exception) {
        ""
    }

    /** So sánh số theo từng đoạn, bỏ chữ v đầu: "v1.10" > "1.9". */
    fun isNewer(remote: String, local: String): Boolean {
        fun parts(s: String) = s.trim().trimStart('v', 'V')
            .split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.map { it.toLongOrNull() ?: 0L }
        val a = parts(remote)
        val b = parts(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0L }
            val y = b.getOrElse(i) { 0L }
            if (x != y) return x > y
        }
        return false
    }

    /** Trả về null nếu chưa có bản phát hành nào kèm file .apk; ném lỗi nếu mạng hỏng. */
    suspend fun fetchLatest(): Info? = withContext(Dispatchers.IO) {
        val c = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "NetPulse-Updater")
        try {
            if (c.responseCode == 404) return@withContext null
            if (c.responseCode !in 200..299) throw java.io.IOException("HTTP ${c.responseCode}")
            val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val assets = j.optJSONArray("assets") ?: return@withContext null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                    return@withContext Info(
                        tag = j.optString("tag_name"),
                        notes = j.optString("body").trim(),
                        url = a.getString("browser_download_url"),
                        size = a.optLong("size", 0),
                    )
                }
            }
            null
        } finally {
            c.disconnect()
        }
    }

    /** Tải APK về cache/updates, báo tiến độ 0..1. */
    suspend fun download(ctx: Context, info: Info, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val out = File(dir, "NetPulse-${info.tag}.apk")
            val c = URL(info.url).openConnection() as HttpURLConnection
            c.connectTimeout = 10000
            c.readTimeout = 15000
            c.instanceFollowRedirects = true
            try {
                val len = c.contentLengthLong.takeIf { it > 0 } ?: info.size
                var got = 0L
                var last = 0L
                c.inputStream.use { s ->
                    out.outputStream().use { o ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val r = s.read(buf)
                            if (r < 0) break
                            o.write(buf, 0, r)
                            got += r
                            val now = System.nanoTime()
                            if (len > 0 && now - last > 100_000_000L) {
                                last = now
                                onProgress((got.toFloat() / len).coerceIn(0f, 1f))
                            }
                            ensureActive()
                        }
                    }
                }
                onProgress(1f)
                out
            } catch (e: Exception) {
                out.delete()
                throw e
            } finally {
                c.disconnect()
            }
        }

    fun canInstall(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    fun openInstallSettings(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun install(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", apk)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
