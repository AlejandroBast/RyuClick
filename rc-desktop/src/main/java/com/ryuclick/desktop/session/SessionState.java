package com.ryuclick.desktop.session;

/** Estados de la sesión del receptor (SRS §5.4). */
public enum SessionState {
    /** Sin QR activo ni teléfono. */
    DISCONNECTED,
    /** QR mostrado: esperando handshake DTLS y HELLO del teléfono. */
    PAIRING,
    /** Teléfono autenticado con versión válida: se aceptan gestos. */
    CONNECTED,
    /** Liberando botones e invalidando la sesión. */
    CLOSING
}
