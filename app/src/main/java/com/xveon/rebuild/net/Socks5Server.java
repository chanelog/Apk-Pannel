package com.xveon.rebuild.net;

import com.jcraft.jsch.ChannelDirectTCPIP;
import com.jcraft.jsch.Session;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Server SOCKS5 lokal. CONNECT diteruskan lewat SSH direct-tcpip.
 * UDP ASSOCIATE: DNS (port 53) dikonversi menjadi DNS-over-TCP lewat SSH;
 * UDP lain diteruskan lewat UDPGW (badvpn-udpgw di sisi server) bila port UDPGW diisi.
 */
final class Socks5Server {
    private final Session session;
    private final ExecutorService pool = Executors.newCachedThreadPool();
    private ServerSocket server;
    private volatile boolean running;
    private final UdpGw udpgw;

    Socks5Server(Session session, int[] udpgwPorts) {
        this.session = session;
        this.udpgw = (udpgwPorts != null && udpgwPorts.length > 0) ? new UdpGw(session, udpgwPorts, pool) : null;
    }

    int start() throws IOException {
        server = new ServerSocket(0, 128, InetAddress.getByName("127.0.0.1"));
        running = true;
        pool.execute(() -> {
            while (running) {
                try {
                    final Socket s = server.accept();
                    pool.execute(() -> handle(s));
                } catch (IOException e) {
                    break;
                }
            }
        });
        return server.getLocalPort();
    }

    void stop() {
        running = false;
        try { if (server != null) server.close(); } catch (IOException ignored) { }
        if (udpgw != null) udpgw.close();
        pool.shutdownNow();
    }

    private void handle(Socket c) {
        try {
            c.setTcpNoDelay(true);
            DataInputStream in = new DataInputStream(c.getInputStream());
            OutputStream out = c.getOutputStream();
            if (in.readUnsignedByte() != 5) { c.close(); return; }
            int nm = in.readUnsignedByte();
            in.readFully(new byte[nm]);
            out.write(new byte[]{5, 0});
            out.flush();

            in.readUnsignedByte(); // ver
            int cmd = in.readUnsignedByte();
            in.readUnsignedByte(); // rsv
            int atyp = in.readUnsignedByte();
            String host = readHost(in, atyp);
            int port = in.readUnsignedShort();

            if (cmd == 1) {
                connect(c, in, out, host, port);
            } else if (cmd == 3) {
                udpAssociate(c, in, out);
            } else {
                out.write(new byte[]{5, 7, 0, 1, 0, 0, 0, 0, 0, 0});
                c.close();
            }
        } catch (Throwable t) {
            try { c.close(); } catch (IOException ignored) { }
        }
    }

    private static String readHost(DataInputStream in, int atyp) throws IOException {
        switch (atyp) {
            case 1: {
                byte[] b = new byte[4];
                in.readFully(b);
                return InetAddress.getByAddress(b).getHostAddress();
            }
            case 3: {
                byte[] b = new byte[in.readUnsignedByte()];
                in.readFully(b);
                return new String(b, "ISO-8859-1");
            }
            case 4: {
                byte[] b = new byte[16];
                in.readFully(b);
                return InetAddress.getByAddress(b).getHostAddress();
            }
            default:
                throw new IOException("ATYP tidak dikenal");
        }
    }

    private void connect(Socket c, DataInputStream cin, OutputStream cout, String host, int port) throws Exception {
        ChannelDirectTCPIP ch;
        InputStream rin;
        OutputStream rout;
        try {
            ch = (ChannelDirectTCPIP) session.openChannel("direct-tcpip");
            ch.setHost(host);
            ch.setPort(port);
            rin = ch.getInputStream();
            rout = ch.getOutputStream();
            ch.connect(10000);
        } catch (Throwable t) {
            cout.write(new byte[]{5, 5, 0, 1, 0, 0, 0, 0, 0, 0});
            c.close();
            return;
        }
        cout.write(new byte[]{5, 0, 0, 1, 0, 0, 0, 0, 0, 0});
        cout.flush();
        final ChannelDirectTCPIP chf = ch;
        Thread up = new Thread(() -> {
            copy(cin, rout);
            chf.disconnect();
        }, "socks-up");
        up.setDaemon(true);
        up.start();
        copy(rin, cout);
        try { c.close(); } catch (IOException ignored) { }
        ch.disconnect();
    }

    private static void copy(InputStream in, OutputStream out) {
        byte[] buf = new byte[16384];
        try {
            int n;
            while ((n = in.read(buf)) >= 0) {
                if (n > 0) { out.write(buf, 0, n); out.flush(); }
            }
        } catch (IOException ignored) { }
    }

    // ---------------------------------------------------------------- UDP (DNS saja)

    private void udpAssociate(final Socket c, DataInputStream cin, OutputStream cout) throws Exception {
        final DatagramSocket udp = new DatagramSocket(0, InetAddress.getByName("127.0.0.1"));
        int p = udp.getLocalPort();
        cout.write(new byte[]{5, 0, 0, 1, 127, 0, 0, 1, (byte) (p >> 8), (byte) p});
        cout.flush();

        pool.execute(() -> {
            byte[] buf = new byte[4096];
            while (!udp.isClosed()) {
                try {
                    final DatagramPacket pk = new DatagramPacket(buf, buf.length);
                    udp.receive(pk);
                    final byte[] data = java.util.Arrays.copyOf(pk.getData(), pk.getLength());
                    final java.net.SocketAddress from = pk.getSocketAddress();
                    pool.execute(() -> handleUdp(udp, data, from));
                } catch (IOException e) {
                    break;
                }
            }
        });

        // Asosiasi hidup selama koneksi kontrol TCP terbuka.
        try { while (cin.read() >= 0) { /* abaikan */ } } catch (IOException ignored) { }
        udp.close();
        c.close();
    }

    private void handleUdp(DatagramSocket udp, byte[] d, java.net.SocketAddress from) {
        try {
            if (d.length < 10 || d[2] != 0) return;
            int atyp = d[3] & 0xff;
            int off = 4;
            String host;
            byte[] raw;
            if (atyp == 1) { raw = java.util.Arrays.copyOfRange(d, off, off + 4); host = InetAddress.getByAddress(raw).getHostAddress(); off += 4; }
            else if (atyp == 3) {
                int l = d[off] & 0xff; host = new String(d, off + 1, l, "ISO-8859-1"); off += 1 + l;
                raw = InetAddress.getByName(host).getAddress();
            }
            else if (atyp == 4) { raw = java.util.Arrays.copyOfRange(d, off, off + 16); host = InetAddress.getByAddress(raw).getHostAddress(); off += 16; }
            else return;
            int port = ((d[off] & 0xff) << 8) | (d[off + 1] & 0xff);
            off += 2;
            byte[] payload = java.util.Arrays.copyOfRange(d, off, d.length);
            if (port == 53) {
                byte[] resp = dnsOverTcp(host, payload);
                if (resp == null) return;
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                bo.write(d, 0, off); // header asli (alamat tujuan sama)
                bo.write(resp);
                byte[] outb = bo.toByteArray();
                udp.send(new DatagramPacket(outb, outb.length, from));
            } else if (udpgw != null) {
                udpgw.send(udp, from, java.util.Arrays.copyOf(d, off), raw, payload, port);
            }
        } catch (Throwable ignored) { }
    }

    private byte[] dnsOverTcp(final String host, final byte[] q) {
        Future<byte[]> f = pool.submit(new Callable<byte[]>() {
            @Override public byte[] call() throws Exception {
                ChannelDirectTCPIP ch = (ChannelDirectTCPIP) session.openChannel("direct-tcpip");
                try {
                    ch.setHost(host);
                    ch.setPort(53);
                    InputStream in = ch.getInputStream();
                    OutputStream out = ch.getOutputStream();
                    ch.connect(5000);
                    out.write(new byte[]{(byte) (q.length >> 8), (byte) q.length});
                    out.write(q);
                    out.flush();
                    DataInputStream di = new DataInputStream(in);
                    int len = di.readUnsignedShort();
                    byte[] r = new byte[len];
                    di.readFully(r);
                    return r;
                } finally {
                    ch.disconnect();
                }
            }
        });
        try {
            return f.get(6, TimeUnit.SECONDS);
        } catch (Throwable t) {
            f.cancel(true);
            return null;
        }
    }
}
