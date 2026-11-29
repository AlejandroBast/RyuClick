package com.ryuclick.protocol.security;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.security.SecureRandom;
import java.util.Arrays;
import org.bouncycastle.tls.BasicTlsPSKIdentity;
import org.bouncycastle.tls.DTLSClientProtocol;
import org.bouncycastle.tls.DTLSTransport;
import org.bouncycastle.tls.PSKTlsClient;
import org.bouncycastle.tls.ProtocolVersion;
import org.bouncycastle.tls.crypto.TlsCrypto;
import org.bouncycastle.tls.crypto.impl.bc.BcTlsCrypto;

/** Lado teléfono (Android) del handshake DTLS con los datos leídos del QR (RF-002, RF-003). */
public final class DtlsPhone {

    private DtlsPhone() {
    }

    /**
     * Conecta con el receptor indicado en el QR.
     *
     * @param socket socket sin conectar; queda conectado al receptor y lo sigue cerrando quien lo creó
     * @throws IOException si el receptor no responde, rechaza la clave o el handshake falla
     */
    public static SecureChannel connect(DatagramSocket socket, PairingInfo info) throws IOException {
        InetSocketAddress receiver = new InetSocketAddress(info.host(), info.port());
        socket.connect(receiver);
        byte[] key = info.key();
        try {
            TlsCrypto crypto = new BcTlsCrypto(new SecureRandom());
            Client client = new Client(crypto, new BasicTlsPSKIdentity(DtlsConfig.pskIdentity(info.sessionId()), key));
            SocketTransport transport = new SocketTransport(socket, DtlsConfig.MTU);
            DTLSTransport dtls = new DTLSClientProtocol().connect(client, transport);
            return new SecureChannel(dtls, info.sessionId(), receiver);
        } catch (IOException e) {
            socket.disconnect();
            throw e;
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    private static final class Client extends PSKTlsClient {
        Client(TlsCrypto crypto, BasicTlsPSKIdentity identity) {
            super(crypto, identity);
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
}
