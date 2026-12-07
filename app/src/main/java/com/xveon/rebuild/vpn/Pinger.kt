package com.xveon.rebuild.vpn

import java.io.DataInputStream
import java.net.InetSocketAddress
import java.net.Socket

/** Ping = waktu membuka koneksi TCP (port 443) ke tujuan. */
object Pinger {
    /** Lewat SOCKS5 lokal (jalur tunnel). Mengembalikan ms atau -1 bila gagal. */
    fun viaSocks(port: Int, host: String, timeout: Int = 6000): Long = runCatching {
        val t0 = System.nanoTime()
        Socket().use { s ->
            s.connect(InetSocketAddress("127.0.0.1", port), 3000)
            s.soTimeout = timeout
            val o = s.getOutputStream(); val i = DataInputStream(s.getInputStream())
            o.write(byteArrayOf(5, 1, 0)); o.flush()
            i.readFully(ByteArray(2))
            val hb = host.toByteArray()
            o.write(byteArrayOf(5, 1, 0, 3, hb.size.toByte()) + hb + byteArrayOf(0x01, 0xBB.toByte())); o.flush()
            val h = ByteArray(4); i.readFully(h)
            if (h[1].toInt() != 0) throw java.io.IOException("socks ditolak")
            val skip = when (h[3].toInt()) { 1 -> 6; 4 -> 18; else -> i.readUnsignedByte() + 2 }
            i.readFully(ByteArray(skip))
        }
        (System.nanoTime() - t0) / 1_000_000
    }.getOrDefault(-1L)

    fun direct(host: String, timeout: Int = 4000): Long = runCatching {
        val t0 = System.nanoTime()
        Socket().use { it.connect(InetSocketAddress(host, 443), timeout) }
        (System.nanoTime() - t0) / 1_000_000
    }.getOrDefault(-1L)

    fun once(host: String): Long {
        val port = Engine.socksPort.value
        return if (port > 0 && Engine.state.value.status == Status.CONNECTED) viaSocks(port, host) else direct(host)
    }
}
