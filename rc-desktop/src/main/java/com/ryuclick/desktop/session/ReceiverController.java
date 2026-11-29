package com.ryuclick.desktop.session;

import com.ryuclick.protocol.security.PairingInfo;
import java.io.IOException;
import java.net.InetAddress;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Coordina el receptor para la ventana, sin depender de Swing.
 *
 * <ul>
 *   <li>"Permitir conexiones" activado: muestra un QR y, cuando caduca o termina una sesión, genera
 *       otro nuevo automáticamente (RF-020).
 *   <li>Desactivado: cierra la sesión o cancela la vinculación.
 *   <li>Cada cambio se publica como un {@link Status} inmutable. El consumidor lo recibe desde
 *       hilos de fondo y debe pasarlo al hilo de la interfaz.
 * </ul>
 */
public final class ReceiverController implements SessionListener, AutoCloseable {

    private static final Logger LOG = Logger.getLogger(ReceiverController.class.getName());

    /** Foto del estado para pintar la ventana. */
    public record Status(
            boolean allowConnections,
            SessionState state,
            PairingInfo pairing,
            long pairingExpiresAtMs,
            String advertisedIp,
            int port,
            String peerName,
            String peerAddress,
            String error) {
    }

    private final Receiver receiver;
    private final SessionStats stats = new SessionStats();
    private final Supplier<List<InetAddress>> lanAddresses;
    private final int preferredPort;
    private final Duration qrTtl;
    private final Consumer<Status> sink;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "rc-controller");
        t.setDaemon(true);
        return t;
    });

    private volatile boolean allow;
    private volatile InetAddress chosenAddress;
    private volatile PairingInfo pairing;
    private volatile long pairingExpiresAtMs;
    private volatile String peerName;
    private volatile String error;
    private volatile int lastPort;
    private volatile String lastAddressText;

    /**
     * @param lanAddresses  IPs candidatas, la mejor primero
     * @param preferredPort puerto UDP deseado; si está ocupado se usa uno libre
     */
    public ReceiverController(String pcName, ControlEventHandler input, Supplier<List<InetAddress>> lanAddresses,
            int preferredPort, Duration qrTtl, Consumer<Status> sink) {
        this.receiver = new Receiver(pcName, new CountingHandler(input, stats), this);
        this.lanAddresses = lanAddresses;
        this.preferredPort = preferredPort;
        this.qrTtl = qrTtl;
        this.sink = sink;
        this.lastPort = preferredPort;
    }

    public SessionStats stats() {
        return stats;
    }

    /** Interruptor "Permitir conexiones". */
    public void setAllowConnections(boolean enabled) {
        allow = enabled;
        error = null;
        if (enabled) {
            worker.execute(this::renewPairing);
        } else {
            receiver.disconnect();
            publish();
        }
    }

    /** Botón Desconectar: cierra la sesión actual. Si se permiten conexiones, aparece un QR nuevo. */
    public void disconnect() {
        receiver.disconnect();
    }

    /** IP elegida en Configuración; {@code null} para la automática. Se aplica al próximo QR. */
    public void setAdvertisedAddress(InetAddress address) {
        chosenAddress = address;
        if (allow && receiver.state() == SessionState.PAIRING) {
            receiver.disconnect();
        }
    }

    /** Publica el estado actual (por ejemplo, al abrir la ventana). */
    public void refresh() {
        worker.execute(() -> {
            lastAddressText = currentAddressText();
            publish();
        });
    }

    @Override
    public void onStateChanged(SessionState state, String peer) {
        peerName = peer;
        if (state == SessionState.CONNECTED) {
            stats.markConnected(System.currentTimeMillis());
            error = null;
        } else if (state == SessionState.DISCONNECTED) {
            stats.markDisconnected();
            pairing = null;
            if (allow) {
                worker.execute(this::renewPairing);
            }
        }
        publish();
    }

    @Override
    public void onError(String message) {
        // Con el interruptor activo, un QR caducado se renueva solo: no es un error para el usuario.
        if (!(allow && Receiver.QR_EXPIRED_MESSAGE.equals(message))) {
            error = message;
        }
        publish();
    }

    @Override
    public void close() {
        allow = false;
        worker.shutdownNow();
        receiver.close();
    }

    private void renewPairing() {
        try {
            receiver.awaitIdle(3000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        if (!allow || receiver.state() != SessionState.DISCONNECTED) {
            publish();
            return;
        }
        InetAddress address = chosenAddress;
        if (address == null) {
            List<InetAddress> candidates = lanAddresses.get();
            address = candidates.isEmpty() ? null : candidates.get(0);
        }
        lastAddressText = address == null ? null : address.getHostAddress();
        if (address == null) {
            fail("no se encontró una red local; conecta el PC al Wi-Fi o por cable");
            return;
        }
        try {
            start(address, preferredPort);
        } catch (IOException busy) {
            LOG.log(Level.INFO, "puerto preferido ocupado, se usa otro", busy);
            try {
                start(address, 0);
            } catch (IOException e) {
                fail("no se pudo abrir el puerto UDP: " + e.getMessage());
            }
        }
    }

    private void start(InetAddress address, int port) throws IOException {
        PairingInfo info = receiver.startPairing(address, port, qrTtl);
        pairingExpiresAtMs = System.currentTimeMillis() + qrTtl.toMillis();
        lastPort = info.port();
        pairing = info;
        if (!allow) {
            // Se desactivó mientras se abría el puerto.
            receiver.disconnect();
        }
        publish();
    }

    private void fail(String message) {
        allow = false;
        error = message;
        publish();
    }

    private void publish() {
        PairingInfo info = pairing;
        SessionState state = receiver.state();
        sink.accept(new Status(
                allow,
                state,
                state == SessionState.PAIRING ? info : null,
                pairingExpiresAtMs,
                info != null ? info.host() : lastAddressText,
                lastPort,
                state == SessionState.CONNECTED ? peerName : null,
                state == SessionState.CONNECTED ? receiver.peerAddress() : null,
                error));
    }

    private String currentAddressText() {
        InetAddress chosen = chosenAddress;
        if (chosen != null) {
            return chosen.getHostAddress();
        }
        List<InetAddress> candidates = lanAddresses.get();
        return candidates.isEmpty() ? null : candidates.get(0).getHostAddress();
    }
}
