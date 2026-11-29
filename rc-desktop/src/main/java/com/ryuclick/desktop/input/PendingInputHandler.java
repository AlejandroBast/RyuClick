package com.ryuclick.desktop.input;

import com.ryuclick.desktop.session.ControlEventHandler;
import com.ryuclick.protocol.packets.Ack;
import com.ryuclick.protocol.packets.ButtonEvent;
import com.ryuclick.protocol.packets.Packet;
import com.ryuclick.protocol.packets.State;
import java.util.List;

/**
 * Manejador provisional mientras no existe el adaptador SendInput: no mueve el cursor, pero
 * confirma los botones para que el teléfono no reenvíe. Se sustituirá en la fase 2.
 */
public final class PendingInputHandler implements ControlEventHandler {

    private int lastButton;

    @Override
    public void reset() {
        lastButton = 0;
    }

    @Override
    public List<Packet> handle(Packet packet) {
        if (packet instanceof ButtonEvent b) {
            lastButton = Math.max(lastButton, b.buttonSequence());
            return List.of(new Ack(lastButton));
        }
        return List.of();
    }

    @Override
    public State snapshot(int updateSequence) {
        return new State(updateSequence, 0, 0, 0, lastButton);
    }

    @Override
    public void releaseAll() {
        // Nada pulsado todavía.
    }
}
