package com.xveon.rebuild

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.xveon.rebuild.ui.AppModel
import com.xveon.rebuild.ui.XveonApp
import com.xveon.rebuild.ui.XveonTheme
import com.xveon.rebuild.vpn.Engine
import com.xveon.rebuild.vpn.Status
import com.xveon.rebuild.vpn.XveonVpnService

class MainActivity : ComponentActivity() {
    private lateinit var model: AppModel
    private var backupPw = ""

    private val vpnPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) startVpn() else model.message = "Izin VPN ditolak"
    }
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private val pickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(::importUri) }
    private val saveFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri?.let {
            runCatching {
                contentResolver.openOutputStream(it)?.use { o -> o.write(model.exportAll().toByteArray()) }
                model.message = "Diekspor"
            }.onFailure { e -> model.message = "Gagal ekspor: ${e.message}" }
        }
    }
    private val saveBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri?.let {
            runCatching {
                contentResolver.openOutputStream(it)?.use { o -> o.write(model.backup(backupPw)) }
                model.message = if (backupPw.isEmpty()) "Cadangan disimpan" else "Cadangan terenkripsi disimpan"
            }.onFailure { e -> model.message = "Gagal mencadangkan: ${e.message}" }
        }
    }
    private val pickBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            runCatching {
                val bytes = contentResolver.openInputStream(it)?.use { s -> s.readBytes() } ?: ByteArray(0)
                if (bytes.size > 5_000_000) error("File terlalu besar")
                model.beginRestore(bytes)
            }.onFailure { e -> model.message = "Gagal membaca file: ${e.message}" }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model = AppModel(applicationContext)
        Engine.traffic.value = model.store.trafficToday to model.store.trafficTotal
        setContent {
            XveonTheme(model.theme) {
                XveonApp(
                    model, onToggle = ::toggle,
                    onImportFile = { pickFile.launch(arrayOf("*/*")) },
                    onExport = { saveFile.launch("xveon-profiles.xveon") },
                    onBackup = { pw -> backupPw = pw; saveBackup.launch("xveon-backup.xveonbak") },
                    onRestore = { pickBackup.launch(arrayOf("*/*")) }
                )
            }
        }
        handleIntent(intent)
        if (savedInstanceState == null && model.store.autoConnect && model.selectedId.isNotEmpty() &&
            Engine.state.value.status == Status.IDLE && intent?.action != Intent.ACTION_VIEW) toggle()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        val data = i?.data ?: return
        if (i.action != Intent.ACTION_VIEW) return
        if (data.scheme == "content" || data.scheme == "file") importUri(data) else model.importText(data.toString())
    }

    private fun importUri(uri: Uri) {
        runCatching {
            val text = contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            if (text.length > 2_000_000) error("File terlalu besar")
            model.importText(text)
        }.onFailure { model.message = "Gagal membaca file: ${it.message}" }
    }

    private fun toggle() {
        val st = Engine.state.value.status
        if (st == Status.CONNECTED || st == Status.CONNECTING) {
            startService(Intent(this, XveonVpnService::class.java).setAction(XveonVpnService.ACTION_STOP))
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val prep = VpnService.prepare(this)
        if (prep != null) vpnPermission.launch(prep) else startVpn()
    }

    private fun startVpn() {
        val id = model.selectedId
        if (id.isEmpty()) { model.message = "Pilih profil dulu"; return }
        ContextCompat.startForegroundService(
            this, Intent(this, XveonVpnService::class.java)
                .setAction(XveonVpnService.ACTION_START).putExtra(XveonVpnService.EXTRA_ID, id)
        )
    }
}
