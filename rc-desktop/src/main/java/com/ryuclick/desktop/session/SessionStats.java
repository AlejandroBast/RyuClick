package com.ryuclick.desktop.session;

import java.util.concurrent.atomic.AtomicLong;

/** Contadores de la sesión que muestra la ventana (movimientos, clics y tiempo conectado). */
public final class SessionStats {

    private final AtomicLong movements = new AtomicLong();
    private final AtomicLong clicks = new AtomicLong();
    private volatile long connectedSinceMs;

    void reset() {
        movements.set(0);
        clicks.set(0);
        connectedSinceMs = 0;
    }

    void markConnected(long nowMs) {
        connectedSinceMs = nowMs;
    }

    void markDisconnected() {
        connectedSinceMs = 0;
    }

    void countMovement() {
        movements.incrementAndGet();
    }

    void countClick() {
        clicks.incrementAndGet();
    }

    public long movements() {
        return movements.get();
    }

    public long clicks() {
        return clicks.get();
    }

    /** Milisegundos conectado, o 0 si no hay sesión. */
    public long activeMillis(long nowMs) {
        long since = connectedSinceMs;
        return since == 0 ? 0 : Math.max(0, nowMs - since);
    }
}
