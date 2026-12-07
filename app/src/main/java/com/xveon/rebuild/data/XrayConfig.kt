package com.xveon.rebuild.data

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import java.net.URLDecoder

/** Membangun config JSON Xray dari link vless/vmess/trojan/ss + opsi profil. */
object XrayConfig {

    fun freePort(): Int = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }

    fun build(p: Profile, socksPort: Int): String {
        val line = p.raw.trim()
        require(line.isNotEmpty()) { "Link Xray kosong" }
        val outbound = when (line.substringBefore("://").lowercase()) {
            "vless" -> vless(line, p)
            "vmess" -> vmess(line, p)
            "trojan" -> trojan(line, p)
            "ss" -> shadowsocks(line, p)
            else -> throw IllegalArgumentException("Skema tidak didukung untuk Xray")
        }.put("tag", "proxy")

        val outbounds = JSONArray().put(outbound)
        if (p.fragment) {
            outbounds.put(JSONObject().put("tag", "frag").put("protocol", "freedom").put("settings",
                JSONObject().put("fragment", JSONObject().put("packets", "tlshello").put("length", "100-200").put("interval", "10-20"))))
        }
        outbounds.put(JSONObject().put("tag", "direct").put("protocol", "freedom"))

        return JSONObject()
            .put("log", JSONObject().put("loglevel", "warning"))
            .put("inbounds", JSONArray().put(JSONObject()
                .put("tag", "in").put("listen", "127.0.0.1").put("port", socksPort).put("protocol", "socks")
                .put("settings", JSONObject().put("udp", true).put("auth", "noauth").put("ip", "127.0.0.1"))))
            .put("outbounds", outbounds)
            .toString()
    }

    // ------------------------------------------------------------------ util

    private fun dec(s: String?) = s?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) } ?: ""

    private fun b64(s: String): String =
        String(Base64.decode(s.replace('-', '+').replace('_', '/'), Base64.DEFAULT))

    private fun query(u: URI): Map<String, String> = (u.rawQuery ?: "").split("&").filter { it.contains("=") }
        .associate { val (k, v) = it.split("=", limit = 2); k to dec(v) }

    private fun cleanHost(h: String?) = (h ?: "").removePrefix("[").removeSuffix("]")

    /** Resolusi sebelum VPN aktif agar Xray tidak perlu DNS untuk alamat server. */
    private fun resolve(h: String) = runCatching { InetAddress.getByName(h).hostAddress }.getOrNull() ?: h

    private class Stream(
        val net: String = "tcp", val sec: String = "none", val host: String = "", val path: String = "",
        val sni: String = "", val alpn: String = "", val fp: String = "", val insecure: Boolean = false,
        val service: String = "", val pbk: String = "", val sid: String = "", val spx: String = ""
    )

    private fun stream(s: Stream, p: Profile, address: String): JSONObject {
        val net = when (s.net.lowercase()) { "gun" -> "grpc"; "raw", "" -> "tcp"; "http" -> "h2"; else -> s.net.lowercase() }
        val o = JSONObject().put("network", net)
        val serverName = p.sni.ifEmpty { s.sni.ifEmpty { s.host.ifEmpty { address } } }
        when (s.sec.lowercase()) {
            "tls" -> {
                val t = JSONObject().put("serverName", serverName).put("allowInsecure", s.insecure)
                if (s.fp.isNotEmpty()) t.put("fingerprint", s.fp)
                if (s.alpn.isNotEmpty()) t.put("alpn", JSONArray(s.alpn.split(",")))
                o.put("security", "tls").put("tlsSettings", t)
            }
            "reality" -> o.put("security", "reality").put("realitySettings", JSONObject()
                .put("serverName", p.sni.ifEmpty { s.sni }).put("fingerprint", s.fp.ifEmpty { "chrome" })
                .put("publicKey", s.pbk).put("shortId", s.sid).put("spiderX", s.spx))
        }
        when (net) {
            "ws" -> o.put("wsSettings", JSONObject().put("path", s.path.ifEmpty { "/" })
                .put("headers", JSONObject().put("Host", s.host.ifEmpty { address })))
            "grpc" -> o.put("grpcSettings", JSONObject().put("serviceName", s.service.ifEmpty { s.path }))
            "httpupgrade" -> o.put("httpupgradeSettings", JSONObject().put("path", s.path.ifEmpty { "/" }).put("host", s.host.ifEmpty { address }))
            "h2" -> o.put("httpSettings", JSONObject().put("path", s.path.ifEmpty { "/" }).put("host", JSONArray().put(s.host.ifEmpty { address })))
        }
        if (p.fragment) o.put("sockopt", JSONObject().put("dialerProxy", "frag"))
        return o
    }

    private fun fromQuery(q: Map<String, String>) = Stream(
        net = q["type"] ?: "tcp", sec = q["security"] ?: "none", host = q["host"] ?: "", path = q["path"] ?: "",
        sni = q["sni"] ?: q["peer"] ?: "", alpn = q["alpn"] ?: "", fp = q["fp"] ?: "",
        insecure = q["allowInsecure"] == "1" || q["allowInsecure"] == "true" || q["insecure"] == "1",
        service = q["serviceName"] ?: "", pbk = q["pbk"] ?: "", sid = q["sid"] ?: "", spx = q["spx"] ?: ""
    )

    // ------------------------------------------------------------------ protokol

    private fun vless(line: String, p: Profile): JSONObject {
        val u = URI(line); val q = query(u); val addr = cleanHost(u.host)
        val user = JSONObject().put("id", dec(u.userInfo)).put("encryption", q["encryption"] ?: "none")
        q["flow"]?.takeIf { it.isNotEmpty() }?.let { user.put("flow", it) }
        return JSONObject().put("protocol", "vless")
            .put("settings", JSONObject().put("vnext", JSONArray().put(JSONObject()
                .put("address", resolve(addr)).put("port", if (u.port > 0) u.port else 443).put("users", JSONArray().put(user)))))
            .put("streamSettings", stream(fromQuery(q), p, addr))
    }

    private fun trojan(line: String, p: Profile): JSONObject {
        val u = URI(line); val q = query(u); val addr = cleanHost(u.host)
        val st = fromQuery(q).let { if (it.sec == "none") Stream(it.net, "tls", it.host, it.path, it.sni, it.alpn, it.fp, it.insecure, it.service) else it }
        return JSONObject().put("protocol", "trojan")
            .put("settings", JSONObject().put("servers", JSONArray().put(JSONObject()
                .put("address", resolve(addr)).put("port", if (u.port > 0) u.port else 443).put("password", dec(u.userInfo)))))
            .put("streamSettings", stream(st, p, addr))
    }

    private fun vmess(line: String, p: Profile): JSONObject {
        val j = JSONObject(b64(line.removePrefix("vmess://").substringBefore("#")))
        val addr = j.optString("add")
        val st = Stream(net = j.optString("net", "tcp"), sec = if (j.optString("tls") == "tls") "tls" else "none",
            host = j.optString("host"), path = j.optString("path"), sni = j.optString("sni"),
            alpn = j.optString("alpn"), fp = j.optString("fp"), service = j.optString("path"))
        val user = JSONObject().put("id", j.optString("id")).put("alterId", j.optString("aid", "0").toIntOrNull() ?: 0)
            .put("security", j.optString("scy").ifEmpty { "auto" })
        return JSONObject().put("protocol", "vmess")
            .put("settings", JSONObject().put("vnext", JSONArray().put(JSONObject()
                .put("address", resolve(addr)).put("port", j.optString("port", "443").toIntOrNull() ?: 443)
                .put("users", JSONArray().put(user)))))
            .put("streamSettings", stream(st, p, addr))
    }

    private fun shadowsocks(line: String, p: Profile): JSONObject {
        val main = line.removePrefix("ss://").substringBefore("#").substringBefore("?")
        val cred: String; val hostPort: String
        if (main.contains("@")) {
            val ui = main.substringBeforeLast("@")
            cred = if (ui.contains(":")) dec(ui) else b64(ui)
            hostPort = main.substringAfterLast("@")
        } else {
            val d = b64(main); cred = d.substringBeforeLast("@"); hostPort = d.substringAfterLast("@")
        }
        val method = cred.substringBefore(":"); val pass = cred.substringAfter(":")
        val addr = cleanHost(hostPort.substringBeforeLast(":"))
        val port = hostPort.substringAfterLast(":").toIntOrNull() ?: 8388
        return JSONObject().put("protocol", "shadowsocks")
            .put("settings", JSONObject().put("servers", JSONArray().put(JSONObject()
                .put("address", resolve(addr)).put("port", port).put("method", method).put("password", pass))))
            .put("streamSettings", JSONObject().put("network", "tcp").apply {
                if (p.fragment) put("sockopt", JSONObject().put("dialerProxy", "frag"))
            })
    }
}
