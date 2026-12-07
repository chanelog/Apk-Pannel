package com.xveon.rebuild.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("xveon", Context.MODE_PRIVATE)

    private val keepOnReset = setOf("profiles", "selected", "trafficTotal", "trafficToday", "trafficDay")

    fun profiles(): List<Profile> = runCatching {
        val a = JSONArray(p.getString("profiles", "[]"))
        (0 until a.length()).map { Profile.fromJson(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    fun saveProfiles(list: List<Profile>) {
        val a = JSONArray()
        list.forEach { a.put(it.toJson()) }
        p.edit().putString("profiles", a.toString()).apply()
    }

    private fun str(k: String, d: String) = p.getString(k, d) ?: d
    private fun int(k: String, d: Int) = p.getInt(k, d)
    private fun bool(k: String, d: Boolean) = p.getBoolean(k, d)
    private fun put(k: String, v: Any) {
        val e = p.edit()
        when (v) {
            is String -> e.putString(k, v)
            is Int -> e.putInt(k, v)
            is Boolean -> e.putBoolean(k, v)
            is Long -> e.putLong(k, v)
            is Set<*> -> e.putStringSet(k, v.map { it.toString() }.toSet())
        }
        e.apply()
    }

    var theme: String
        get() = str("theme", "SYSTEM")
        set(v) = put("theme", v)
    var selectedId: String
        get() = str("selected", "")
        set(v) = put("selected", v)
    var dns1: String
        get() = str("dns1", "8.8.8.8")
        set(v) = put("dns1", v)
    var dns2: String
        get() = str("dns2", "1.1.1.1")
        set(v) = put("dns2", v)
    var mtu: Int
        get() = int("mtu", 1500)
        set(v) = put("mtu", v)
    /** AUTO, PROFILE, OFF */
    var udpgwMode: String
        get() = str("udpgwMode", "AUTO")
        set(v) = put("udpgwMode", v)
    /** ALL, ONLY, EXCEPT */
    var perAppMode: String
        get() = str("perAppMode", "ALL")
        set(v) = put("perAppMode", v)
    var perApps: Set<String>
        get() = p.getStringSet("perApps", emptySet()) ?: emptySet()
        set(v) = put("perApps", v)
    var autoReconnect: Boolean
        get() = bool("autoReconnect", true)
        set(v) = put("autoReconnect", v)
    var failover: Boolean
        get() = bool("failover", false)
        set(v) = put("failover", v)
    var pingFailLimit: Int
        get() = int("pingFailLimit", 5)
        set(v) = put("pingFailLimit", v)
    var reconnectDelay: Int
        get() = int("reconnectDelay", 3)
        set(v) = put("reconnectDelay", v)
    var autoPing: Boolean
        get() = bool("autoPing", true)
        set(v) = put("autoPing", v)
    var pingInterval: Int
        get() = int("pingInterval", 5)
        set(v) = put("pingInterval", v)
    var pingTarget: String
        get() = str("pingTarget", "www.google.com")
        set(v) = put("pingTarget", v)
    var keepAlive: Int
        get() = int("keepAlive", 25)
        set(v) = put("keepAlive", v)
    var compression: Boolean
        get() = bool("compression", false)
        set(v) = put("compression", v)
    var debug: Boolean
        get() = bool("debug", false)
        set(v) = put("debug", v)
    var autoConnect: Boolean
        get() = bool("autoConnect", false)
        set(v) = put("autoConnect", v)
    var tetherProxy: Boolean
        get() = bool("tetherProxy", false)
        set(v) = put("tetherProxy", v)
    var tetherPort: Int
        get() = int("tetherPort", 8787)
        set(v) = put("tetherPort", v)

    // ---- pemakaian data ----
    private fun today() = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
    val trafficTotal: Long get() = p.getLong("trafficTotal", 0L)
    val trafficToday: Long get() = if (str("trafficDay", "") == today()) p.getLong("trafficToday", 0L) else 0L

    @Synchronized
    fun addTraffic(bytes: Long) {
        if (bytes <= 0) return
        val t = trafficToday + bytes
        p.edit().putString("trafficDay", today()).putLong("trafficToday", t)
            .putLong("trafficTotal", trafficTotal + bytes).apply()
    }

    fun resetTraffic() {
        p.edit().remove("trafficToday").remove("trafficTotal").remove("trafficDay").apply()
    }

    // ---- cadangan / reset ----
    fun exportSettings(): JSONObject {
        val o = JSONObject()
        for ((k, v) in p.all) {
            if (k in keepOnReset) continue
            when (v) {
                is Set<*> -> o.put(k, JSONArray(v.map { it.toString() }))
                else -> o.put(k, v)
            }
        }
        return o
    }

    fun importSettings(o: JSONObject) {
        val e = p.edit()
        o.keys().forEach { k ->
            if (k in keepOnReset) return@forEach
            when (val v = o.get(k)) {
                is Boolean -> e.putBoolean(k, v)
                is Int -> e.putInt(k, v)
                is Long -> if (v in Int.MIN_VALUE..Int.MAX_VALUE) e.putInt(k, v.toInt()) else e.putLong(k, v)
                is String -> e.putString(k, v)
                is JSONArray -> e.putStringSet(k, (0 until v.length()).map { v.getString(it) }.toSet())
            }
        }
        e.apply()
    }

    fun resetSettings() {
        val e = p.edit()
        p.all.keys.filter { it !in keepOnReset }.forEach { e.remove(it) }
        e.apply()
    }
}
