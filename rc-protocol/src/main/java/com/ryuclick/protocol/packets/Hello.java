package com.ryuclick.protocol.packets;

import com.ryuclick.protocol.ProtocolLimits;
import com.ryuclick.protocol.enums.MessageType;
import java.nio.charset.StandardCharsets;

/**
 * Saludo inicial con el nombre visible del equipo (RF-003, RF-004).
 * La versión del protocolo viaja en la cabecera de todos los datagramas.
 */
public record Hello(String displayName) implements Packet {

    public Hello {
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("el nombre visible es obligatorio");
        }
        int bytes = displayName.getBytes(StandardCharsets.UTF_8).length;
        if (bytes > ProtocolLimits.MAX_NAME_BYTES) {
            throw new IllegalArgumentException(
                    "el nombre visible ocupa " + bytes + " bytes, máximo " + ProtocolLimits.MAX_NAME_BYTES);
        }
    }

    @Override
    public MessageType type() {
        return MessageType.HELLO;
    }
}
