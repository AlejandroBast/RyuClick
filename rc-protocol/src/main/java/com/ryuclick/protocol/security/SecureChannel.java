package com.ryuclick.protocol.security;

import com.ryuclick.protocol.codec.Envelope;
import com.ryuclick.protocol.codec.PacketCodec;
import com.ryuclick.protocol.packets.Packet;
import com.ryuclick.protocol.validation.ProtocolException;
import java.io.Closeable;
import java.io.IOException;
import java.net.SocketAddress;
import org.bouncycastle.tls.DTLSTransport;

/**
 * Canal DTLS ya autenticado con un único extremo. Envía y recibe paquetes RC del sessionId
 * de la vinculación y descarta cualquier otro (RNF-004).
 */
public final class SecureChannel implements Closeable {

    private final DTLSTransport transport;
    private final int sessionId;
    private final SocketAddress peer;
    private final byte[] receiveBuffer;

    SecureChannel(DTLSTransport transport, int sessionId, SocketAddress peer) throws IOException {
        this.transport = transport;
        this.sessionId = sessionId;
        this.peer = peer;
        this.receiveBuffer = new byte[transport.getReceiveLimit()];
    }

    public int sessionId() {
        return sessionId;
    }

    /** Dirección del otro extremo. */
    public SocketAddress peer() {
        return peer;
    }

    public void send(Packet packet) throws IOException {
        byte[] data = PacketCodec.encode(new Envelope(sessionId, packet));
        transport.send(data, 0, data.length);
    }

    /**
     * Espera un paquete hasta {@code timeoutMs}.
     *
     * @return el paquete, o {@code null} si no llegó nada a tiempo
     * @throws ProtocolException si el datagrama no cumple el protocolo o es de otra sesión;
     *     el canal sigue abierto y el llamador decide si continuar
     */
    public Packet receive(int timeoutMs) throws IOException, ProtocolException {
        int length = transport.receive(receiveBuffer, 0, receiveBuffer.length, timeoutMs);
        if (length < 0) {
            return null;
        }
        Envelope envelope = PacketCodec.decode(receiveBuffer, 0, length);
        if (envelope.sessionId() != sessionId) {
            throw new ProtocolException("datagrama de otra sesión");
        }
        return envelope.packet();
    }

    /** Envía close_notify de DTLS. El socket lo cierra quien lo creó. */
    @Override
    public void close() throws IOException {
        transport.close();
    }
}
