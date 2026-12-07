// Package xcore: core native (Go) untuk Xveon Rebuild.
// Tahap 1: jembatan TUN -> SOCKS5 (tun2socks).
// Tahap 2: Xray-core (VLESS/VMess/Trojan/Shadowsocks) sebagai SOCKS5 lokal.
// Tahap 3+: DNSTT/SlowDNS, UDP custom ditambahkan di sini.
package xcore

import (
	"fmt"
	"strings"
	"sync"

	_ "golang.org/x/mobile/bind"

	"github.com/xjasonlyu/tun2socks/v2/engine"
	"github.com/xtls/xray-core/core"
	"github.com/xtls/xray-core/infra/conf/serial"
	_ "github.com/xtls/xray-core/main/distro/all"
)

var (
	mu         sync.Mutex
	tunRunning bool
	xray       *core.Instance
)

// Version mengembalikan versi core.
func Version() string { return "xcore 0.2 (tun2socks + xray)" }

// XrayVersion mengembalikan versi Xray-core yang di-embed.
func XrayVersion() string { return core.Version() }

// StartTun menjalankan forwarding dari file descriptor TUN ke proxy SOCKS5.
// proxy contoh: "socks5://127.0.0.1:1080". Go mengambil alih (menutup) fd saat StopTun.
func StartTun(fd int, mtu int, proxy string) error {
	mu.Lock()
	defer mu.Unlock()
	if tunRunning {
		return fmt.Errorf("tun sudah berjalan")
	}
	engine.Insert(&engine.Key{
		Proxy:    proxy,
		Device:   fmt.Sprintf("fd://%d", fd),
		MTU:      mtu,
		LogLevel: "warn",
	})
	engine.Start()
	tunRunning = true
	return nil
}

// StopTun menghentikan forwarding.
func StopTun() {
	mu.Lock()
	defer mu.Unlock()
	if !tunRunning {
		return
	}
	engine.Stop()
	tunRunning = false
}

// StartXray menjalankan Xray-core dari config JSON (inbound SOCKS5 lokal).
func StartXray(configJSON string) error {
	mu.Lock()
	defer mu.Unlock()
	if xray != nil {
		return fmt.Errorf("xray sudah berjalan")
	}
	cfg, err := serial.LoadJSONConfig(strings.NewReader(configJSON))
	if err != nil {
		return fmt.Errorf("config xray tidak valid: %w", err)
	}
	inst, err := core.New(cfg)
	if err != nil {
		return fmt.Errorf("gagal membuat instance xray: %w", err)
	}
	if err := inst.Start(); err != nil {
		return fmt.Errorf("gagal memulai xray: %w", err)
	}
	xray = inst
	return nil
}

// StopXray menghentikan Xray-core.
func StopXray() {
	mu.Lock()
	defer mu.Unlock()
	if xray == nil {
		return
	}
	_ = xray.Close()
	xray = nil
}
