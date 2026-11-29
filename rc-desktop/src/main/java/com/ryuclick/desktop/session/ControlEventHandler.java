package com.ryuclick.desktop.session;

import com.ryuclick.protocol.packets.Packet;
import com.ryuclick.protocol.packets.State;
import java.util.List;

/**
 * Aplica los eventos de control de una sesión conectada (MOVE, STATE, BUTTON) al sistema.
 * La sesión solo le entrega paquetes cuando el teléfono ya está autenticado y saludó.
 */
public interface ControlEventHandler {

    /** Prepara una sesión nueva: totales y secuencias a cero (SRS §5.2). */
    void reset();

    /**
     * Procesa MOVE, STATE o BUTTON.
     *
     * @return respuestas para el teléfono (por ejemplo ACK), nunca {@code null}
     */
    List<Packet> handle(Packet packet);

    /** Estado aplicado que el receptor envía periódicamente al teléfono. */
    State snapshot(int updateSequence);

    /** Libera los botones que RC mantiene pulsados (RF-018, RNF-007). */
    void releaseAll();
}
