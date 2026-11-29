package com.ryuclick.protocol;

/** Versión del protocolo RC que ambos extremos comprueban en HELLO (RF-003). */
public final class ProtocolVersion {

    public static final int CURRENT = 1;

    private ProtocolVersion() {
    }

    public static boolean isCompatible(int version) {
        return version == CURRENT;
    }
}
