package com.xveon.rebuild.data

import org.json.JSONObject
import java.util.UUID

enum class Mode(val label: String, val ready: Boolean) {
    SSH("SSH", true),
    XRAY("Xray", true),
    SLOWDNS("SlowDNS", true),
    UDP("UDP Custom", false),
    OVPN("OpenVPN", false)
}

data class Profile(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val mode: Mode = Mode.SSH,
    val host: String = "",
    val port: Int = 22,
    val user: String = "",
    val pass: String = "",
    val payload: String = "",
    val sni: String = "",
    val tls: Boolean = false,
    val proxyHost: String = "",
    val proxyPort: Int = 0,
    val raw: String = "",
    val fragment: Boolean = false,
    val udpgwPort: Int = 7300,
    val dnsNs: String = "",
    val dnsKey: String = "",
    val dnsResolver: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("mode", mode.name)
        put("host", host); put("port", port); put("user", user); put("pass", pass)
        put("payload", payload); put("sni", sni); put("tls", tls)
        put("proxyHost", proxyHost); put("proxyPort", proxyPort); put("raw", raw); put("fragment", fragment)
        put("udpgwPort", udpgwPort); put("dnsNs", dnsNs); put("dnsKey", dnsKey); put("dnsResolver", dnsResolver)
    }

    companion object {
        fun fromJson(o: JSONObject): Profile = Profile(
            id = o.optString("id").ifEmpty { UUID.randomUUID().toString() },
            name = o.optString("name"),
            mode = runCatching { Mode.valueOf(o.optString("mode", "SSH")) }.getOrDefault(Mode.SSH),
            host = o.optString("host"),
            port = o.optInt("port", 22),
            user = o.optString("user"),
            pass = o.optString("pass"),
            payload = o.optString("payload"),
            sni = o.optString("sni"),
            tls = o.optBoolean("tls", false),
            proxyHost = o.optString("proxyHost"),
            proxyPort = o.optInt("proxyPort", 0),
            raw = o.optString("raw"),
            fragment = o.optBoolean("fragment", false),
            udpgwPort = o.optInt("udpgwPort", 7300),
            dnsNs = o.optString("dnsNs"),
            dnsKey = o.optString("dnsKey"),
            dnsResolver = o.optString("dnsResolver")
        )
    }
}
