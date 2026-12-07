package com.xveon.rebuild.vpn

import java.lang.reflect.InvocationTargetException

/**
 * Jembatan ke klien DNSTT di core Go. Memakai refleksi karena fungsi ini hanya ada bila
 * langkah opsional DNSTT di CI berhasil; tanpa itu APK tetap bisa dibuild.
 */
object DnsttBridge {
    private val cls: Class<*>? by lazy { runCatching { Class.forName("xcore.Xcore") }.getOrNull() }

    fun available(): Boolean = cls?.methods?.any { it.name == "startDnstt" } == true

    fun start(pubkeyHex: String, domain: String, resolver: String, listen: String) {
        val m = cls!!.getMethod("startDnstt", String::class.java, String::class.java, String::class.java, String::class.java)
        try { m.invoke(null, pubkeyHex, domain, resolver, listen) } catch (e: InvocationTargetException) { throw e.targetException }
    }

    fun stop() {
        runCatching { cls?.getMethod("stopDnstt")?.invoke(null) }
    }
}
