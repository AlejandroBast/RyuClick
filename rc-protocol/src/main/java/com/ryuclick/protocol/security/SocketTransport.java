package com.ryuclick.protocol.security;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.SocketTimeoutException;
import org.bouncycastle.tls.DatagramTransport;

/**
 * Transporte UDP sobre un socket ya conectado a un único extremo.
 *
 * <p>A diferencia de {@code UDPTransport} de Bouncy Castle, {@link #close()} no cierra el socket:
 * un handshake fallido no debe dejar al receptor sin puerto. El dueño del socket lo cierra.
 */
final class SocketTransport implements DatagramTransport {

    /** Cabecera IPv4 (20) más UDP (8). */
    private static final int IP_UDP_OVERHEAD = 28;

    private final DatagramSocket socket;
    private final int limit;

    SocketTransport(DatagramSocket socket, int mtu) {
        if (!socket.isConnected()) {
            throw new IllegalArgumentException("el socket debe estar conectado");
        }
        this.socket = socket;
        this.limit = mtu - IP_UDP_OVERHEAD;
    }

    @Override
    public int getReceiveLimit() {
        return limit;
    }

    @Override
    public int getSendLimit() {
        return limit;
    }

    @Override
    public int receive(byte[] buf, int off, int len, int waitMillis) throws IOException {
        socket.setSoTimeout(Math.max(1, waitMillis));
        DatagramPacket packet = new DatagramPacket(buf, off, len);
        try {
            socket.receive(packet);
        } catch (SocketTimeoutException e) {
            return -1;
        }
        return packet.getLength();
    }

    @Override
    public void send(byte[] buf, int off, int len) throws IOException {
        socket.send(new DatagramPacket(buf, off, len));
    }

    @Override
    public void close() {
        // El socket lo cierra su dueño.
    }
}
