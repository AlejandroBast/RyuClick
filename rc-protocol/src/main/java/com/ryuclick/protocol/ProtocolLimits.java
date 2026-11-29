package com.ryuclick.protocol;

/** Constantes del protocolo RC. Valores provisionales, ver docs/PROTOCOL.md. */
public final class ProtocolLimits {

    /** Puerto UDP por defecto del receptor (provisional). */
    public static final int DEFAULT_PORT = 47820;

    /** Tamaño máximo de un datagrama RC en bytes. */
    public static final int MAX_DATAGRAM_BYTES = 128;

    /** Longitud máxima del nombre visible en UTF-8. */
    public static final int MAX_NAME_BYTES = 64;

    /** Intervalo de envío de STATE en milisegundos (SRS §5.5). */
    public static final int STATE_INTERVAL_MS = 500;

    /** Tiempo sin señal válida tras el que se cierra la sesión (RNF-007). */
    public static final int SESSION_TIMEOUT_MS = 2000;

    /** Máximo de actualizaciones MOVE por segundo (RNF-003: empezó en 60 y se subió tras medir saltos). */
    public static final int MAX_MOVE_RATE_HZ = 120;

    private ProtocolLimits() {
    }
}
