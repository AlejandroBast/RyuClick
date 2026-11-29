package com.ryuclick.protocol.codec;

import com.ryuclick.protocol.packets.Packet;
import com.ryuclick.protocol.validation.Checks;

/**
 * Paquete junto con el identificador de sesión que viaja en la cabecera.
 * El receptor descarta los datagramas cuyo sessionId no coincide con la sesión activa (RNF-004).
 */
public record Envelope(int sessionId, Packet packet) {

    public Envelope {
        Checks.notNull("packet", packet);
    }
}
