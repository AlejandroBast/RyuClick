package com.ryuclick.protocol.client;

import com.ryuclick.protocol.ProtocolLimits;
import com.ryuclick.protocol.enums.Button;
import com.ryuclick.protocol.enums.ButtonAction;
import com.ryuclick.protocol.enums.CloseReason;
import com.ryuclick.protocol.packets.Ack;
import com.ryuclick.protocol.packets.ButtonEvent;
import com.ryuclick.protocol.packets.Close;
import com.ryuclick.protocol.packets.Hello;
import com.ryuclick.protocol.packets.Move;
import com.ryuclick.protocol.packets.Packet;
import com.ryuclick.protocol.packets.State;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;

/**
 * Lado teléfono de la sesión (RF-006 a RF-017). No hace red ni lee el reloj: el cliente le pasa el
 * tiempo en milisegundos y envía los paquetes que devuelve.
 *
 * <ul>
 *   <li>Los gestos suman a totales acumulados de la sesión; MOVE lleva los totales, como máximo a
 *       120 Hz, y así una actualización perdida se recupera con la siguiente (RF-014).
 *   <li>Cada cambio de botón lleva una secuencia propia y los totales del instante (RF-016); se reenvía
 *       cada 100 ms hasta recibir ACK o un STATE que lo confirme (RF-015).
 *   <li>STATE cada 500 ms; 2 s sin noticias del PC cierra la sesión (RF-017, RNF-007).
 *   <li>Sin sesión conectada no se emite nada (CU-04).
 * </ul>
 *
 * <p>Los métodos de entrada ({@link #addMotion}, {@link #button}...) se llaman desde el hilo de la
 * interfaz y el resto desde el hilo de red: todo está sincronizado.
 */
public final class PhoneSession {

    /** Avisos para la interfaz. Se llaman desde el hilo de red. */
    public interface Listener {
        void onConnected(String pcName);

        /** Latencia de ida y vuelta medida con el último ACK. */
        void onLatency(int millis);

        /**
         * @param message motivo comprensible
         * @param byUser  {@code true} si lo pidió el usuario en el teléfono
         */
        void onClosed(String message, boolean byUser);
    }

    static final int MOVE_INTERVAL_MS = 1000 / ProtocolLimits.MAX_MOVE_RATE_HZ;
    static final int RETRANSMIT_MS = 100;
    /** Espera máxima del hilo de red sin movimiento pendiente. */
    static final int IDLE_WAIT_MS = 6;
    static final int BUTTON_DEADLINE_MS = ProtocolLimits.SESSION_TIMEOUT_MS;

    private enum Phase { WAITING_HELLO, CONNECTED, CLOSED }

    private static final class Pending {
        final ButtonEvent event;
        long firstSentAt = -1;
        long lastSentAt = -1;

        Pending(ButtonEvent event) {
            this.event = event;
        }
    }

    private final String phoneName;
    private final Listener listener;

    private Phase phase = Phase.CLOSED;
    private long lastSignalAt;
    private long nextStateAt;
    private long lastMoveAt = Long.MIN_VALUE / 2;

    private int totalX;
    private int totalY;
    private int totalWheel;
    private int sentX;
    private int sentY;
    private int sentWheel;
    private int updateSequence;
    private int buttonSequence;
    private final Deque<Pending> pending = new ArrayDeque<>();

    public PhoneSession(String phoneName, Listener listener) {
        this.phoneName = new Hello(phoneName).displayName();
        this.listener = listener;
    }

    public synchronized boolean isConnected() {
        return phase == Phase.CONNECTED;
    }

    /** Canal abierto, conectado o esperando el HELLO del PC. */
    public synchronized boolean isOpen() {
        return phase != Phase.CLOSED;
    }

    /** Totales acumulados (para pruebas y diagnóstico). */
    public synchronized int[] totals() {
        return new int[] {totalX, totalY, totalWheel};
    }

    /** Canal DTLS abierto: se saluda y se espera el HELLO del PC. Los totales empiezan en cero. */
    public synchronized List<Packet> channelOpened(long now) {
        phase = Phase.WAITING_HELLO;
        totalX = totalY = totalWheel = 0;
        sentX = sentY = sentWheel = 0;
        updateSequence = 0;
        buttonSequence = 0;
        pending.clear();
        lastSignalAt = now;
        nextStateAt = now + ProtocolLimits.STATE_INTERVAL_MS;
        return List.of(new Hello(phoneName));
    }

    // ---- Entrada desde los gestos (hilo de la interfaz) ----

    /** Desplazamiento relativo del cursor en píxeles lógicos. */
    public synchronized void addMotion(int dx, int dy) {
        if (phase == Phase.CONNECTED) {
            totalX += dx;
            totalY += dy;
        }
    }

    /** Rueda en unidades de Windows (120 = una muesca); positivo sube el contenido. */
    public synchronized void addWheel(int delta) {
        if (phase == Phase.CONNECTED) {
            totalWheel += delta;
        }
    }

    public synchronized void button(Button button, ButtonAction action) {
        if (phase == Phase.CONNECTED) {
            pending.addLast(new Pending(
                    new ButtonEvent(++buttonSequence, button, action, totalX, totalY, totalWheel)));
        }
    }

    // ---- Red (hilo de red) ----

    public synchronized List<Packet> onPacket(Packet packet, long now) {
        if (phase == Phase.CLOSED) {
            return Collections.emptyList();
        }
        lastSignalAt = now;
        if (packet instanceof Hello hello) {
            if (phase == Phase.WAITING_HELLO) {
                phase = Phase.CONNECTED;
                listener.onConnected(hello.displayName());
            }
        } else if (packet instanceof Ack ack) {
            confirm(ack.lastAppliedButtonSequence(), now, true);
        } else if (packet instanceof State state) {
            confirm(state.lastButtonSequence(), now, false);
        } else if (packet instanceof Close close) {
            phase = Phase.CLOSED;
            pending.clear();
            listener.onClosed(closeMessage(close.reason()), false);
        }
        return Collections.emptyList();
    }

    public synchronized List<Packet> tick(long now) {
        if (phase == Phase.CLOSED) {
            return Collections.emptyList();
        }
        if (now - lastSignalAt >= ProtocolLimits.SESSION_TIMEOUT_MS) {
            return fail(phase == Phase.CONNECTED
                    ? "se perdió la conexión con el PC"
                    : "el PC no respondió; comprueba la red y el firewall", CloseReason.TIMEOUT);
        }
        Pending oldest = pending.peekFirst();
        if (oldest != null && oldest.firstSentAt >= 0 && now - oldest.firstSentAt >= BUTTON_DEADLINE_MS) {
            return fail("el PC no confirmó un clic", CloseReason.TIMEOUT);
        }
        if (phase != Phase.CONNECTED) {
            return Collections.emptyList();
        }

        List<Packet> out = new ArrayList<>(2);
        // Botones primero: llevan sus propios totales y el receptor los ordena con el movimiento.
        for (Pending p : pending) {
            if (p.lastSentAt < 0 || now - p.lastSentAt >= RETRANSMIT_MS) {
                if (p.firstSentAt < 0) {
                    p.firstSentAt = now;
                }
                p.lastSentAt = now;
                out.add(p.event);
            }
        }
        boolean moved = totalX != sentX || totalY != sentY || totalWheel != sentWheel;
        if (moved && now - lastMoveAt >= MOVE_INTERVAL_MS) {
            out.add(new Move(++updateSequence, totalX, totalY, totalWheel, buttonSequence));
            sentX = totalX;
            sentY = totalY;
            sentWheel = totalWheel;
            lastMoveAt = now;
        }
        if (now >= nextStateAt) {
            out.add(new State(++updateSequence, totalX, totalY, totalWheel, buttonSequence));
            nextStateAt = now + ProtocolLimits.STATE_INTERVAL_MS;
        }
        return out;
    }

    /** Desconectar pulsado en el teléfono. */
    public synchronized List<Packet> close() {
        if (phase == Phase.CLOSED) {
            return Collections.emptyList();
        }
        phase = Phase.CLOSED;
        pending.clear();
        listener.onClosed("desconectado", true);
        return List.of(new Close(CloseReason.USER));
    }

    /** El canal falló antes o durante la sesión. */
    public synchronized void connectionLost(String message) {
        if (phase != Phase.CLOSED) {
            phase = Phase.CLOSED;
            pending.clear();
            listener.onClosed(message, false);
        }
    }

    /** Milisegundos que el hilo de red puede esperar sin perder ningún envío. */
    public synchronized int millisUntilNextTick(long now) {
        if (phase != Phase.CONNECTED) {
            return 50;
        }
        if (!pending.isEmpty()) {
            return 4;
        }
        boolean moved = totalX != sentX || totalY != sentY || totalWheel != sentWheel;
        if (moved) {
            return (int) Math.max(1, Math.min(MOVE_INTERVAL_MS, lastMoveAt + MOVE_INTERVAL_MS - now));
        }
        // El hilo de red solo se entera de un gesto nuevo al despertar: esperar poco para que el
        // primer movimiento salga enseguida.
        return (int) Math.max(1, Math.min(IDLE_WAIT_MS, nextStateAt - now));
    }

    private void confirm(int applied, long now, boolean fromAck) {
        Iterator<Pending> it = pending.iterator();
        while (it.hasNext()) {
            Pending p = it.next();
            if (p.event.buttonSequence() > applied) {
                break;
            }
            if (fromAck && p.event.buttonSequence() == applied && p.lastSentAt >= 0) {
                listener.onLatency((int) Math.max(0, now - p.lastSentAt));
            }
            it.remove();
        }
    }

    private List<Packet> fail(String message, CloseReason reason) {
        phase = Phase.CLOSED;
        pending.clear();
        listener.onClosed(message, false);
        return List.of(new Close(reason));
    }

    private static String closeMessage(CloseReason reason) {
        switch (reason) {
            case USER:
                return "el PC cerró la conexión";
            case TIMEOUT:
                return "el PC dejó de recibir señal del teléfono";
            default:
                return "el PC cerró la conexión por un error";
        }
    }
}
