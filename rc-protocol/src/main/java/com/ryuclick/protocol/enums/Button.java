package com.ryuclick.protocol.enums;

/** Botones del mouse que RC puede pulsar. */
public enum Button {
    LEFT(0x01),
    RIGHT(0x02);

    private final int code;

    Button(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    /** Devuelve el botón para un código, o {@code null} si no existe. */
    public static Button fromCode(int code) {
        for (Button button : values()) {
            if (button.code == code) {
                return button;
            }
        }
        return null;
    }
}
