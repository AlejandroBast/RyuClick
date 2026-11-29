package com.ryuclick.protocol.validation;

/** Comprobaciones comunes usadas por los paquetes al construirse. */
public final class Checks {

    private Checks() {
    }

    /** Las secuencias empiezan en 0 y solo crecen dentro de una sesión. */
    public static int sequence(String name, int value) {
        if (value < 0) {
            throw new IllegalArgumentException(name + " no puede ser negativa: " + value);
        }
        return value;
    }

    public static <T> T notNull(String name, T value) {
        if (value == null) {
            throw new IllegalArgumentException(name + " es obligatorio");
        }
        return value;
    }
}
