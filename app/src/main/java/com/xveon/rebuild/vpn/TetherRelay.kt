package com.xveon.rebuild.vpn

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * Tethering non-root: membuka port proxy SOCKS5 di semua antarmuka (termasuk hotspot) dan
 * meneruskannya ke SOCKS5 lokal tunnel. Hanya TCP. Siapa pun di hotspot dapat memakainya.
 */
class TetherRelay(private val port: Int, private val target: Int) {
    private var server: ServerSocket? = null
    @Volatile private var running = false

    fun start() {
        server = ServerSocket(port, 50)
        running = true
        thread(isDaemon = true, name = "tether-accept") {
            while (running) {
                try {
                    val c = server!!.accept()
                    thread(isDaemon = true, name = "tether-conn") { handle(c) }
                } catch (e: IOException) { break }
            }
        }
    }

    private fun handle(c: Socket) {
        try {
            val t = Socket("127.0.0.1", target)
            c.tcpNoDelay = true; t.tcpNoDelay = true
            thread(isDaemon = true) { pipe(c.getInputStream(), t.getOutputStream()); runCatching { t.close() }; runCatching { c.close() } }
            pipe(t.getInputStream(), c.getOutputStream())
            runCatching { t.close() }; runCatching { c.close() }
        } catch (_: Throwable) { runCatching { c.close() } }
    }

    private fun pipe(i: InputStream, o: OutputStream) {
        val buf = ByteArray(16384)
        try {
            while (true) { val n = i.read(buf); if (n < 0) break; o.write(buf, 0, n); o.flush() }
        } catch (_: IOException) { }
    }

    fun stop() {
        running = false
        runCatching { server?.close() }
    }
}
