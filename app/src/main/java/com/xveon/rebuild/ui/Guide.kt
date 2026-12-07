package com.xveon.rebuild.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val guide = listOf(
    "Mulai cepat" to "1. Buka tab Profil, ketuk Tambah, atau impor file .xveon / tempel link (ssh://, vless://, vmess://, trojan://, ss://).\n" +
        "2. Pilih profil di tab Home, lalu ketuk SAMBUNGKAN dan setujui izin VPN.",
    "Mode SSH" to "Isi host, port, username, password. Opsional: payload (placeholder [crlf] [host] [port] [protocol] [host_port]), " +
        "TLS dengan SNI/bug host, dan proxy HTTP. Port UDPGW di profil dipakai bila Tunnel Engine diset 'Sesuai profil'.",
    "Mode Xray" to "Tempel link VLESS/VMess/Trojan/Shadowsocks di kolom Link. Opsi TLS Fragment dan override SNI tersedia.",
    "Mode SlowDNS" to "Isi NS domain, public key (64 hex), dan resolver DNS. Server harus menjalankan dnstt-server yang meneruskan ke SSH.",
    "Setelan penting" to "• Sambung ulang otomatis: sesi dibangun ulang bila SSH putus atau ping gagal berturut-turut.\n" +
        "• Failover: pindah ke profil berikutnya bila gagal berulang.\n" +
        "• Per-app proxy: pilih aplikasi yang lewat tunnel atau dikecualikan.\n" +
        "• Tethering non-root: membuka proxy SOCKS5 di port hotspot (hanya TCP).\n" +
        "• Cadangan: .xveonbak berisi profil + setelan, bisa dienkripsi password.",
    "Tile" to "Tambahkan tile 'Xveon' dari panel Quick Settings untuk menyambung atau memutus tanpa membuka aplikasi.",
    "Belum tersedia" to "OpenVPN, UDP Custom, mode pesawat (Root/Shizuku), dan tethering root (iptables) belum ada di build ini."
)

@Composable
fun GuideScreen() {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Text("Petunjuk", fontSize = 28.sp, color = cs.primary, fontWeight = FontWeight.Medium)
        guide.forEach { (t, b) ->
            Spacer(Modifier.height(16.dp))
            Text(t, fontWeight = FontWeight.SemiBold, color = cs.onBackground)
            Spacer(Modifier.height(4.dp))
            Text(b, fontSize = 14.sp, color = cs.onSurfaceVariant)
        }
    }
}
