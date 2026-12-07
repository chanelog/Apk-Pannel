package com.xveon.rebuild.data

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder

/**
 * Format berkas .xveon milik aplikasi ini: JSON {"format":"xveon-rebuild","version":1,"profiles":[...]}.
 * Catatan: format asli XVEON Tunnel Pro belum diverifikasi; di sini memakai format sendiri.
 */
object XveonFormat {
    fun export(list: List<Profile>): String {
        val a = JSONArray()
        list.forEach { a.put(it.toJson()) }
        return JSONObject().put("format", "xveon-rebuild").put("version", 1).put("profiles", a).toString(2)
    }

    fun parse(text: String): List<Profile> {
        val t = text.trim().removePrefix("\uFEFF")
        if (t.isEmpty()) return emptyList()
        if (t.startsWith("{")) {
            val o = JSONObject(t)
            return if (o.has("profiles")) fromArray(o.getJSONArray("profiles")) else listOf(Profile.fromJson(o))
        }
        if (t.startsWith("[")) return fromArray(JSONArray(t))
        return t.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }
            .mapNotNull { runCatching { fromUri(it) }.getOrNull() }.toList()
    }

    private fun fromArray(a: JSONArray) = (0 until a.length()).map {
        Profile.fromJson(a.getJSONObject(it)).copy(id = java.util.UUID.randomUUID().toString())
    }

    private fun dec(s: String?) = s?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) } ?: ""

    private fun fromUri(line: String): Profile? {
        val scheme = line.substringBefore("://").lowercase()
        return when (scheme) {
            "ssh" -> {
                val u = URI(line)
                val ui = (u.userInfo ?: "").split(":", limit = 2)
                Profile(name = dec(u.fragment).ifEmpty { u.host ?: "ssh" }, mode = Mode.SSH, host = u.host ?: return null,
                    port = if (u.port > 0) u.port else 22, user = dec(ui.getOrNull(0)), pass = dec(ui.getOrNull(1)))
            }
            "vmess" -> {
                val body = line.removePrefix("vmess://").substringBefore("#")
                val o = JSONObject(String(Base64.decode(body.replace('-', '+').replace('_', '/'), Base64.DEFAULT)))
                Profile(name = o.optString("ps", "vmess"), mode = Mode.XRAY, host = o.optString("add"),
                    port = o.optInt("port", 443), raw = line)
            }
            "vless", "trojan", "ss", "socks" -> {
                val name = dec(line.substringAfter("#", ""))
                val host = runCatching { URI(line).host }.getOrNull().orEmpty()
                val port = runCatching { URI(line).port }.getOrDefault(-1)
                Profile(name = name.ifEmpty { "$scheme $host" }, mode = Mode.XRAY, host = host,
                    port = if (port > 0) port else 443, raw = line)
            }
            else -> null
        }
    }
}
