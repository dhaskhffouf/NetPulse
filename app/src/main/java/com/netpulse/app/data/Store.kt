package com.netpulse.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Một phòng đã đo sóng Wi-Fi. */
data class Room(val name: String, val rssi: Int, val t: Long)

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

    // ---------- Thiết bị tin cậy ----------
    private fun strSet(key: String): MutableSet<String> {
        val a = JSONArray(sp.getString(key, "[]") ?: "[]")
        return (0 until a.length()).map { a.getString(it) }.toMutableSet()
    }

    private fun putSet(key: String, s: Set<String>) {
        sp.edit().putString(key, JSONArray(s.toList()).toString()).apply()
    }

    fun trusted(): Set<String> = strSet("trusted")

    fun addTrusted(keys: Collection<String>) {
        val s = strSet("trusted")
        s.addAll(keys)
        putSet("trusted", s)
    }

    fun setTrusted(key: String, on: Boolean) {
        val s = strSet("trusted")
        if (on) s.add(key) else s.remove(key)
        putSet("trusted", s)
    }

    fun alerted(): Set<String> = strSet("alerted")

    fun addAlerted(keys: Collection<String>) {
        val s = strSet("alerted")
        s.addAll(keys)
        putSet("alerted", s)
    }

    /** Lần quét đầu tiên: coi mọi thiết bị đang có là tin cậy. */
    var baselineDone: Boolean
        get() = sp.getBoolean("baseline", false)
        set(v) {
            sp.edit().putBoolean("baseline", v).apply()
        }

    // ---------- Cài đặt nền ----------
    var bgScan: Boolean
        get() = sp.getBoolean("bg_scan", false)
        set(v) {
            sp.edit().putBoolean("bg_scan", v).apply()
        }

    var bgInterval: Int
        get() = sp.getInt("bg_interval", 30)
        set(v) {
            sp.edit().putInt("bg_interval", v).apply()
        }

    var monitorOn: Boolean
        get() = sp.getBoolean("monitor_on", false)
        set(v) {
            sp.edit().putBoolean("monitor_on", v).apply()
        }

    // ---------- Bản đồ sóng theo phòng ----------
    fun rooms(): List<Room> {
        val a = JSONArray(sp.getString("rooms", "[]") ?: "[]")
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Room(o.getString("name"), o.getInt("rssi"), o.getLong("t"))
        }
    }

    private fun putRooms(list: List<Room>) {
        val a = JSONArray()
        for (r in list) a.put(JSONObject().put("name", r.name).put("rssi", r.rssi).put("t", r.t))
        sp.edit().putString("rooms", a.toString()).apply()
    }

    fun saveRoom(name: String, rssi: Int) {
        putRooms(rooms().filter { !it.name.equals(name, ignoreCase = true) } + Room(name, rssi, System.currentTimeMillis()))
    }

    fun deleteRoom(name: String) {
        putRooms(rooms().filter { it.name != name })
    }

    var lastSsid: String
        get() = sp.getString("ssid", "") ?: ""
        set(v) {
            sp.edit().putString("ssid", v).apply()
        }
}
