package com.ryuclick.protocol.security;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;

/**
 * Clave temporal de vinculación de un solo uso (SRS §5.5). Solo vive en memoria.
 *
 * <p>Se puede usar mientras no haya caducado ni se haya consumido. Al vincular con éxito o al
 * cancelar se llama a {@link #consume()}, que borra los bytes. {@link #toString()} nunca muestra
 * la clave.
 */
public final class PairingKey {

    /** Longitud de la clave en bytes (256 bits). */
    public static final int LENGTH = 32;

    private final byte[] key;
    private final Instant expiresAt;
    private final Clock clock;
    private boolean consumed;

    private PairingKey(byte[] key, Instant expiresAt, Clock clock) {
        this.key = key;
        this.expiresAt = expiresAt;
        this.clock = clock;
    }

    /** Genera una clave aleatoria que caduca tras {@code ttl}. */
    public static PairingKey generate(Duration ttl) {
        return generate(ttl, new SecureRandom(), Clock.systemUTC());
    }

    static PairingKey generate(Duration ttl, SecureRandom random, Clock clock) {
        if (ttl.isNegative() || ttl.isZero()) {
            throw new IllegalArgumentException("la duración debe ser positiva");
        }
        byte[] key = new byte[LENGTH];
        random.nextBytes(key);
        return new PairingKey(key, clock.instant().plus(ttl), clock);
    }

    /** Indica si la clave aún puede usarse para autenticar un handshake. */
    public synchronized boolean isUsable() {
        return !consumed && clock.instant().isBefore(expiresAt);
    }

    /** Copia de la clave si se puede usar, o {@code null} si caducó o ya se consumió. */
    public synchronized byte[] bytesIfUsable() {
        return isUsable() ? key.clone() : null;
    }

    /** Invalida la clave y borra sus bytes. Es idempotente. */
    public synchronized void consume() {
        consumed = true;
        Arrays.fill(key, (byte) 0);
    }

    public Instant expiresAt() {
        return expiresAt;
    }

    @Override
    public String toString() {
        return "PairingKey[expiresAt=" + expiresAt + ", usable=" + isUsable() + "]";
    }
}
