package com.ryuclick.protocol.packets;

import com.ryuclick.protocol.enums.Button;
import com.ryuclick.protocol.enums.ButtonAction;
import com.ryuclick.protocol.enums.MessageType;
import com.ryuclick.protocol.validation.Checks;

/**
 * Cambio de botón con los totales de movimiento en ese instante (RF-008 a RF-012, RF-015, RF-016).
 * El receptor aplica primero el movimiento hasta esos totales y después el botón. Requiere ACK.
 *
 * @param buttonSequence secuencia de evento de botón, empieza en 1 e independiente del movimiento
 */
public record ButtonEvent(
        int buttonSequence, Button button, ButtonAction action, int totalX, int totalY, int totalWheel)
        implements Packet {

    public ButtonEvent {
        Checks.sequence("buttonSequence", buttonSequence);
        if (buttonSequence == 0) {
            throw new IllegalArgumentException("buttonSequence empieza en 1, 0 significa ningún evento");
        }
        Checks.notNull("button", button);
        Checks.notNull("action", action);
    }

    @Override
    public MessageType type() {
        return MessageType.BUTTON;
    }
}
