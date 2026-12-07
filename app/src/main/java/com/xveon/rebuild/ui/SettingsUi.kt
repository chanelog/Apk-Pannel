package com.xveon.rebuild.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xveon.rebuild.vpn.Engine
import java.net.NetworkInterface

@Composable
private fun Section(title: String) {
    Text(title, color = MaterialTheme.colorScheme.primary, fontSize = 14.sp, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))
}

@Composable
private fun SettingRow(title: String, subtitle: String, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp), color = cs.surface,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable(enabled = enabled) { onClick() }
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium,
                color = if (danger) cs.error else if (enabled) cs.onSurface else cs.onSurfaceVariant)
            Text(subtitle, fontSize = 13.sp, color = cs.onSurfaceVariant)
        }
    }
}

@Composable
private fun ToggleRow(title: String, on: Boolean, onSub: String = "Aktif", offSub: String = "Mati", onToggle: (Boolean) -> Unit) =
    SettingRow(title, if (on) onSub else offSub) { onToggle(!on) }

@Composable
private fun ChoiceDialog(title: String, options: List<Pair<String, String>>, selected: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) },
        text = {
            Column {
                options.forEach { (key, label) ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(key) }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = key == selected, onClick = { onPick(key) })
                        Text(label)
                    }
                }
            }
        },
        confirmButton = {}, dismissButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}

@Composable
private fun TextFieldDialog(title: String, fields: List<Pair<String, String>>, number: Boolean = false, password: Boolean = false,
                            confirm: String = "Simpan", onDismiss: () -> Unit, onSave: (List<String>) -> Unit) {
    val values = remember { fields.map { mutableStateOf(it.second) } }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                fields.forEachIndexed { i, f ->
                    OutlinedTextField(values[i].value, { values[i].value = if (number) it.filter(Char::isDigit) else it },
                        label = { Text(f.first) }, singleLine = true,
                        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
                        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(values.map { it.value.trim() }) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun ConfirmDialog(title: String, text: String, onDismiss: () -> Unit, onOk: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(text) },
        confirmButton = { TextButton(onClick = onOk) { Text("Ya") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

private fun hotspotIp(): String? = runCatching {
    val re = Regex("^(wlan|ap|swlan|softap|rndis|bt-pan|eth)\\d*.*")
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback && re.matches(it.name) }
        .flatMap { it.inetAddresses.toList() }
        .firstOrNull { it is java.net.Inet4Address && it.isSiteLocalAddress }?.hostAddress
}.getOrNull()

@Composable
fun SettingsScreen(model: AppModel, onBackup: (String) -> Unit, onRestore: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    var dialog by remember { mutableStateOf<String?>(null) }
    val close = { dialog = null }

    val dns = model.s { "${it.dns1}, ${it.dns2}" }
    val udpgw = model.s { it.udpgwMode }
    val perMode = model.s { it.perAppMode }
    val perCount = model.s { it.perApps.size }
    val traffic = model.s { "Hari ini ${formatBytes(it.trafficToday)} · Total ${formatBytes(it.trafficTotal)}" }
    val tetherPortShown = model.s { it.tetherPort }
    val hotspot = remember(model.rev) { hotspotIp() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp)) {
        Text("Setelan", fontSize = 30.sp, color = cs.primary, fontWeight = FontWeight.Medium)
        Text("Perubahan berlaku pada koneksi berikutnya.", fontSize = 13.sp, color = cs.onSurfaceVariant)

        Section("Tampilan")
        SettingRow("Tema", model.theme.label) { dialog = "theme" }

        Section("Koneksi")
        SettingRow("DNS", dns) { dialog = "dns" }
        SettingRow("MTU", model.s { it.mtu }.toString()) { dialog = "mtu" }
        SettingRow("Tunnel Engine / UDPGW", when (udpgw) {
            "OFF" -> "Mati"; "PROFILE" -> "Sesuai port di profil"
            else -> "Otomatis · port badvpn-udpgw dicari sendiri (7300/7200/7100/7400/7500)"
        }) { dialog = "udpgw" }
        SettingRow("Per-app proxy", when (perMode) {
            "ONLY" -> "Hanya $perCount aplikasi terpilih"; "EXCEPT" -> "Semua kecuali $perCount aplikasi"
            else -> "Semua aplikasi lewat tunnel"
        }) { dialog = "perapp" }

        Section("Sambung ulang otomatis")
        ToggleRow("Sambung ulang otomatis", model.s { it.autoReconnect }) { v -> model.edit { autoReconnect = v } }
        ToggleRow("Failover otomatis", model.s { it.failover }, "Aktif · pindah profil bila gagal berulang") { v -> model.edit { failover = v } }
        SettingRow("Batas ping gagal", "${model.s { it.pingFailLimit }}x berturut-turut") { dialog = "failLimit" }
        SettingRow("Jeda sambung ulang", "${model.s { it.reconnectDelay }} detik (tetap tiap percobaan)") { dialog = "delay" }

        Section("Auto Ping")
        ToggleRow("Auto Ping", model.s { it.autoPing }) { v -> model.edit { autoPing = v } }
        SettingRow("Interval ping", "${model.s { it.pingInterval }} detik") { dialog = "interval" }
        SettingRow("Tujuan ping", model.s { it.pingTarget }) { dialog = "target" }

        Section("Lanjutan")
        SettingRow("SSH Keep-Alive", "${model.s { it.keepAlive }} detik") { dialog = "keepAlive" }
        ToggleRow("Kompresi SSH", model.s { it.compression }) { v -> model.edit { compression = v } }
        ToggleRow("Mode debug", model.s { it.debug }) { v -> model.edit { debug = v } }

        Section("Stabilitas koneksi")
        ToggleRow("Sambung otomatis saat aplikasi dibuka", model.s { it.autoConnect }) { v -> model.edit { autoConnect = v } }
        SettingRow("Abaikan optimasi baterai", "Ketuk untuk membuka pengaturan baterai") {
            runCatching { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }

        Section("Pemakaian data")
        SettingRow("Lewat tunnel", "$traffic\nKetuk untuk reset") { dialog = "resetTraffic" }

        Section("Tethering (bagikan VPN ke hotspot)")
        ToggleRow("Tethering non-root (proxy)", model.s { it.tetherProxy }) { v -> model.edit { tetherProxy = v } }
        SettingRow("Port proxy tethering", tetherPortShown.toString()) { dialog = "tetherPort" }
        SettingRow("Alamat proxy untuk perangkat lain",
            (hotspot?.let { "SOCKS5 $it:$tetherPortShown (hanya TCP)" } ?: "Hotspot belum terdeteksi. Nyalakan hotspot lalu ketuk untuk memuat ulang.") + "\nPort: $tetherPortShown") {
            model.edit { }
        }
        SettingRow("Tethering root (iptables)", "Belum tersedia di build ini", enabled = false) { }

        Section("Cadangan")
        SettingRow("Cadangkan (.xveonbak)", "Profil + setelan, password opsional") { dialog = "backup" }
        SettingRow("Pulihkan (.xveonbak)", "Mengganti semua profil dan setelan saat ini") { dialog = "restore" }

        Section("Lainnya")
        SettingRow("Reset pengaturan", "Kembalikan semua pengaturan ke bawaan (profil tidak dihapus)", danger = true) { dialog = "reset" }
        SettingRow("Xveon Tunnel 0.4.0", "SSH (tcp / SSL-SNI / payload / proxy HTTP / UDPGW / SlowDNS), VLESS, VMess, Trojan, Shadowsocks (Xray).") { }
        Spacer(Modifier.height(24.dp))
    }

    when (dialog) {
        "theme" -> ChoiceDialog("Tema", AppTheme.values().map { it.name to it.label }, model.theme.name, close) {
            model.changeTheme(AppTheme.valueOf(it)); close()
        }
        "dns" -> TextFieldDialog("DNS", listOf("DNS utama" to model.store.dns1, "DNS cadangan" to model.store.dns2), onDismiss = close) {
            model.edit { dns1 = it[0].ifEmpty { "8.8.8.8" }; dns2 = it[1].ifEmpty { "1.1.1.1" } }; close()
        }
        "mtu" -> TextFieldDialog("MTU (1280–1500)", listOf("MTU" to model.store.mtu.toString()), number = true, onDismiss = close) {
            model.edit { mtu = (it[0].toIntOrNull() ?: 1500).coerceIn(1280, 1500) }; close()
        }
        "udpgw" -> ChoiceDialog("Tunnel Engine / UDPGW", listOf(
            "AUTO" to "Otomatis (7300/7200/7100/7400/7500)", "PROFILE" to "Sesuai port di profil", "OFF" to "Mati"), udpgw, close) {
            model.edit { udpgwMode = it }; close()
        }
        "perapp" -> ChoiceDialog("Per-app proxy", listOf(
            "ALL" to "Semua aplikasi lewat tunnel", "ONLY" to "Hanya aplikasi terpilih", "EXCEPT" to "Semua kecuali aplikasi terpilih"),
            perMode, close) { m ->
            model.edit { perAppMode = m }
            dialog = if (m == "ALL") null else "apps"
        }
        "apps" -> AppPickerDialog(model.store.perApps, close) { sel -> model.edit { perApps = sel }; close() }
        "failLimit" -> TextFieldDialog("Batas ping gagal", listOf("Jumlah (1–50)" to model.store.pingFailLimit.toString()), number = true, onDismiss = close) {
            model.edit { pingFailLimit = (it[0].toIntOrNull() ?: 5).coerceIn(1, 50) }; close()
        }
        "delay" -> TextFieldDialog("Jeda sambung ulang (detik)", listOf("Detik (1–120)" to model.store.reconnectDelay.toString()), number = true, onDismiss = close) {
            model.edit { reconnectDelay = (it[0].toIntOrNull() ?: 3).coerceIn(1, 120) }; close()
        }
        "interval" -> TextFieldDialog("Interval ping (detik)", listOf("Detik (2–120)" to model.store.pingInterval.toString()), number = true, onDismiss = close) {
            model.edit { pingInterval = (it[0].toIntOrNull() ?: 5).coerceIn(2, 120) }; close()
        }
        "target" -> TextFieldDialog("Tujuan ping", listOf("Host" to model.store.pingTarget), onDismiss = close) {
            model.edit { pingTarget = it[0].ifEmpty { "www.google.com" } }; close()
        }
        "keepAlive" -> TextFieldDialog("SSH Keep-Alive (detik, 0 = mati)", listOf("Detik (0–300)" to model.store.keepAlive.toString()), number = true, onDismiss = close) {
            model.edit { keepAlive = (it[0].toIntOrNull() ?: 25).coerceIn(0, 300) }; close()
        }
        "tetherPort" -> TextFieldDialog("Port proxy tethering", listOf("Port (1024–65535)" to model.store.tetherPort.toString()), number = true, onDismiss = close) {
            model.edit { tetherPort = (it[0].toIntOrNull() ?: 8787).coerceIn(1024, 65535) }; close()
        }
        "resetTraffic" -> ConfirmDialog("Reset pemakaian data", "Hapus hitungan hari ini dan total?", close) { model.resetTraffic(); close() }
        "reset" -> ConfirmDialog("Reset pengaturan", "Semua pengaturan kembali ke bawaan. Profil tidak dihapus.", close) { model.resetSettings(); close() }
        "backup" -> TextFieldDialog("Cadangkan", listOf("Password (kosongkan = tanpa enkripsi)" to ""), password = true, confirm = "Lanjut", onDismiss = close) {
            val pw = it[0]; close(); onBackup(pw)
        }
        "restore" -> ConfirmDialog("Pulihkan cadangan", "Profil dan setelan saat ini akan diganti isi file cadangan. Lanjutkan?", close) { close(); onRestore() }
    }
}

@Composable
private fun AppPickerDialog(initial: Set<String>, onDismiss: () -> Unit, onSave: (Set<String>) -> Unit) {
    val ctx = LocalContext.current
    val apps = remember {
        val pm = ctx.packageManager
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .filter { it.second != ctx.packageName }.distinctBy { it.second }.sortedBy { it.first.lowercase() }
    }
    var sel by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Pilih aplikasi (${sel.size})") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(apps, key = { it.second }) { (label, pkg) ->
                    Row(Modifier.fillMaxWidth().clickable { sel = if (pkg in sel) sel - pkg else sel + pkg },
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = pkg in sel, onCheckedChange = { sel = if (pkg in sel) sel - pkg else sel + pkg })
                        Column { Text(label, fontSize = 15.sp); Text(pkg, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(sel) }) { Text("Simpan") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}
