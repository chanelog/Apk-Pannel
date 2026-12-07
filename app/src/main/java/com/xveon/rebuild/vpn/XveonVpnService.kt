package com.xveon.rebuild.vpn

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.TrafficStats
import android.net.VpnService
import android.os.Build
import android.os.Process
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.xveon.rebuild.MainActivity
import com.xveon.rebuild.R
import com.xveon.rebuild.data.Mode
import com.xveon.rebuild.data.Store
import com.xveon.rebuild.data.XrayConfig
import com.xveon.rebuild.net.SshTunnel
import xcore.Xcore

class XveonVpnService : VpnService() {

    companion object {
        const val ACTION_START = "com.xveon.rebuild.START"
        const val ACTION_STOP = "com.xveon.rebuild.STOP"
        const val EXTRA_ID = "id"
        private const val CH = "vpn"
    }

    /** Kesalahan permanen: sambung ulang tidak ada gunanya. */
    private class Fatal(msg: String) : Exception(msg)

    @Volatile private var running = false
    @Volatile private var lastError = ""
    private var tunnel: SshTunnel? = null
    private var tunStarted = false
    private var xrayStarted = false
    private var dnsttStarted = false
    private var relay: TetherRelay? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            foreground("Memutus…")
            stopVpn("Diputus")
            return START_NOT_STICKY
        }
        if (running) return START_NOT_STICKY
        running = true
        foreground("Menyambung…")
        val id = intent?.getStringExtra(EXTRA_ID).orEmpty()
        Thread({ supervise(id) }, "xveon-supervisor").start()
        return START_NOT_STICKY
    }

    private fun setState(ui: VpnUi) {
        Engine.state.value = ui
        runCatching { TileService.requestListeningState(this, ComponentName(this, XveonTileService::class.java)) }
    }

    private fun sleepWhileRunning(ms: Long) {
        var left = ms
        while (running && left > 0) { Thread.sleep(200); left -= 200 }
    }

    // ------------------------------------------------------------------ supervisor

    private fun supervise(startId: String) {
        val store = Store(this)
        Engine.debug = store.debug
        var id = startId
        var attempts = 0
        while (running) {
            val connected = try {
                runSession(id, store)
            } catch (e: Fatal) {
                Engine.log(e.message ?: "Gagal")
                stopVpn(e.message ?: "Gagal", true)
                return
            }
            teardown()
            if (!running) break
            if (!store.autoReconnect) {
                stopVpn(lastError.ifEmpty { "Terputus" }, true)
                return
            }
            attempts = if (connected) 1 else attempts + 1
            if (!connected && store.failover && attempts >= 2) {
                nextProfile(id, store)?.let {
                    id = it; attempts = 0
                    Engine.log("Failover ke profil berikutnya")
                }
            }
            setState(VpnUi(Status.CONNECTING, "Sambung ulang (percobaan $attempts)…"))
            Engine.log("Sambung ulang dalam ${store.reconnectDelay} detik")
            sleepWhileRunning(store.reconnectDelay * 1000L)
        }
    }

    private fun nextProfile(currentId: String, store: Store): String? {
        val list = store.profiles().filter { it.mode.ready }
        if (list.size < 2) return null
        val i = list.indexOfFirst { it.id == currentId }
        return list[(i + 1) % list.size].id
    }

    /** Menjalankan satu sesi. Mengembalikan true bila sempat tersambung. */
    private fun runSession(id: String, store: Store): Boolean {
        var established = false
        try {
            setState(VpnUi(Status.CONNECTING, "Menyambung…"))
            val p = store.profiles().firstOrNull { it.id == id } ?: throw Fatal("Profil tidak ditemukan")
            if (!p.mode.ready) throw Fatal("Mode ${p.mode.label} belum tersedia")
            Engine.log("Profil: ${p.name} (${p.mode.label}) → ${p.host}:${p.port}")

            val socksPort: Int
            when (p.mode) {
                Mode.SSH, Mode.SLOWDNS -> {
                    val cfg = SshTunnel.Config()
                    if (p.mode == Mode.SLOWDNS) {
                        if (!DnsttBridge.available()) throw Fatal("Core DNSTT tidak ikut ter-build di APK ini (lihat peringatan di log CI)")
                        val lp = XrayConfig.freePort()
                        val resolver = p.dnsResolver.ifEmpty { "8.8.8.8:53" }
                        Engine.log("Memulai DNSTT: ns=${p.dnsNs} resolver=$resolver")
                        DnsttBridge.start(p.dnsKey.trim(), p.dnsNs.trim(), resolver.trim(), "127.0.0.1:$lp")
                        dnsttStarted = true
                        Thread.sleep(800)
                        cfg.host = "127.0.0.1"; cfg.port = lp; cfg.timeoutMs = 45000
                    } else {
                        cfg.host = p.host; cfg.port = p.port
                        cfg.payload = p.payload; cfg.sni = p.sni; cfg.tls = p.tls
                        cfg.proxyHost = p.proxyHost; cfg.proxyPort = p.proxyPort
                    }
                    cfg.user = p.user; cfg.pass = p.pass
                    cfg.udpgwPorts = when (store.udpgwMode) {
                        "OFF" -> IntArray(0)
                        "PROFILE" -> if (p.udpgwPort > 0) intArrayOf(p.udpgwPort) else IntArray(0)
                        else -> intArrayOf(7300, 7200, 7100, 7400, 7500)
                    }
                    cfg.keepAliveSec = store.keepAlive
                    cfg.compression = store.compression
                    cfg.debug = store.debug
                    val t = SshTunnel(cfg, { s -> protect(s) }, { m -> Engine.log(m) })
                    tunnel = t
                    socksPort = t.start()
                    if (!running) return false
                }
                Mode.XRAY -> {
                    val port = XrayConfig.freePort()
                    val json = XrayConfig.build(p, port)
                    Engine.log("Memulai Xray (${Xcore.xrayVersion()})")
                    Xcore.startXray(json)
                    xrayStarted = true
                    socksPort = port
                    if (!running) return false
                }
                else -> throw Fatal("Mode ${p.mode.label} belum tersedia")
            }

            val mtu = store.mtu.coerceIn(1280, 1500)
            val b = Builder()
                .setSession(p.name.ifEmpty { "Xveon" })
                .setMtu(mtu)
                .addAddress("172.19.0.1", 30)
                .addRoute("0.0.0.0", 0)
                .addAddress("fdfe:dcba:9876::1", 126)
                .addRoute("::", 0)
                .addDnsServer(store.dns1)
                .addDnsServer(store.dns2)
            val apps = store.perApps.filter { it != packageName }
            when {
                store.perAppMode == "ONLY" && apps.isNotEmpty() -> apps.forEach { runCatching { b.addAllowedApplication(it) } }
                store.perAppMode == "EXCEPT" && apps.isNotEmpty() -> {
                    apps.forEach { runCatching { b.addDisallowedApplication(it) } }
                    runCatching { b.addDisallowedApplication(packageName) }
                }
                else -> runCatching { b.addDisallowedApplication(packageName) }
            }
            val pfd = b.establish() ?: error("Gagal membuat antarmuka VPN (izin dicabut?)")
            val fd = pfd.detachFd()
            Xcore.startTun(fd.toLong(), mtu.toLong(), "socks5://127.0.0.1:$socksPort")
            tunStarted = true
            Engine.socksPort.value = socksPort

            if (store.tetherProxy) {
                runCatching {
                    relay = TetherRelay(store.tetherPort, socksPort).also { it.start() }
                    Engine.log("Proxy tethering aktif di port ${store.tetherPort}")
                }.onFailure { Engine.log("Tethering gagal: ${it.message}") }
            }

            established = true
            lastError = ""
            setState(VpnUi(Status.CONNECTED, "Terhubung", System.currentTimeMillis()))
            Engine.log("VPN aktif")
            foreground("Terhubung ke ${p.name}")
            monitor(store, socksPort)
        } catch (e: Fatal) {
            throw e
        } catch (e: Throwable) {
            if (running) {
                lastError = e.message ?: "Gagal"
                Engine.log("Gagal: $lastError")
            }
        }
        return established
    }

    /** Memantau sesi: SSH hidup, pemakaian data, auto ping. Kembali bila sesi harus diakhiri. */
    private fun monitor(store: Store, socksPort: Int) {
        val uid = Process.myUid()
        fun bytes() = TrafficStats.getUidRxBytes(uid) + TrafficStats.getUidTxBytes(uid)
        var last = bytes()
        var acc = 0L
        var sec = 0
        var pingFails = 0
        while (running) {
            Thread.sleep(1000)
            sec++
            val t = tunnel
            if (t != null && !t.isAlive) { lastError = "Sesi SSH terputus"; Engine.log(lastError); break }

            val now = bytes()
            if (last >= 0 && now >= last) acc += now - last
            last = now
            if (sec % 5 == 0 && acc > 0) {
                store.addTraffic(acc); acc = 0
                Engine.traffic.value = store.trafficToday to store.trafficTotal
            }

            if (store.autoPing && sec % store.pingInterval.coerceAtLeast(1) == 0) {
                val ms = Pinger.viaSocks(socksPort, store.pingTarget)
                Engine.pingMs.value = if (ms >= 0) ms else -2
                if (ms < 0) {
                    pingFails++
                    Engine.log("Ping gagal ($pingFails/${store.pingFailLimit})")
                    if (pingFails >= store.pingFailLimit) {
                        lastError = "Batas ping gagal tercapai"; Engine.log(lastError); break
                    }
                } else {
                    pingFails = 0
                    Engine.d("Ping $ms ms")
                }
            }
        }
        if (acc > 0) {
            store.addTraffic(acc)
            Engine.traffic.value = store.trafficToday to store.trafficTotal
        }
    }

    // ------------------------------------------------------------------ penutupan

    @Synchronized
    private fun teardown() {
        try { relay?.stop() } catch (_: Throwable) { }
        relay = null
        try { if (tunStarted) { Xcore.stopTun(); tunStarted = false } } catch (_: Throwable) { }
        try { if (dnsttStarted) { DnsttBridge.stop(); dnsttStarted = false } } catch (_: Throwable) { }
        try { if (xrayStarted) { Xcore.stopXray(); xrayStarted = false } } catch (_: Throwable) { }
        try { tunnel?.stop() } catch (_: Throwable) { }
        tunnel = null
        Engine.socksPort.value = 0
        Engine.pingMs.value = -1L
    }

    @Synchronized
    private fun stopVpn(msg: String, isError: Boolean = false) {
        running = false
        teardown()
        setState(VpnUi(if (isError) Status.ERROR else Status.IDLE, msg))
        Engine.log(msg)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() { stopVpn("VPN dicabut oleh sistem") }

    override fun onDestroy() {
        if (running) stopVpn("Layanan dihentikan")
        super.onDestroy()
    }

    private fun foreground(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CH, "VPN", NotificationManager.IMPORTANCE_LOW))
        }
        val stop = PendingIntent.getService(
            this, 1, Intent(this, XveonVpnService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
        )
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, CH)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(open)
            .addAction(0, "Putuskan", stop)
            .setOngoing(true)
            .build()
        ServiceCompat.startForeground(
            this, 1, n,
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        )
    }
}
