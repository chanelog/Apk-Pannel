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

