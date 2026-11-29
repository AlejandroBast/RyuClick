package com.ryuclick.protocol.packets;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.ryuclick.protocol.ProtocolLimits;
import com.ryuclick.protocol.enums.Button;
import com.ryuclick.protocol.enums.ButtonAction;
import org.junit.jupiter.api.Test;

class PacketValidationTest {

    @Test
    void helloExigeNombreNoVacioYDentroDelLimite() {
        assertThrows(IllegalArgumentException.class, () -> new Hello(null));
        assertThrows(IllegalArgumentException.class, () -> new Hello("   "));
        assertThrows(IllegalArgumentException.class,
                () -> new Hello("a".repeat(ProtocolLimits.MAX_NAME_BYTES + 1)));
        assertDoesNotThrow(() -> new Hello("a".repeat(ProtocolLimits.MAX_NAME_BYTES)));
    }

    @Test
    void helloCuentaBytesUtf8NoCaracteres() {
        // "ñ" ocupa 2 bytes en UTF-8
        assertThrows(IllegalArgumentException.class,
                () -> new Hello("ñ".repeat(ProtocolLimits.MAX_NAME_BYTES / 2 + 1)));
    }

    @Test
    void secuenciasNoPuedenSerNegativas() {
        assertThrows(IllegalArgumentException.class, () -> new Move(-1, 0, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new State(0, 0, 0, 0, -1));
        assertThrows(IllegalArgumentException.class, () -> new Ack(-1));
    }

    @Test
    void botonEmpiezaEnUnoYExigeCampos() {
        assertThrows(IllegalArgumentException.class,
                () -> new ButtonEvent(0, Button.LEFT, ButtonAction.DOWN, 0, 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new ButtonEvent(1, null, ButtonAction.DOWN, 0, 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new ButtonEvent(1, Button.LEFT, null, 0, 0, 0));
    }

    @Test
    void totalesPuedenSerNegativos() {
        assertDoesNotThrow(() -> new Move(0, -500, -500, -10, 0));
    }

    @Test
    void closeExigeMotivo() {
        assertThrows(IllegalArgumentException.class, () -> new Close(null));
    }
}
