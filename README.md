# Xveon Rebuild — Tahap 4

Aplikasi VPN Android (Kotlin + Java + Go), dibuat ulang dari hasil bedah XVEON Tunnel Pro 13.1.

## Arsitektur
- **Kotlin** (`app/.../ui`, `vpn`, `data`): UI Compose (4 tema), VpnService, profil, impor/ekspor `.xveon`.
- **Java** (`app/.../net`): SSH (JSch), payload/SNI/TLS, server SOCKS5 lokal (CONNECT + DNS via SSH).
- **Go** (`core/`): core native lewat gomobile; tun2socks (TUN -> SOCKS5) + Xray-core. DNSTT menyusul di sini.

Alur: Aplikasi -> TUN -> tun2socks (Go) -> SOCKS5 lokal (Java) -> SSH (payload/SNI) -> server.

## Build (GitHub Actions)
1. Buat repo baru, upload isi folder ini ke branch `main`.
2. Actions -> "Build APK" jalan otomatis (atau Run workflow).
3. Unduh artifact `xveon-rebuild-apk`.

## Status
Tahap 1: SSH (+payload, TLS/SNI, proxy HTTP), tema, profil, impor/ekspor, DNS via SSH.
Tahap 2: Xray (VLESS/VMess/Trojan/Shadowsocks; WS/gRPC/HTTPUpgrade/H2; TLS/Reality; TLS Fragment; UDP lewat SOCKS5 Xray). Tahap 3: SlowDNS/DNSTT, UDP Custom, UDPGW. Tahap 4: OpenVPN, Load Balance, auto reconnect, tile, mode pesawat.
Profil mode lain sudah bisa disimpan tetapi belum bisa disambungkan.

## Tahap 3
- **UDPGW lewat SSH:** isi "Port UDPGW" (mis. 7300, sesuai badvpn-udpgw di server, listen 127.0.0.1). UDP non-DNS dimultipleks lewat satu channel SSH.
- **SlowDNS/DNSTT:** SSH dibungkus dnstt (NS domain + public key hex + resolver). Klien dnstt diambil dari upstream saat build CI
  (`git clone https://www.bamsoftware.com/git/dnstt.git`) lalu dipatch oleh `scripts/patch_dnstt.py`.
  Jika langkah ini gagal, CI memberi peringatan dan APK tetap jadi, tetapi mode SlowDNS menampilkan pesan "Core DNSTT tidak ikut ter-build".
- **UDP Custom:** tidak didukung (protokol tertutup, tanpa spesifikasi publik).

## Tahap 4
- **UI:** tab Home / Profil / Setelan / Petunjuk. Layar Home diperkecil 25% (`HOME_SCALE` di `ui/Home.kt`), geser kiri untuk log lengkap.
- **Tema:** dipilih lewat satu baris di Setelan (Bawaan HP, Gelap, Terang, Malam Lembut, Krem Kertas).
- **Setelan:** DNS, MTU, UDPGW otomatis (7300/7200/7100/7400/7500), per-app proxy, sambung ulang otomatis + failover,
  auto ping lewat jalur tunnel, SSH keep-alive/kompresi/debug, sambung otomatis saat dibuka, pemakaian data, tethering non-root (proxy SOCKS5, TCP).
- **Cadangan:** `.xveonbak` (profil + setelan), enkripsi AES-GCM opsional.
- **Quick Settings tile** "Xveon".
- **Belum ada:** OpenVPN, UDP Custom, mode pesawat (Root/Shizuku), tethering root (iptables).
