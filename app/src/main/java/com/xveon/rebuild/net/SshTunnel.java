package com.xveon.rebuild.net;

import com.jcraft.jsch.JSch;
import com.jcraft.jsch.Session;
import com.jcraft.jsch.SocketFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PushbackInputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.cert.X509Certificate;
import java.util.Collections;

import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * Tunnel SSH: transport (langsung / proxy HTTP / TLS+SNI / payload) lalu SSH,
 * dan membuka server SOCKS5 lokal yang meneruskan lewat SSH (direct-tcpip).
 */
public final class SshTunnel {

    public interface Protector { void protect(Socket s); }
    public interface Logger { void log(String msg); }

    public static final class Config {
        public String host = "", user = "", pass = "", payload = "", sni = "", proxyHost = "";
        public int port = 22, proxyPort = 0, timeoutMs = 15000, keepAliveSec = 25;
        public int[] udpgwPorts = new int[0];
        public boolean tls = false, compression = false, debug = false;
    }

    private final Config c;
    private final Protector protector;
    private final Logger logger;
    private Session session;
    private Socks5Server socks;
    private PushbackInputStream transportIn;

    public SshTunnel(Config c, Protector protector, Logger logger) {
        this.c = c;
        this.protector = protector;
        this.logger = logger;
    }

    private void log(String m) { if (logger != null) logger.log(m); }

    /** Menghubungkan SSH dan mengembalikan port SOCKS5 lokal. */
    public int start() throws Exception {
        if (c.host.isEmpty()) throw new IOException("Host kosong");
        final Socket transport = openTransport();
        JSch jsch = new JSch();
        session = jsch.getSession(c.user, c.host, c.port);
        session.setPassword(c.pass);
        session.setConfig("StrictHostKeyChecking", "no");
        session.setConfig("PreferredAuthentications", "password,keyboard-interactive");
        session.setConfig("compression.s2c", "none");
        session.setConfig("compression.c2s", "none");
        if (c.keepAliveSec > 0) {
            session.setServerAliveInterval(c.keepAliveSec * 1000);
            session.setServerAliveCountMax(3);
        }
        if (c.compression) {
            session.setConfig("compression.s2c", "zlib@openssh.com,zlib,none");
            session.setConfig("compression.c2s", "zlib@openssh.com,zlib,none");
            session.setConfig("compression_level", "6");
        }
        if (c.debug) {
            JSch.setLogger(new com.jcraft.jsch.Logger() {
                @Override public boolean isEnabled(int level) { return true; }
                @Override public void log(int level, String message) { SshTunnel.this.log("[jsch] " + message); }
            });
        } else {
            JSch.setLogger(null);
        }
        session.setSocketFactory(new SocketFactory() {
            @Override public Socket createSocket(String h, int p) { return transport; }
            @Override public InputStream getInputStream(Socket s) { return transportIn; }
            @Override public OutputStream getOutputStream(Socket s) throws IOException { return s.getOutputStream(); }
        });
        log("Handshake SSH...");
        session.connect(c.timeoutMs);
        log("SSH terautentikasi sebagai " + c.user);
        socks = new Socks5Server(session, c.udpgwPorts);
        int port = socks.start();
        log("SOCKS5 lokal di 127.0.0.1:" + port);
        return port;
    }

    public boolean isAlive() { return session != null && session.isConnected(); }

    public void stop() {
        try { if (socks != null) socks.stop(); } catch (Throwable ignored) { }
        try { if (session != null) session.disconnect(); } catch (Throwable ignored) { }
        socks = null;
        session = null;
    }

    // ---------------------------------------------------------------- transport

    private Socket openTransport() throws Exception {
        boolean viaProxy = c.proxyHost != null && !c.proxyHost.isEmpty() && c.proxyPort > 0;
        String dialHost = viaProxy ? c.proxyHost : c.host;
        int dialPort = viaProxy ? c.proxyPort : c.port;

        Socket raw = new Socket();
        if (protector != null) protector.protect(raw);
        raw.setTcpNoDelay(true);
        log("Menghubungkan TCP ke " + dialHost + ":" + dialPort);
        raw.connect(new InetSocketAddress(dialHost, dialPort), c.timeoutMs);
        raw.setSoTimeout(c.timeoutMs);

        Socket cur = raw;
        if (c.tls) {
            String sni = (c.sni == null || c.sni.isEmpty()) ? c.host : c.sni;
            // Sertifikat sengaja tidak divalidasi: pada fronting/SNI palsu nama di sertifikat
            // memang tidak cocok. Keamanan data tetap dijaga oleh enkripsi SSH di dalamnya.
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(null, new TrustManager[]{new X509TrustManager() {
                public void checkClientTrusted(X509Certificate[] a, String t) { }
                public void checkServerTrusted(X509Certificate[] a, String t) { }
                public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
            }}, null);
            SSLSocket ss = (SSLSocket) ctx.getSocketFactory().createSocket(raw, sni, dialPort, true);
            try {
                SSLParameters p = ss.getSSLParameters();
                p.setServerNames(Collections.singletonList(new SNIHostName(sni)));
                ss.setSSLParameters(p);
            } catch (Exception e) {
                log("SNI tidak dapat diset: " + e.getMessage());
            }
            log("TLS handshake, SNI=" + sni);
            ss.startHandshake();
            cur = ss;
        }

        transportIn = new PushbackInputStream(cur.getInputStream(), 8192);

        String payload = c.payload == null ? "" : c.payload.trim();
        if (!payload.isEmpty()) {
            String expanded = expand(c.payload);
            log("Mengirim payload (" + expanded.length() + " byte)");
            OutputStream out = cur.getOutputStream();
            out.write(expanded.getBytes(StandardCharsets.ISO_8859_1));
            out.flush();
            readHttpResponseIfAny();
        }
        cur.setSoTimeout(0);
        return cur;
    }

    /** Jika server membalas HTTP, baca header; jika langsung banner SSH, kembalikan byte-nya. */
    private void readHttpResponseIfAny() throws IOException {
        byte[] first = new byte[5];
        int n = 0;
        try {
            while (n < 5) {
                int r = transportIn.read(first, n, 5 - n);
                if (r < 0) throw new IOException("Koneksi ditutup server setelah payload");
                n += r;
            }
        } catch (SocketTimeoutException e) {
            if (n > 0) transportIn.unread(first, 0, n);
            log("Tidak ada respons HTTP, lanjut ke SSH");
            return;
        }
        String head = new String(first, StandardCharsets.ISO_8859_1);
        if (!head.equals("HTTP/")) {
            transportIn.unread(first, 0, n);
            return;
        }
        StringBuilder sb = new StringBuilder(head);
        int state = 0;
        while (state < 4) {
            int b = transportIn.read();
            if (b < 0) throw new IOException("Respons HTTP terpotong");
            sb.append((char) b);
            if ((b == '\r' && (state == 0 || state == 2)) || (b == '\n' && (state == 1 || state == 3))) state++;
            else state = (b == '\r') ? 1 : 0;
            if (sb.length() > 16384) throw new IOException("Header respons terlalu panjang");
        }
        String line = sb.substring(0, sb.indexOf("\r\n") >= 0 ? sb.indexOf("\r\n") : sb.length());
        log("Respons: " + line);
        String[] parts = line.split(" ");
        int code = parts.length > 1 ? parseInt(parts[1]) : 0;
        if (code != 101 && code != 200) throw new IOException("Server menolak payload: " + line);
    }

    private static int parseInt(String s) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return 0; }
    }

    private String expand(String p) {
        String hp = c.host + ":" + c.port;
        return p.replace("\\r", "\r").replace("\\n", "\n")
                .replace("[crlf]", "\r\n").replace("[cr]", "\r").replace("[lf]", "\n")
                .replace("[host_port]", hp).replace("[ssh]", hp)
                .replace("[host]", c.host).replace("[port]", String.valueOf(c.port))
                .replace("[protocol]", "HTTP/1.1");
    }
}
