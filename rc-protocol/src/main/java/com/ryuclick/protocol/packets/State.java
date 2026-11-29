package com.ryuclick.protocol.packets;

import com.ryuclick.protocol.enums.MessageType;
import com.ryuclick.protocol.validation.Checks;

/**
 * Señal periódica de estado (RF-017). Mismos campos que {@link Move}: sirve para recuperar
 * movimiento perdido y para supervisar la conexión cada 500 ms.
 */
public record State(int updateSequence, int totalX, int totalY, int totalWheel, int lastButtonSequence)
        implements Packet {

    public State {
        Checks.sequence("updateSequence", updateSequence);
        Checks.sequence("lastButtonSequence", lastButtonSequence);
    }

    @Override
    public MessageType type() {
        return MessageType.STATE;
    }
}
