package com.ryuclick.protocol.packets;

import com.ryuclick.protocol.enums.MessageType;
import com.ryuclick.protocol.validation.Checks;

/**
 * Confirmación del último evento de botón aplicado (RF-015).
 * Ante un BUTTON duplicado el receptor repite el ACK sin volver a aplicarlo.
 */
public record Ack(int lastAppliedButtonSequence) implements Packet {

    public Ack {
        Checks.sequence("lastAppliedButtonSequence", lastAppliedButtonSequence);
    }

    @Override
    public MessageType type() {
        return MessageType.ACK;
    }
}
