package com.ryuclick.desktop.input;

import com.ryuclick.desktop.session.ControlEventHandler;
import com.ryuclick.protocol.enums.Button;
import com.ryuclick.protocol.enums.ButtonAction;
import com.ryuclick.protocol.packets.Ack;
import com.ryuclick.protocol.packets.ButtonEvent;
import com.ryuclick.protocol.packets.Move;
import com.ryuclick.protocol.packets.Packet;
import com.ryuclick.protocol.packets.State;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

/**
 * Aplica los eventos del teléfono al mouse en orden y sin duplicados (SRS §5.2, §5.3).
 *
 * <ul>
 *   <li><b>Movimiento acumulado (RF-014)</b>: MOVE y STATE traen totales de la sesión; se aplica la
 *       diferencia con lo ya aplicado y se descartan secuencias antiguas. Una actualización perdida se
 *       recupera con la siguiente.
 *   <li><b>Botones (RF-015)</b>: se aplican en orden de secuencia. Un duplicado no se ejecuta otra
 *       vez, solo se repite el ACK. Los que llegan adelantados esperan al que falta.
 *   <li><b>Orden botón-movimiento (RF-016)</b>: antes de cada botón se lleva el cursor a los totales
 *       que tenía en ese instante. Un MOVE que depende de un botón aún no aplicado se guarda (solo el
 *       más reciente) hasta aplicarlo.
 *   <li><b>Liberación (RF-018)</b>: solo se sueltan los botones que pulsó RC; nunca se envía un UP de un
 *       botón que RC no pulsó, para no interferir con el mouse físico.
 * </ul>
 *
 * <p>Lo usa solo el hilo de red del receptor.
 */
public final class InputApplier implements ControlEventHandler {

    /** Salto máximo por actualización: un valor mayor indica datos corruptos o maliciosos. */
    static final int MAX_STEP_PX = 4000;
    static final int MAX_WHEEL_STEP = 120 * 30;
    /** Botones adelantados que se pueden guardar mientras falta uno anterior. */
    static final int MAX_PENDING_BUTTONS = 64;

    private final MouseOutput mouse;

    private int appliedX;
    private int appliedY;
    private int appliedWheel;
    private int lastUpdateSequence = -1;
    private int lastAppliedButton;
    private final TreeMap<Integer, ButtonEvent> pendingButtons = new TreeMap<>();
    private Packet deferredMotion;
    private final Set<Button> held = EnumSet.noneOf(Button.class);

    public InputApplier(MouseOutput mouse) {
        this.mouse = mouse;
    }

    @Override
    public void reset() {
        releaseAll();
        appliedX = appliedY = appliedWheel = 0;
        lastUpdateSequence = -1;
        lastAppliedButton = 0;
        pendingButtons.clear();
        deferredMotion = null;
    }

    @Override
    public List<Packet> handle(Packet packet) {
        if (packet instanceof Move m) {
            onMotion(m, m.updateSequence(), m.lastButtonSequence());
            return Collections.emptyList();
        }
        if (packet instanceof State s) {
            onMotion(s, s.updateSequence(), s.lastButtonSequence());
            return Collections.emptyList();
        }
        if (packet instanceof ButtonEvent b) {
            onButton(b);
            return List.of(new Ack(lastAppliedButton));
        }
        return Collections.emptyList();
    }

    @Override
    public State snapshot(int updateSequence) {
        return new State(updateSequence, appliedX, appliedY, appliedWheel, lastAppliedButton);
    }

    @Override
    public void releaseAll() {
        for (Button b : held.toArray(new Button[0])) {
            mouse.button(b, ButtonAction.UP);
        }
        held.clear();
    }

    /** Botones que RC mantiene pulsados (para pruebas). */
    Set<Button> held() {
        return EnumSet.copyOf(held.isEmpty() ? EnumSet.noneOf(Button.class) : held);
    }

    private void onMotion(Packet motion, int sequence, int dependsOnButton) {
        if (sequence <= lastUpdateSequence) {
            return; // Antigua o duplicada.
        }
        lastUpdateSequence = sequence;
        if (dependsOnButton > lastAppliedButton) {
            // Se generó después de un botón que aún no llegó: esperar (se guarda solo la más reciente).
            deferredMotion = motion;
            return;
        }
        if (dependsOnButton < lastAppliedButton) {
            // Se generó antes de un botón ya aplicado: el botón llevaba totales más recientes.
            // Aplicarla haría retroceder el cursor (por ejemplo, en mitad de un arrastre).
            return;
        }
        applyTotals(motion);
    }

    private void onButton(ButtonEvent event) {
        int seq = event.buttonSequence();
        if (seq <= lastAppliedButton) {
            return; // Duplicado: no se vuelve a ejecutar.
        }
        if (seq > lastAppliedButton + MAX_PENDING_BUTTONS) {
            return; // Fuera de rango razonable: se descarta.
        }
        pendingButtons.put(seq, event);
        ButtonEvent next;
        while ((next = pendingButtons.remove(lastAppliedButton + 1)) != null) {
            moveTo(next.totalX(), next.totalY(), next.totalWheel());
            press(next.button(), next.action());
            lastAppliedButton = next.buttonSequence();
        }
        if (deferredMotion != null && dependency(deferredMotion) <= lastAppliedButton) {
            Packet motion = deferredMotion;
            deferredMotion = null;
            if (dependency(motion) == lastAppliedButton) {
                applyTotals(motion);
            }
        }
    }

    private void applyTotals(Packet motion) {
        if (motion instanceof Move m) {
            moveTo(m.totalX(), m.totalY(), m.totalWheel());
        } else if (motion instanceof State s) {
            moveTo(s.totalX(), s.totalY(), s.totalWheel());
        }
    }

    private static int dependency(Packet motion) {
        if (motion instanceof Move m) {
            return m.lastButtonSequence();
        }
        return ((State) motion).lastButtonSequence();
    }

    private void moveTo(int totalX, int totalY, int totalWheel) {
        long dx = (long) totalX - appliedX;
        long dy = (long) totalY - appliedY;
        long dWheel = (long) totalWheel - appliedWheel;
        appliedX = totalX;
        appliedY = totalY;
        appliedWheel = totalWheel;
        if (dx != 0 || dy != 0) {
            mouse.move(clamp(dx, MAX_STEP_PX), clamp(dy, MAX_STEP_PX));
        }
        if (dWheel != 0) {
            mouse.wheel(clamp(dWheel, MAX_WHEEL_STEP));
        }
    }

    private void press(Button button, ButtonAction action) {
        if (action == ButtonAction.DOWN) {
            if (held.add(button)) {
                mouse.button(button, ButtonAction.DOWN);
            }
        } else if (held.remove(button)) {
            mouse.button(button, ButtonAction.UP);
        }
    }

    private static int clamp(long value, int max) {
        return (int) Math.max(-max, Math.min(max, value));
    }
}
