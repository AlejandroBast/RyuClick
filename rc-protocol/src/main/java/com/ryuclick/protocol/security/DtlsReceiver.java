package com.ryuclick.protocol.security;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Arrays;
import org.bouncycastle.tls.DTLSRequest;
import org.bouncycastle.tls.DTLSServerProtocol;
import org.bouncycastle.tls.DTLSTransport;
import org.bouncycastle.tls.DTLSVerifier;
import org.bouncycastle.tls.DatagramSender;
import org.bouncycastle.tls.PSKTlsServer;
import org.bouncycastle.tls.ProtocolVersion;
import org.bouncycastle.tls.TlsPSKIdentityManager;
import org.bouncycastle.tls.crypto.TlsCrypto;
import org.bouncycastle.tls.crypto.impl.bc.BcTlsCrypto;

/**
 * Lado receptor (Windows) del handshake DTLS (RF-003, RF-005).
 *
 * <p>Espera un ClientHello, lo verifica con cookie para no gastar recursos en datagramas
 * falsificados, y negocia DTLS con la clave de vinculación. Si el handshake sale bien, la clave
 * se consume y el socket queda conectado solo a ese teléfono: el sistema operativo descarta
 * cualquier datagrama de otro origen. Si falla, se sigue esperando hasta el plazo.
 */
public final class DtlsReceiver {

    private static final int POLL_MS = 250;

    private DtlsReceiver() {
    }

    /**
     * Acepta un único teléfono.
     *
     * @param socket    socket ya enlazado al puerto del receptor; queda conectado al teléfono y
     *                  lo sigue cerrando quien lo creó
     * @param key       clave del QR; se consume al vincular
     * @param sessionId sessionId del QR
     * @param timeoutMs plazo total para vincular
     * @throws SocketTimeoutException si nadie se vincula a tiempo o la clave caduca
     */
    public static SecureChannel accept(DatagramSocket socket, PairingKey key, int sessionId, int timeoutMs)
            throws IOException {
        TlsCrypto crypto = new BcTlsCrypto(new SecureRandom());
        DTLSVerifier verifier = new DTLSVerifier(crypto);
        long deadline = System.currentTimeMillis() + timeoutMs;
        byte[] buffer = new byte[DtlsConfig.MTU];
        IOException lastFailure = null;

        while (System.currentTimeMillis() < deadline && key.isUsable()) {
            DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
            socket.setSoTimeout(POLL_MS);
            try {
                socket.receive(packet);
            } catch (SocketTimeoutException e) {
                continue;
            }
            InetSocketAddress client = (InetSocketAddress) packet.getSocketAddress();
            DTLSRequest request = verifier.verifyRequest(
                    clientId(client), packet.getData(), packet.getOffset(), packet.getLength(),
                    new ReplySender(socket, client));
            if (request == null) {
                continue;
            }

            socket.connect(client);
            try {
                SocketTransport transport = new SocketTransport(socket, DtlsConfig.MTU);
                DTLSTransport dtls = new DTLSServerProtocol()
                        .accept(new Server(crypto, key, sessionId), transport, request);
                key.consume();
                return new SecureChannel(dtls, sessionId, client);
            } catch (IOException e) {
                // Clave incorrecta, versión o handshake interrumpido: seguir esperando.
                lastFailure = e;
                socket.disconnect();
            }
        }
        SocketTimeoutException timeout = new SocketTimeoutException(
                key.isUsable() ? "ningún teléfono se vinculó a tiempo" : "la clave de vinculación caducó");
        if (lastFailure != null) {
            timeout.initCause(lastFailure);
        }
        throw timeout;
    }

    private static byte[] clientId(InetSocketAddress client) {
        byte[] address = client.getAddress().getAddress();
        return ByteBuffer.allocate(address.length + 2).put(address).putShort((short) client.getPort()).array();
    }

    /** Envía el HelloVerifyRequest al cliente antes de conectar el socket. */
    private static final class ReplySender implements DatagramSender {
        private final DatagramSocket socket;
        private final InetSocketAddress client;

        ReplySender(DatagramSocket socket, InetSocketAddress client) {
            this.socket = socket;
            this.client = client;
        }

        @Override
        public int getSendLimit() {
            return DtlsConfig.MTU - 28;
        }

        @Override
        public void send(byte[] buf, int off, int len) throws IOException {
            socket.send(new DatagramPacket(buf, off, len, client));
        }
    }

    private static final class Server extends PSKTlsServer {
        Server(TlsCrypto crypto, PairingKey key, int sessionId) {
            super(crypto, new IdentityManager(key, sessionId));
        }

        @Override
        protected ProtocolVersion[] getSupportedVersions() {
            return DtlsConfig.VERSIONS;
        }

        @Override
        protected int[] getSupportedCipherSuites() {
            return DtlsConfig.CIPHER_SUITES.clone();
        }

        @Override
        public int getHandshakeTimeoutMillis() {
            return DtlsConfig.HANDSHAKE_TIMEOUT_MS;
        }
    }

    private static final class IdentityManager implements TlsPSKIdentityManager {
        private final PairingKey key;
        private final byte[] expectedIdentity;

        IdentityManager(PairingKey key, int sessionId) {
            this.key = key;
            this.expectedIdentity = DtlsConfig.pskIdentity(sessionId);
        }

        @Override
        public byte[] getHint() {
            return null;
        }

        @Override
        public byte[] getPSK(byte[] identity) {
            if (!Arrays.equals(expectedIdentity, identity)) {
                return null;
            }
            // null hace que Bouncy Castle rechace el handshake con unknown_psk_identity.
            return key.bytesIfUsable();
        }
    }
}
