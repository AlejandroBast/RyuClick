package com.ryuclick.desktop.session;

/**
 * Observador de cambios de sesión (RF-004, RF-019). Se invoca desde el hilo de red: la interfaz
 * debe pasar al hilo de Swing antes de tocar componentes.
 */
public interface SessionListener {

    /**
     * @param state     nuevo estado
     * @param peerName  nombre del teléfono si ya envió HELLO, si no {@code null}
     */
    void onStateChanged(SessionState state, String peerName);

    /** Mensaje comprensible para el usuario (red, versión, caducidad, cierre remoto). */
    void onError(String message);
}
