package com.ryuclick.protocol.enums;

/** Motivo de cierre de sesión enviado en CLOSE. */
public enum CloseReason {
    /** El usuario pulsó Desconectar. */
    USER(0x01),
    /** Se superó el plazo sin señal o sin ACK. */
    TIMEOUT(0x02),
    /** Error de protocolo o de validación. */
    ERROR(0x03);

    private final int code;

    CloseReason(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    /** Devuelve el motivo para un código, o {@code null} si no existe. */
    public static CloseReason fromCode(int code) {
        for (CloseReason reason : values()) {
            if (reason.code == code) {
                return reason;
            }
        }
        return null;
    }
}
