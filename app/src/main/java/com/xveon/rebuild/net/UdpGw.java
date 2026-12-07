package com.xveon.rebuild.net;

import com.jcraft.jsch.ChannelDirectTCPIP;
import com.jcraft.jsch.Session;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.SocketAddress;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;

/**
 * Klien protokol badvpn-udpgw. Satu channel direct-tcpip ke 127.0.0.1:port di server SSH
 * dipakai bersama untuk semua aliran UDP (dimultipleks dengan conid).
 *
 * Framing: [len LE16][flags(1)][conid LE16][addr 4/16][port BE16][data]
 * flags: 0x01 keepalive, 0x02 rebind, 0x04 dns, 0x08 ipv6.
 */
final class UdpGw {
    private static final class Con {
        int id;
        DatagramSocket udp;
        SocketAddress from;
        byte[] header;
        volatile long last;
    }

    private final Session session;
    private final int gwPort;
    private final ExecutorService pool;
    private final Map<String, Con> byKey = new ConcurrentHashMap<>();
    private final Map<Integer, Con> byId = new ConcurrentHashMap<>();
    private ChannelDirectTCPIP ch;
    private OutputStream out;
    private int nextId = 1;
    private volatile boolean closed;

    UdpGw(Session session, int gwPort, ExecutorService pool) {
        this.session = session;
        this.gwPort = gwPort;
        this.pool = pool;
    }

    private void ensure() throws Exception {
        if (ch != null && ch.isConnected()) return;
        reset();
        ChannelDirectTCPIP c = (ChannelDirectTCPIP) session.openChannel("direct-tcpip");
        c.setHost("127.0.0.1");
        c.setPort(gwPort);
        final DataInputStream in = new DataInputStream(c.getInputStream());
        out = c.getOutputStream();
        c.connect(8000);
        ch = c;
        pool.execute(() -> readLoop(in, c));
    }

    private void reset() {
        try { if (ch != null) ch.disconnect(); } catch (Throwable ignored) { }
        ch = null;
        byKey.clear();
        byId.clear();
    }

    synchronized void send(DatagramSocket udp, SocketAddress from, byte[] hdr, byte[] addr, byte[] data, int port) throws Exception {
        if (closed) return;
        ensure();
        String key = from + "|" + Arrays.toString(addr) + ":" + port;
        Con c = byKey.get(key);
        if (c == null) {
            purge();
            c = new Con();
            c.id = nextId++;
            if (nextId > 65000) nextId = 1;
            c.header = hdr;
            byKey.put(key, c);
            byId.put(c.id, c);
        }
        c.udp = udp;
        c.from = from;
        c.last = System.currentTimeMillis();

        boolean v6 = addr.length == 16;
        int bodyLen = 3 + addr.length + 2 + data.length;
        if (bodyLen > 65535) return;
        ByteArrayOutputStream b = new ByteArrayOutputStream(bodyLen + 2);
        b.write(bodyLen & 0xff);
        b.write((bodyLen >> 8) & 0xff);
        b.write(v6 ? 0x08 : 0x00);
        b.write(c.id & 0xff);
        b.write((c.id >> 8) & 0xff);
        b.write(addr);
        b.write((port >> 8) & 0xff);
        b.write(port & 0xff);
        b.write(data);
        out.write(b.toByteArray());
        out.flush();
    }

    private void purge() {
        if (byKey.size() < 256) return;
        long now = System.currentTimeMillis();
        for (Map.Entry<String, Con> e : byKey.entrySet()) {
            if (now - e.getValue().last > 60000) {
                byKey.remove(e.getKey());
                byId.remove(e.getValue().id);
            }
        }
    }

    private void readLoop(DataInputStream in, ChannelDirectTCPIP mine) {
        try {
            while (!closed) {
                int len = in.readUnsignedByte() | (in.readUnsignedByte() << 8);
                byte[] body = new byte[len];
                in.readFully(body);
                if (len < 3) continue;
                int flags = body[0] & 0xff;
                if ((flags & 0x01) != 0) continue; // keepalive
                int id = (body[1] & 0xff) | ((body[2] & 0xff) << 8);
                int off = 3 + (((flags & 0x08) != 0) ? 16 : 4) + 2;
                if (off > len) continue;
                Con c = byId.get(id);
                if (c == null || c.udp == null || c.udp.isClosed()) continue;
                byte[] pay = Arrays.copyOfRange(body, off, len);
                byte[] pkt = new byte[c.header.length + pay.length];
                System.arraycopy(c.header, 0, pkt, 0, c.header.length);
                System.arraycopy(pay, 0, pkt, c.header.length, pay.length);
                c.last = System.currentTimeMillis();
                c.udp.send(new DatagramPacket(pkt, pkt.length, c.from));
            }
        } catch (Throwable ignored) {
        } finally {
            synchronized (this) {
                if (ch == mine) reset();
            }
        }
    }

    synchronized void close() {
        closed = true;
        reset();
    }
}
