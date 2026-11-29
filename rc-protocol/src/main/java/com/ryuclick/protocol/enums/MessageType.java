package com.ryuclick.protocol.enums;

/** Tipos de mensaje del protocolo RC (SRS §5.1). El código es el byte que viaja en la cabecera. */
public enum MessageType {
    HELLO(0x01),
    MOVE(0x02),
    BUTTON(0x03),
    ACK(0x04),
    STATE(0x05),
    CLOSE(0x06);

    private final int code;

    MessageType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    /** Devuelve el tipo para un código, o {@code null} si no existe. */
    public static MessageType fromCode(int code) {
        for (MessageType type : values()) {
            if (type.code == code) {
                return type;
            }
        }
        return null;
    }
}
