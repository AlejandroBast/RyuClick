package com.ryuclick.protocol;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ProtocolVersionTest {

    @Test
    void aceptaLaVersionActual() {
        assertTrue(ProtocolVersion.isCompatible(ProtocolVersion.CURRENT));
    }

    @Test
    void rechazaOtraVersion() {
        assertFalse(ProtocolVersion.isCompatible(ProtocolVersion.CURRENT + 1));
    }
}
