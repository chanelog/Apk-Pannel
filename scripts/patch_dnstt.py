#!/usr/bin/env python3
"""Menyesuaikan dnstt-client (package main) agar bisa dipakai sebagai library Go.
Keluar dengan kode 1 jika struktur sumber tidak sesuai harapan (fitur DNSTT dilewati, build tetap jalan)."""
import glob, re, sys

d = sys.argv[1]
files = glob.glob(d + '/*.go')
if not files:
    sys.exit('tidak ada file go')

main_found = False
patched_listener = False
run_ok = False
for f in files:
    s = open(f).read()
    s = re.sub(r'^package main\b', 'package dnsttc', s, flags=re.M)
    if 'func main() {' in s:
        s = s.replace('func main() {', 'func clientMainUnused() {')
        main_found = True
    if re.search(r'ln, err := net\.ListenTCP\("tcp", localAddr\)\n', s):
        s = re.sub(r'(ln, err := net\.ListenTCP\("tcp", localAddr\)\n)', r'\1\tif err == nil {\n\t\txvLn = ln\n\t}\n', s, count=1)
        patched_listener = True
    if 'func run(pubkey []byte, domain dns.Name, localAddr *net.TCPAddr, remoteAddr net.Addr, pconn net.PacketConn) error' in s:
        run_ok = True
    open(f, 'w').write(s)

if not (main_found and patched_listener and run_ok):
    sys.exit('struktur dnstt-client tidak cocok: main=%s listener=%s run=%s' % (main_found, patched_listener, run_ok))

open(d + '/xvapi.go', 'w').write('''package dnsttc

import (
	"encoding/hex"
	"fmt"
	"log"
	"net"
	"sync"

	"www.bamsoftware.com/git/dnstt.git/dns"
)

var (
	xvMu      sync.Mutex
	xvLn      *net.TCPListener
	xvStarted bool
)

// Start menjalankan klien DNSTT (mode UDP) di latar belakang.
func Start(pubkeyHex, domain, resolver, listen string) error {
	xvMu.Lock()
	defer xvMu.Unlock()
	if xvStarted {
		return fmt.Errorf("dnstt sudah berjalan")
	}
	pub, err := hex.DecodeString(pubkeyHex)
	if err != nil || len(pub) != 32 {
		return fmt.Errorf("public key harus 64 karakter hex")
	}
	name, err := dns.ParseName(domain)
	if err != nil {
		return fmt.Errorf("domain nameserver tidak valid: %w", err)
	}
	local, err := net.ResolveTCPAddr("tcp", listen)
	if err != nil {
		return err
	}
	remote, err := net.ResolveUDPAddr("udp", resolver)
	if err != nil {
		return fmt.Errorf("resolver tidak valid: %w", err)
	}
	udpConn, err := net.ListenUDP("udp", nil)
	if err != nil {
		return err
	}
	pconn := NewDNSPacketConn(udpConn, remote, name)
	xvStarted = true
	go func() {
		err := run(pub, name, local, remote, pconn)
		log.Printf("dnstt berhenti: %v", err)
		xvMu.Lock()
		xvStarted = false
		xvLn = nil
		xvMu.Unlock()
	}()
	return nil
}

// Stop menutup listener sehingga run() selesai.
func Stop() {
	xvMu.Lock()
	defer xvMu.Unlock()
	if xvLn != nil {
		_ = xvLn.Close()
	}
}
''')
print('patch dnstt OK')
