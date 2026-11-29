package com.ryuclick.protocol.enums;

/** Cambio de estado de un botón. */
public enum ButtonAction {
    DOWN(0x01),
    UP(0x02);

    private final int code;

    ButtonAction(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    /** Devuelve la acción para un código, o {@code null} si no existe. */
    public static ButtonAction fromCode(int code) {
        for (ButtonAction action : values()) {
            if (action.code == code) {
                return action;
            }
        }
        return null;
    }
}
