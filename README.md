# Xveon Rebuild — Tahap 3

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
