package com.xveon.rebuild.vpn

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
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

    @Volatile private var running = false
    private var tunnel: SshTunnel? = null
    private var tunStarted = false
    private var xrayStarted = false
    private var dnsttStarted = false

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
        Thread({ connect(id) }, "xveon-connect").start()
        return START_NOT_STICKY
    }

    private fun connect(id: String) {
        Engine.state.value = VpnUi(Status.CONNECTING, "Menyambung…")
        try {
            val store = Store(this)
            val p = store.profiles().firstOrNull { it.id == id } ?: error("Profil tidak ditemukan")
            if (!p.mode.ready) error("Mode ${p.mode.label} belum tersedia (tahap berikutnya)")
            Engine.log("Profil: ${p.name} (${p.mode.label}) → ${p.host}:${p.port}")

            val socksPort: Int
            when (p.mode) {
                Mode.SSH, Mode.SLOWDNS -> {
                    val cfg = SshTunnel.Config()
                    if (p.mode == Mode.SLOWDNS) {
                        if (!DnsttBridge.available()) error("Core DNSTT tidak ikut ter-build di APK ini (lihat peringatan di log CI)")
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
                    cfg.user = p.user; cfg.pass = p.pass; cfg.udpgwPort = p.udpgwPort
                    val t = SshTunnel(cfg, { s -> protect(s) }, { m -> Engine.log(m) })
                    tunnel = t
                    socksPort = t.start()
                    if (!running) { t.stop(); return }
                }
                Mode.XRAY -> {
                    val port = XrayConfig.freePort()
                    val json = XrayConfig.build(p, port)
                    Engine.log("Memulai Xray (${Xcore.xrayVersion()})")
                    Xcore.startXray(json)
                    xrayStarted = true
                    socksPort = port
                    if (!running) return
                }
                else -> error("Mode ${p.mode.label} belum tersedia")
            }

            val b = Builder()
                .setSession(p.name.ifEmpty { "Xveon" })
                .setMtu(1500)
                .addAddress("172.19.0.1", 30)
                .addRoute("0.0.0.0", 0)
                .addAddress("fdfe:dcba:9876::1", 126)
                .addRoute("::", 0)
                .addDnsServer(store.dns1)
                .addDnsServer(store.dns2)
            runCatching { b.addDisallowedApplication(packageName) }
            val pfd = b.establish() ?: error("Gagal membuat antarmuka VPN (izin dicabut?)")
            val fd = pfd.detachFd()
            Xcore.startTun(fd.toLong(), 1500L, "socks5://127.0.0.1:$socksPort")
            tunStarted = true

            Engine.state.value = VpnUi(Status.CONNECTED, "Terhubung", System.currentTimeMillis())
            Engine.log("VPN aktif")
            foreground("Terhubung ke ${p.name}")

            while (running) {
                Thread.sleep(3000)
                val t = tunnel
                if (t != null && !t.isAlive) { Engine.log("Sesi SSH terputus"); break }
            }
            if (running) stopVpn("Sesi terputus", true)
        } catch (e: Throwable) {
            Engine.log("Gagal: ${e.message}")
            stopVpn(e.message ?: "Gagal", true)
        }
    }

    @Synchronized
    private fun stopVpn(msg: String, isError: Boolean = false) {
        running = false
        try { if (tunStarted) { Xcore.stopTun(); tunStarted = false } } catch (_: Throwable) { }
        try { if (dnsttStarted) { DnsttBridge.stop(); dnsttStarted = false } } catch (_: Throwable) { }
        try { if (xrayStarted) { Xcore.stopXray(); xrayStarted = false } } catch (_: Throwable) { }
        try { tunnel?.stop() } catch (_: Throwable) { }
        tunnel = null
        Engine.state.value = VpnUi(if (isError) Status.ERROR else Status.IDLE, msg)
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
