package com.ryuclick.protocol.security;

import java.nio.charset.StandardCharsets;
import org.bouncycastle.tls.CipherSuite;
import org.bouncycastle.tls.ProtocolVersion;

/**
 * Parámetros DTLS comunes a cliente y receptor (SRS §5.5, provisionales).
 *
 * <p>DTLS 1.2 con PSK y ECDHE: la clave del QR autentica ambos extremos y ECDHE da secreto hacia
 * adelante. Solo se permiten suites AEAD.
 */
final class DtlsConfig {

    /** MTU supuesto de la LAN para el transporte UDP. */
    static final int MTU = 1500;

    /** Tiempo máximo del handshake completo. */
    static final int HANDSHAKE_TIMEOUT_MS = 5000;

    static final int[] CIPHER_SUITES = {
        CipherSuite.TLS_ECDHE_PSK_WITH_CHACHA20_POLY1305_SHA256,
        CipherSuite.TLS_ECDHE_PSK_WITH_AES_128_GCM_SHA256,
    };

    static final ProtocolVersion[] VERSIONS = ProtocolVersion.DTLSv12.only();

    private DtlsConfig() {
    }

    /** Identidad PSK: liga el handshake al sessionId del QR. */
    static byte[] pskIdentity(int sessionId) {
        return ("rc1-" + Integer.toHexString(sessionId)).getBytes(StandardCharsets.US_ASCII);
    }
}
