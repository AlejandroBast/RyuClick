package com.ryuclick.desktop.session;

import com.ryuclick.protocol.ProtocolLimits;
import com.ryuclick.protocol.enums.CloseReason;
import com.ryuclick.protocol.packets.ButtonEvent;
import com.ryuclick.protocol.packets.Close;
import com.ryuclick.protocol.packets.Hello;
import com.ryuclick.protocol.packets.Move;
import com.ryuclick.protocol.packets.Packet;
import com.ryuclick.protocol.packets.State;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Máquina de estados de la sesión del receptor (SRS §5.4, RF-017, RF-018, RNF-007).
 *
 * <p>No hace red ni usa reloj propio: quien la usa le pasa el tiempo en milisegundos
 * (monótono) y envía los paquetes que devuelve. Así se prueba sin sockets.
 *
 * <ul>
 *   <li>Tras el handshake DTLS envía HELLO y espera el HELLO del teléfono para pasar a CONNECTED.
 *   <li>En CONNECTED reenvía MOVE, STATE y BUTTON al {@link ControlEventHandler} y envía STATE cada
 *       500 ms.
 *   <li>Si pasan 2 s sin un paquete válido, cierra por timeout y libera botones.
 *   <li>Un CLOSE de cualquiera de los extremos cierra y libera botones.
 * </ul>
 *
 * <p>No es segura para varios hilos: la usa solo el hilo de red.
 */
public final class ReceiverSession {

    private final String localName;
    private final ControlEventHandler handler;
    private final SessionListener listener;
    private final int heartbeatMs;
    private final int timeoutMs;

    // volatile: la interfaz lo lee desde otro hilo.
    private volatile SessionState state = SessionState.DISCONNECTED;
    private String peerName;
    private long lastSignalAt;
    private long nextHeartbeatAt;
    private int heartbeatSequence;

    public ReceiverSession(String localName, ControlEventHandler handler, SessionListener listener) {
        this(localName, handler, listener, ProtocolLimits.STATE_INTERVAL_MS, ProtocolLimits.SESSION_TIMEOUT_MS);
    }

    ReceiverSession(String localName, ControlEventHandler handler, SessionListener listener,
            int heartbeatMs, int timeoutMs) {
        this.localName = new Hello(localName).displayName();
        this.handler = handler;
        this.listener = listener;
        this.heartbeatMs = heartbeatMs;
        this.timeoutMs = timeoutMs;
    }

    public SessionState state() {
        return state;
    }

    /** Nombre del teléfono vinculado, o {@code null}. */
    public String peerName() {
        return peerName;
    }

    /** Se muestra un QR nuevo (RF-020). */
    public void beginPairing() {
        if (state != SessionState.DISCONNECTED) {
            throw new IllegalStateException("ya hay una sesión en curso: " + state);
        }
        peerName = null;
        setState(SessionState.PAIRING);
    }

    /** La vinculación se canceló o falló antes de abrir el canal (QR caducado, red, cancelación). */
    public void pairingFailed(String message) {
        if (state != SessionState.PAIRING) {
            return;
        }
        listener.onError(message);
        setState(SessionState.DISCONNECTED);
    }

    /** El handshake DTLS terminó: se envía HELLO y empieza a contar el plazo para recibir el del teléfono. */
    public List<Packet> channelOpened(long now) {
        if (state != SessionState.PAIRING) {
            throw new IllegalStateException("canal abierto fuera de vinculación: " + state);
        }
        handler.reset();
        heartbeatSequence = 0;
        lastSignalAt = now;
        nextHeartbeatAt = now + heartbeatMs;
        return List.of(new Hello(localName));
    }

    /** Procesa un paquete válido recibido por el canal DTLS. */
    public List<Packet> onPacket(Packet packet, long now) {
        if (!isActive()) {
            return Collections.emptyList();
        }
        lastSignalAt = now;

        if (packet instanceof Close) {
            finish();
            listener.onError("el teléfono cerró la conexión");
            setState(SessionState.DISCONNECTED);
            return Collections.emptyList();
        }
        if (packet instanceof Hello hello) {
            if (state == SessionState.PAIRING) {
                peerName = hello.displayName();
                setState(SessionState.CONNECTED);
                return Collections.emptyList();
            }
            // HELLO repetido: el nuestro pudo perderse.
            return List.of(new Hello(localName));
        }
        if (state != SessionState.CONNECTED) {
            // Sin HELLO no se aceptan gestos (RF-003).
            return Collections.emptyList();
        }
        if (packet instanceof Move || packet instanceof State || packet instanceof ButtonEvent) {
            return handler.handle(packet);
        }
        // ACK no se espera en el receptor: se ignora.
        return Collections.emptyList();
    }

    /** Se llama periódicamente: envía STATE y detecta expiración. */
    public List<Packet> tick(long now) {
        if (!isActive() || nextHeartbeatAt == 0) {
            return Collections.emptyList();
        }
        if (now - lastSignalAt >= timeoutMs) {
            boolean wasConnected = state == SessionState.CONNECTED;
            finish();
            listener.onError(wasConnected
                    ? "se perdió la conexión con el teléfono"
                    : "el teléfono no completó la vinculación");
            setState(SessionState.DISCONNECTED);
            return List.of(new Close(CloseReason.TIMEOUT));
        }
        List<Packet> out = new ArrayList<>(1);
        if (state == SessionState.CONNECTED && now >= nextHeartbeatAt) {
            out.add(handler.snapshot(++heartbeatSequence));
            nextHeartbeatAt = now + heartbeatMs;
        }
        return out;
    }

    /** Cierre pedido en el receptor (botón Desconectar o salida de la aplicación). */
    public List<Packet> close(CloseReason reason) {
        if (!isActive()) {
            return Collections.emptyList();
        }
        boolean channelOpen = nextHeartbeatAt != 0;
        finish();
        setState(SessionState.DISCONNECTED);
        return channelOpen ? List.of(new Close(reason)) : Collections.emptyList();
    }

    /** El canal DTLS falló (alerta, socket cerrado): se cierra sin poder avisar al teléfono. */
    public void connectionLost(String message) {
        if (!isActive()) {
            return;
        }
        finish();
        listener.onError(message);
        setState(SessionState.DISCONNECTED);
    }

    /** Milisegundos hasta el próximo {@link #tick}, para dormir el hilo de red lo justo. */
    public long millisUntilNextTick(long now) {
        if (nextHeartbeatAt == 0) {
            return heartbeatMs;
        }
        long untilTimeout = lastSignalAt + timeoutMs - now;
        long untilHeartbeat = state == SessionState.CONNECTED ? nextHeartbeatAt - now : untilTimeout;
        return Math.max(1, Math.min(untilTimeout, untilHeartbeat));
    }

    private void finish() {
        setState(SessionState.CLOSING);
        handler.releaseAll();
        nextHeartbeatAt = 0;
    }

    private boolean isActive() {
        return state == SessionState.PAIRING || state == SessionState.CONNECTED;
    }

    private void setState(SessionState newState) {
        if (state == newState) {
            return;
        }
        state = newState;
        listener.onStateChanged(newState, peerName);
    }
}
