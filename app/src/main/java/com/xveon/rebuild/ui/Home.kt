package com.xveon.rebuild.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xveon.rebuild.R
import com.xveon.rebuild.data.Mode
import com.xveon.rebuild.data.Profile
import com.xveon.rebuild.vpn.Engine
import com.xveon.rebuild.vpn.Pinger
import com.xveon.rebuild.vpn.Status
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.Inet4Address
import java.net.NetworkInterface

private const val HOME_SCALE = 0.75f // layar utama diperkecil 25%

fun formatBytes(b: Long): String = when {
    b >= 1L shl 30 -> "%.2f GB".format(b / 1073741824.0)
    b >= 1L shl 20 -> "%.1f MB".format(b / 1048576.0)
    else -> "${b / 1024} KB"
}

fun describe(p: Profile): String = when (p.mode) {
    Mode.SSH -> (if (p.tls) "SSL / SNI" else "SSH") + (if (p.payload.isNotBlank()) " + Payload" else "") + " · ${p.host}:${p.port}"
    Mode.XRAY -> "Xray · ${p.raw.substringBefore("://", "?")} · ${p.host}:${p.port}"
    Mode.SLOWDNS -> "SlowDNS · ${p.dnsNs}"
    else -> "${p.mode.label} · ${p.host}:${p.port}"
}

fun localIp(): String = runCatching {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback }
        .flatMap { it.inetAddresses.toList() }
        .firstOrNull { it is Inet4Address }?.hostAddress
}.getOrNull() ?: "-"

private fun elapsed(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(model: AppModel, onToggle: () -> Unit, onImport: () -> Unit, onExport: () -> Unit) {
    val base = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(base.density * HOME_SCALE, base.fontScale)) {
        val pager = rememberPagerState(pageCount = { 2 })
        val cs = MaterialTheme.colorScheme
        Box(Modifier.fillMaxSize()) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                if (page == 0) HomePage(model, onToggle, onImport, onExport) else LogPage()
            }
            Row(Modifier.align(Alignment.TopEnd).padding(top = 30.dp, end = 26.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(2) { i ->
                    Box(Modifier.size(14.dp).background(if (pager.currentPage == i) cs.primary else cs.outline, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun HomePage(model: AppModel, onToggle: () -> Unit, onImport: () -> Unit, onExport: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val ui by Engine.state.collectAsState()
    val logs by Engine.logs.collectAsState()
    val ping by Engine.pingMs.collectAsState()
    val traffic by Engine.traffic.collectAsState()
    val sel = model.selected()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var menu by remember { mutableStateOf(false) }
    var impMenu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    val connected = ui.status == Status.CONNECTED
    val busy = ui.status == Status.CONNECTING
    LaunchedEffect(ui.status) {
        while (ui.status == Status.CONNECTED) { now = System.currentTimeMillis(); delay(1000) }
    }
    val ip = remember(ui.status) { localIp() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(26.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_stat), null, tint = cs.primary, modifier = Modifier.size(64.dp))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Xveon Tunnel", fontSize = 34.sp, fontWeight = FontWeight.Medium, color = cs.primary)
                    Text("SSH · VLESS · VMess · Trojan · SlowDNS", fontSize = 15.sp, color = cs.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(24.dp))

            Card(
                Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = cs.surface), border = BorderStroke(1.dp, cs.outline)
            ) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                    Text("Profil", fontSize = 16.sp, color = cs.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    Box {
                        Surface(
                            shape = RoundedCornerShape(20.dp), color = cs.surfaceVariant,
                            modifier = Modifier.fillMaxWidth().clickable { menu = true }
                        ) {
                            Row(Modifier.padding(horizontal = 22.dp, vertical = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(sel?.let { it.name.ifEmpty { it.host } } ?: "Belum ada profil", fontSize = 22.sp,
                                    fontWeight = FontWeight.Medium, color = cs.onSurface, modifier = Modifier.weight(1f))
                                Text("⌄", fontSize = 28.sp, color = cs.onSurface)
                            }
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            model.profiles.forEach { p ->
                                DropdownMenuItem(text = { Text(p.name.ifEmpty { p.host }) }, onClick = { model.select(p.id); menu = false })
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(sel?.let { describe(it) } ?: "Tambah profil di tab Profil", fontSize = 14.sp,
                        color = cs.onSurfaceVariant, fontFamily = FontFamily.Monospace)
                }
            }

            Spacer(Modifier.height(22.dp))
            Text(
                when (ui.status) {
                    Status.IDLE -> "Terputus"
                    Status.CONNECTING -> ui.message.ifEmpty { "Menyambung…" }
                    Status.CONNECTED -> "Terhubung"
                    Status.ERROR -> ui.message.ifEmpty { "Gagal" }
                },
                fontSize = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.fillMaxWidth(),
                color = if (ui.status == Status.ERROR) cs.error else cs.onBackground,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (ping >= 0) Text("${ping} ms   ", fontSize = 16.sp, color = cs.primary)
                if (ping == -2L) Text("ping gagal   ", fontSize = 16.sp, color = cs.error)
                Text("🌐 ", fontSize = 18.sp)
                Text(ip, fontSize = 18.sp, color = cs.onSurfaceVariant)
            }
            Spacer(Modifier.height(14.dp))

            Surface(shape = RoundedCornerShape(20.dp), color = cs.surface, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Text(if (connected) "Terhubung · ${elapsed(now - ui.since)}" else "Tidak terhubung",
                        fontSize = 20.sp, fontWeight = FontWeight.Medium, color = cs.onSurface)
                    Text("Hari ini ${formatBytes(traffic.first)} · Total ${formatBytes(traffic.second)}", fontSize = 15.sp,
                        color = cs.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(18.dp))
            Text("Log terbaru  ·  geser ke kiri untuk log lengkap", fontSize = 14.sp, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Surface(shape = RoundedCornerShape(20.dp), color = cs.surface, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                    if (logs.isEmpty()) Text("(belum ada log)", fontSize = 13.sp, color = cs.onSurfaceVariant)
                    logs.takeLast(5).forEach {
                        Text(it, fontSize = 13.sp, fontFamily = FontFamily.Monospace, color = cs.onSurface, maxLines = 2)
                    }
                }
            }
        }

        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 22.dp),
            verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp), color = cs.surface,
                modifier = Modifier.clickable {
                    scope.launch(Dispatchers.IO) {
                        Engine.pingMs.value = -1L
                        val ms = Pinger.once(model.s { it.pingTarget })
                        Engine.pingMs.value = if (ms >= 0) ms else -2L
                    }
                }
            ) { Text("Tes ping", fontSize = 18.sp, modifier = Modifier.padding(horizontal = 30.dp, vertical = 22.dp), color = cs.onSurface) }

            Column(horizontalAlignment = Alignment.End) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box {
                        OutlinedButton(onClick = { impMenu = true }, shape = CircleShape) { Text("+ Impor", fontSize = 16.sp) }
                        DropdownMenu(expanded = impMenu, onDismissRequest = { impMenu = false }) {
                            DropdownMenuItem(text = { Text("Dari file") }, onClick = { impMenu = false; onImport() })
                            DropdownMenuItem(text = { Text("Dari clipboard") },
                                onClick = { impMenu = false; model.importText(clip.getText()?.text.orEmpty()) })
                        }
                    }
                    OutlinedButton(onClick = onExport, shape = CircleShape, enabled = model.profiles.isNotEmpty()) {
                        Text("+ Ekspor", fontSize = 16.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onToggle, shape = RoundedCornerShape(24.dp),
                    enabled = sel != null || connected || busy
                ) {
                    Text(
                        when { connected -> "PUTUSKAN"; busy -> "BATAL"; else -> "SAMBUNGKAN" },
                        fontSize = 22.sp, modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LogPage() {
    val cs = MaterialTheme.colorScheme
    val logs by Engine.logs.collectAsState()
    val clip = LocalClipboardManager.current
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Log", fontWeight = FontWeight.Medium, fontSize = 32.sp, color = cs.primary, modifier = Modifier.weight(1f))
            TextButton(onClick = { clip.setText(AnnotatedString(logs.joinToString("\n"))) }) { Text("Salin", fontSize = 16.sp) }
            TextButton(onClick = { Engine.clearLogs() }) { Text("Hapus", fontSize = 16.sp) }
            Spacer(Modifier.width(52.dp))
        }
        Spacer(Modifier.height(10.dp))
        Surface(color = cs.surface, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxSize()) {
            LazyColumn(Modifier.padding(14.dp), reverseLayout = true) {
                items(logs.asReversed()) { Text(it, fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = cs.onSurface) }
            }
        }
    }
}
