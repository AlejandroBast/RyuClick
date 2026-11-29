package com.ryuclick.protocol.packets;

import com.ryuclick.protocol.enums.CloseReason;
import com.ryuclick.protocol.enums.MessageType;
import com.ryuclick.protocol.validation.Checks;

/** Solicitud de cierre de sesión (RF-018). El receptor libera los botones de RC al procesarla. */
public record Close(CloseReason reason) implements Packet {

    public Close {
        Checks.notNull("reason", reason);
    }

    @Override
    public MessageType type() {
        return MessageType.CLOSE;
    }
}
