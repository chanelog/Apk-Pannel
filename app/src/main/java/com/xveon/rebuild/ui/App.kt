package com.xveon.rebuild.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xveon.rebuild.data.Mode
import com.xveon.rebuild.data.Profile
import com.xveon.rebuild.vpn.Engine
import com.xveon.rebuild.vpn.Status
import kotlinx.coroutines.delay

@Composable
fun XveonApp(model: AppModel, onToggle: () -> Unit, onImportFile: () -> Unit, onExport: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(model.message) {
        model.message?.let { snack.showSnackbar(it); model.message = null }
    }
    val items = listOf(
        "Beranda" to Icons.Default.Home,
        "Profil" to Icons.Default.Person,
        "Log" to Icons.AutoMirrored.Filled.List,
        "Pengaturan" to Icons.Default.Settings
    )
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                items.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i },
                        icon = { Icon(icon, contentDescription = label) }, label = { Text(label) })
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> HomeScreen(model, onToggle)
                1 -> ProfilesScreen(model, onImportFile, onExport)
                2 -> LogScreen()
                else -> SettingsScreen(model)
            }
        }
    }
}

private fun fmtElapsed(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
}

@Composable
fun HomeScreen(model: AppModel, onToggle: () -> Unit) {
    val ui by Engine.state.collectAsState()
    val sel = model.selected()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var menu by remember { mutableStateOf(false) }
    LaunchedEffect(ui.status) {
        while (ui.status == Status.CONNECTED) { now = System.currentTimeMillis(); delay(1000) }
    }
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("XVEON", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = cs.primary, letterSpacing = 6.sp)
        Text("Tunnel", color = cs.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))

        Card(
            Modifier.fillMaxWidth().clickable { menu = true },
            colors = CardDefaults.cardColors(containerColor = cs.surface),
            border = BorderStroke(1.dp, cs.outline), shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Profil aktif", color = cs.onSurfaceVariant, fontSize = 12.sp)
                if (sel == null) {
                    Text("Belum ada profil — buka tab Profil", color = cs.onSurface)
                } else {
                    Text(sel.name.ifEmpty { sel.host }, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                    Text("${sel.mode.label} · ${sel.host}:${sel.port}", color = cs.onSurfaceVariant, fontSize = 13.sp)
                }
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                model.profiles.forEach { p ->
                    DropdownMenuItem(text = { Text(p.name.ifEmpty { p.host }) },
                        onClick = { model.select(p.id); menu = false })
                }
            }
        }

        Spacer(Modifier.height(36.dp))
        val connected = ui.status == Status.CONNECTED
        val busy = ui.status == Status.CONNECTING
        Surface(
            shape = CircleShape,
            color = if (connected) cs.primary else cs.surfaceVariant,
            border = BorderStroke(2.dp, if (connected) cs.primary else cs.outline),
            modifier = Modifier.size(180.dp).clickable(enabled = !busy && (sel != null || connected)) { onToggle() }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    when { busy -> "…"; connected -> "PUTUSKAN"; else -> "SAMBUNG" },
                    fontWeight = FontWeight.Bold, fontSize = 20.sp,
                    color = if (connected) cs.onPrimary else cs.onSurface
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            when (ui.status) {
                Status.IDLE -> ui.message.ifEmpty { "Tidak terhubung" }
                Status.CONNECTING -> "Menyambung…"
                Status.CONNECTED -> "Terhubung"
                Status.ERROR -> ui.message
            },
            color = if (ui.status == Status.ERROR) cs.error else cs.onBackground,
            fontWeight = FontWeight.Medium
        )
        if (connected) Text(fmtElapsed(now - ui.since), color = cs.primary, fontFamily = FontFamily.Monospace, fontSize = 22.sp)
    }
}

@Composable
fun ProfilesScreen(model: AppModel, onImportFile: () -> Unit, onExport: () -> Unit) {
    var editing by remember { mutableStateOf<Profile?>(null) }
    val clip = LocalClipboardManager.current
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { editing = Profile() }, modifier = Modifier.weight(1f)) { Text("Tambah") }
            OutlinedButton(onClick = onImportFile, modifier = Modifier.weight(1f)) { Text("Impor file") }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { model.importText(clip.getText()?.text.orEmpty()) }, modifier = Modifier.weight(1f)) { Text("Tempel") }
            OutlinedButton(onClick = onExport, modifier = Modifier.weight(1f), enabled = model.profiles.isNotEmpty()) { Text("Ekspor") }
        }
        Spacer(Modifier.height(12.dp))
        if (model.profiles.isEmpty()) {
            Text("Belum ada profil. Tambah manual, impor file .xveon, atau tempel link ssh://, vmess://, vless://, trojan://, ss://.",
                color = cs.onSurfaceVariant)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(model.profiles, key = { it.id }) { p ->
                Card(colors = CardDefaults.cardColors(containerColor = cs.surface),
                    border = BorderStroke(1.dp, if (p.id == model.selectedId) cs.primary else cs.outline),
                    shape = RoundedCornerShape(14.dp)) {
                    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = p.id == model.selectedId, onClick = { model.select(p.id) })
                        Column(Modifier.weight(1f).clickable { model.select(p.id) }.padding(vertical = 10.dp)) {
                            Text(p.name.ifEmpty { p.host }, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                            Text("${p.mode.label}${if (!p.mode.ready) " (menyusul)" else ""} · ${p.host}:${p.port}",
                                color = cs.onSurfaceVariant, fontSize = 12.sp)
                        }
                        IconButton(onClick = { editing = p }) { Icon(Icons.Default.Edit, "Ubah") }
                        IconButton(onClick = { model.delete(p.id) }) { Icon(Icons.Default.Delete, "Hapus") }
                    }
                }
            }
        }
    }
    editing?.let { p ->
        ProfileDialog(p, onDismiss = { editing = null }, onSave = { model.upsert(it); editing = null })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileDialog(initial: Profile, onDismiss: () -> Unit, onSave: (Profile) -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var mode by remember { mutableStateOf(initial.mode) }
    var host by remember { mutableStateOf(initial.host) }
    var port by remember { mutableStateOf(initial.port.toString()) }
    var user by remember { mutableStateOf(initial.user) }
    var pass by remember { mutableStateOf(initial.pass) }
    var payload by remember { mutableStateOf(initial.payload) }
    var sni by remember { mutableStateOf(initial.sni) }
    var tls by remember { mutableStateOf(initial.tls) }
    var proxyHost by remember { mutableStateOf(initial.proxyHost) }
    var proxyPort by remember { mutableStateOf(if (initial.proxyPort > 0) initial.proxyPort.toString() else "") }
    var raw by remember { mutableStateOf(initial.raw) }
    var fragment by remember { mutableStateOf(initial.fragment) }
    var udpgw by remember { mutableStateOf(initial.udpgwPort.toString()) }
    var dnsNs by remember { mutableStateOf(initial.dnsNs) }
    var dnsKey by remember { mutableStateOf(initial.dnsKey) }
    var dnsResolver by remember { mutableStateOf(initial.dnsResolver) }
    val num = KeyboardOptions(keyboardType = KeyboardType.Number)
    val full = Modifier.fillMaxWidth()
    val isSsh = mode == Mode.SSH
    val isDns = mode == Mode.SLOWDNS
    val isXray = mode == Mode.XRAY

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.host.isEmpty() && initial.raw.isEmpty() && initial.dnsNs.isEmpty()) "Profil baru" else "Ubah profil") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nama") }, singleLine = true, modifier = full)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Mode.values().forEach { m ->
                        FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.label, fontSize = 11.sp) })
                    }
                }
                if (!mode.ready) Text(
                    if (mode == Mode.UDP) "UDP Custom memakai protokol tertutup; belum bisa dibuat ulang." else "Mode ini baru tersimpan; koneksinya hadir di tahap berikutnya.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                if (isXray) {
                    OutlinedTextField(raw, { raw = it.trim() }, label = { Text("Link vless:// vmess:// trojan:// ss://") }, modifier = full)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = fragment, onCheckedChange = { fragment = it })
                        Spacer(Modifier.size(8.dp)); Text("TLS Fragment")
                    }
                }
                if (isDns) {
                    OutlinedTextField(dnsNs, { dnsNs = it }, label = { Text("Nameserver (NS domain)") }, singleLine = true, modifier = full)
                    OutlinedTextField(dnsKey, { dnsKey = it }, label = { Text("Public key (64 hex)") }, modifier = full)
                    OutlinedTextField(dnsResolver, { dnsResolver = it }, label = { Text("Resolver DNS (ip:port, default 8.8.8.8:53)") },
                        singleLine = true, modifier = full)
                }
                if (!isDns) {
                    OutlinedTextField(host, { host = it }, label = { Text("Host / IP") }, singleLine = true, modifier = full)
                    OutlinedTextField(port, { port = it.filter(Char::isDigit) }, label = { Text("Port") }, singleLine = true,
                        keyboardOptions = num, modifier = full)
                }
                if (isSsh || isDns) {
                    OutlinedTextField(user, { user = it }, label = { Text("Username SSH") }, singleLine = true, modifier = full)
                    OutlinedTextField(pass, { pass = it }, label = { Text("Password SSH") }, singleLine = true, modifier = full)
                    OutlinedTextField(udpgw, { udpgw = it.filter(Char::isDigit) }, label = { Text("Port UDPGW di server (0 = mati)") },
                        singleLine = true, keyboardOptions = num, modifier = full)
                }
                if (isSsh) {
                    OutlinedTextField(payload, { payload = it }, label = { Text("Payload (opsional)") },
                        supportingText = { Text("[crlf] [host] [port] [protocol] [host_port]") }, modifier = full)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = tls, onCheckedChange = { tls = it })
                        Spacer(Modifier.size(8.dp)); Text("TLS (SSL)")
                    }
                    OutlinedTextField(proxyHost, { proxyHost = it }, label = { Text("Proxy host (opsional)") }, singleLine = true, modifier = full)
                    OutlinedTextField(proxyPort, { proxyPort = it.filter(Char::isDigit) }, label = { Text("Proxy port") }, singleLine = true,
                        keyboardOptions = num, modifier = full)
                }
                if (isSsh || isXray) {
                    OutlinedTextField(sni, { sni = it }, label = { Text(if (isXray) "SNI override (opsional)" else "SNI / bug host (opsional)") },
                        singleLine = true, modifier = full)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(initial.copy(
                    name = name.trim(), mode = mode,
                    host = if (isDns) dnsNs.trim() else host.trim(),
                    port = port.toIntOrNull() ?: 22, user = user, pass = pass, payload = payload, sni = sni.trim(), tls = tls,
                    proxyHost = proxyHost.trim(), proxyPort = proxyPort.toIntOrNull() ?: 0,
                    raw = raw, fragment = fragment, udpgwPort = udpgw.toIntOrNull() ?: 0,
                    dnsNs = dnsNs.trim(), dnsKey = dnsKey.trim(), dnsResolver = dnsResolver.trim()
                ))
            }, enabled = when {
                isDns -> dnsNs.isNotBlank() && dnsKey.isNotBlank()
                isXray -> raw.isNotBlank()
                else -> host.isNotBlank()
            }) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
fun LogScreen() {
    val logs by Engine.logs.collectAsState()
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Log", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = cs.onBackground, modifier = Modifier.weight(1f))
            TextButton(onClick = { Engine.clearLogs() }) { Text("Hapus") }
        }
        Surface(color = cs.surface, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, cs.outline),
            modifier = Modifier.fillMaxSize()) {
            LazyColumn(Modifier.padding(10.dp), reverseLayout = true) {
                items(logs.asReversed()) { Text(it, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = cs.onSurface) }
            }
        }
    }
}

@Composable
fun SettingsScreen(model: AppModel) {
    val cs = MaterialTheme.colorScheme
    var d1 by remember { mutableStateOf(model.dns1) }
    var d2 by remember { mutableStateOf(model.dns2) }
    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Tema", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = cs.onBackground)
        AppTheme.values().forEach { t ->
            val sc = schemeFor(t)
            Card(Modifier.fillMaxWidth().clickable { model.changeTheme(t) },
                colors = CardDefaults.cardColors(containerColor = cs.surface),
                border = BorderStroke(1.dp, if (t == model.theme) cs.primary else cs.outline), shape = RoundedCornerShape(14.dp)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = t == model.theme, onClick = { model.changeTheme(t) })
                    Text(t.label, color = cs.onSurface, modifier = Modifier.weight(1f))
                    listOf(sc.background, sc.surface, sc.primary).forEach {
                        Box(Modifier.padding(start = 6.dp).size(22.dp).background(it, CircleShape))
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("DNS", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = cs.onBackground)
        OutlinedTextField(d1, { d1 = it }, label = { Text("DNS utama") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(d2, { d2 = it }, label = { Text("DNS cadangan") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(onClick = { model.setDns(d1.trim(), d2.trim()); model.message = "DNS disimpan" }) { Text("Simpan DNS") }
        Text("Berlaku pada koneksi berikutnya. Query DNS dikirim lewat SSH (DNS-over-TCP).", color = cs.onSurfaceVariant, fontSize = 12.sp)
    }
}
