package com.ryuclick.protocol.packets;

import com.ryuclick.protocol.enums.MessageType;
import com.ryuclick.protocol.validation.Checks;

/**
 * Actualización de movimiento con totales acumulados de la sesión (RF-006, RF-014, SRS §5.2).
 * El receptor aplica la diferencia con el último total aplicado y descarta secuencias antiguas.
 *
 * @param updateSequence  secuencia de actualización, crece con cada MOVE o STATE
 * @param totalX          desplazamiento X acumulado desde el inicio de la sesión
 * @param totalY          desplazamiento Y acumulado desde el inicio de la sesión
 * @param totalWheel      rueda acumulada desde el inicio de la sesión
 * @param lastButtonSequence último evento de botón generado antes de este movimiento
 */
public record Move(int updateSequence, int totalX, int totalY, int totalWheel, int lastButtonSequence)
        implements Packet {

    public Move {
        Checks.sequence("updateSequence", updateSequence);
        Checks.sequence("lastButtonSequence", lastButtonSequence);
    }

    @Override
    public MessageType type() {
        return MessageType.MOVE;
    }
}
