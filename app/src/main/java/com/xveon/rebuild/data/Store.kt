package com.xveon.rebuild.data

import android.content.Context
import org.json.JSONArray

class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("xveon", Context.MODE_PRIVATE)

    fun profiles(): List<Profile> = runCatching {
        val a = JSONArray(p.getString("profiles", "[]"))
        (0 until a.length()).map { Profile.fromJson(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    fun saveProfiles(list: List<Profile>) {
        val a = JSONArray()
        list.forEach { a.put(it.toJson()) }
        p.edit().putString("profiles", a.toString()).apply()
    }

    var theme: String
        get() = p.getString("theme", "DARK") ?: "DARK"
        set(v) { p.edit().putString("theme", v).apply() }

    var selectedId: String
        get() = p.getString("selected", "") ?: ""
        set(v) { p.edit().putString("selected", v).apply() }

    var dns1: String
        get() = p.getString("dns1", "8.8.8.8") ?: "8.8.8.8"
        set(v) { p.edit().putString("dns1", v).apply() }

    var dns2: String
        get() = p.getString("dns2", "1.1.1.1") ?: "1.1.1.1"
        set(v) { p.edit().putString("dns2", v).apply() }
}
