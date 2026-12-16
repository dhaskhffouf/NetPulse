package com.netpulse.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class Store(ctx: Context) {

    data class Rec(
        val t: Long,
        val down: Double,
        val up: Double,
        val ping: Double,
        val jitter: Double,
        val loss: Double,
        val grade: Int,
    )

    private val sp = ctx.applicationContext.getSharedPreferences("netpulse", Context.MODE_PRIVATE)

    fun names(): Map<String, String> {
        val j = JSONObject(sp.getString("names", "{}") ?: "{}")
        val m = mutableMapOf<String, String>()
        for (k in j.keys()) m[k] = j.getString(k)
        return m
    }

    fun setName(ip: String, name: String) {
        val j = JSONObject(sp.getString("names", "{}") ?: "{}")
        if (name.isBlank()) j.remove(ip) else j.put(ip, name)
        sp.edit().putString("names", j.toString()).apply()
    }

    fun history(): List<Rec> {
        val a = JSONArray(sp.getString("history", "[]") ?: "[]")
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Rec(
                o.getLong("t"), o.getDouble("down"), o.getDouble("up"),
                o.getDouble("ping"), o.getDouble("jitter"), o.getDouble("loss"), o.getInt("grade"),
            )
        }
    }

    fun addRecord(r: Rec) {
        val list = (history() + r).takeLast(30)
        val a = JSONArray()
        for (x in list) {
            a.put(
                JSONObject()
                    .put("t", x.t)
                    .put("down", x.down)
                    .put("up", x.up)
                    .put("ping", x.ping)
                    .put("jitter", x.jitter)
                    .put("loss", x.loss)
                    .put("grade", x.grade),
            )
        }
        sp.edit().putString("history", a.toString()).apply()
    }

    fun clearHistory() {
        sp.edit().remove("history").apply()
    }

    var lastDevices: Int
        get() = sp.getInt("devices", 0)
        set(v) {
            sp.edit().putInt("devices", v).apply()
        }

    var lastSsid: String
        get() = sp.getString("ssid", "") ?: ""
        set(v) {
            sp.edit().putString("ssid", v).apply()
        }
}
