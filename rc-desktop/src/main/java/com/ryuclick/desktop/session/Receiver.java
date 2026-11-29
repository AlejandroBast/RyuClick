package com.ryuclick.desktop.session;

import com.ryuclick.protocol.enums.CloseReason;
import com.ryuclick.protocol.packets.Packet;
import com.ryuclick.protocol.security.DtlsReceiver;
import com.ryuclick.protocol.security.PairingInfo;
import com.ryuclick.protocol.security.PairingKey;
import com.ryuclick.protocol.security.SecureChannel;
import com.ryuclick.protocol.validation.ProtocolException;
import java.io.Closeable;
import java.io.IOException;
import java.net.BindException;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Receptor Windows: abre el puerto, genera el QR, acepta un teléfono por DTLS y mantiene la sesión
 * en un hilo de red propio (RF-001, RF-003, RF-005, RF-017, RF-018, RF-020).
 *
 * <p>Todos los accesos a {@link ReceiverSession} y al canal se hacen desde ese hilo. La interfaz
 * solo llama a {@link #startPairing} y {@link #disconnect}, y recibe avisos por {@link SessionListener}.
 */
public final class Receiver implements Closeable {

    private static final Logger LOG = Logger.getLogger(Receiver.class.getName());

    /** Espera máxima de cada lectura, para atender {@link #disconnect} con rapidez. */
    private static final int POLL_MS = 100;

    /** Mensaje de error cuando el QR caduca sin que nadie se vincule. */
    public static final String QR_EXPIRED_MESSAGE = "el código QR caducó; genera uno nuevo";

    private final ReceiverSession session;
    private final SecureRandom random = new SecureRandom();
    private final AtomicReference<CloseReason> pendingClose = new AtomicReference<>();

    private Thread worker;
    private DatagramSocket socket;
    private volatile String peerAddress;

    public Receiver(String pcName, ControlEventHandler handler, SessionListener listener) {
        this.session = new ReceiverSession(pcName, handler, listener);
    }

    /**
     * Empieza una vinculación nueva con un QR nuevo.
     *
     * @param advertised IP de la LAN que se pone en el QR
     * @param port       puerto UDP; 0 elige uno libre
     * @param keyTtl     duración de la clave del QR
     * @return datos para el QR
     * @throws IOException si el puerto está ocupado o no se puede abrir
     */
    public synchronized PairingInfo startPairing(InetAddress advertised, int port, Duration keyTtl)
            throws IOException {
        if (worker != null && worker.isAlive()) {
            throw new IllegalStateException("ya hay una vinculación o sesión en curso");
        }
        DatagramSocket newSocket;
        try {
            newSocket = new DatagramSocket(new InetSocketAddress(port));
        } catch (BindException e) {
            throw new IOException("el puerto " + port + " está en uso por otra aplicación", e);
        }
        PairingKey key = PairingKey.generate(keyTtl);
        int sessionId = random.nextInt();
        byte[] keyBytes = key.bytesIfUsable();
        PairingInfo info = new PairingInfo(
                advertised.getHostAddress(), newSocket.getLocalPort(), sessionId, keyBytes);
        Arrays.fill(keyBytes, (byte) 0);

        socket = newSocket;
        pendingClose.set(null);
        session.beginPairing();
        worker = new Thread(() -> run(newSocket, key, sessionId, (int) keyTtl.toMillis()), "rc-receiver");
        worker.setDaemon(true);
        worker.start();
        return info;
    }

    /** Cierra la sesión o cancela la vinculación. Vuelve enseguida; el aviso llega por el listener. */
    public synchronized void disconnect() {
        pendingClose.compareAndSet(null, CloseReason.USER);
        DatagramSocket current = socket;
        if (current != null && session.state() == SessionState.PAIRING && !current.isConnected()) {
            // Desbloquea la espera del handshake.
            current.close();
        }
    }

    /** Espera a que termine el hilo de red (para pruebas y para salir de la aplicación). */
    public void awaitIdle(long timeoutMs) throws InterruptedException {
        Thread current;
        synchronized (this) {
            current = worker;
        }
        if (current != null) {
            current.join(timeoutMs);
        }
    }

    public SessionState state() {
        return session.state();
    }

    /** IP del teléfono con canal abierto, o {@code null}. */
    public String peerAddress() {
        return peerAddress;
    }

    private static String hostOf(SecureChannel channel) {
        return channel.peer() instanceof InetSocketAddress a ? a.getAddress().getHostAddress() : String.valueOf(channel.peer());
    }

    @Override
    public void close() {
        disconnect();
        try {
            awaitIdle(3000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void run(DatagramSocket sock, PairingKey key, int sessionId, int timeoutMs) {
        SecureChannel channel = null;
        try {
            try {
                channel = DtlsReceiver.accept(sock, key, sessionId, timeoutMs);
            } catch (SocketTimeoutException e) {
                session.pairingFailed(QR_EXPIRED_MESSAGE);
                return;
            } catch (SocketException e) {
                if (pendingClose.get() != null) {
                    session.close(CloseReason.USER);
                } else {
                    session.pairingFailed("error de red durante la vinculación: " + e.getMessage());
                }
                return;
            }
            if (pendingClose.get() != null) {
                session.close(CloseReason.USER);
                return;
            }
            peerAddress = hostOf(channel);
            send(channel, session.channelOpened(now()));
            loop(channel);
        } catch (IOException e) {
            LOG.log(Level.FINE, "canal DTLS cerrado", e);
            session.pairingFailed("error de red durante la vinculación");
            session.connectionLost("se perdió la conexión con el teléfono");
        } finally {
            peerAddress = null;
            key.consume();
            if (channel != null) {
                try {
                    channel.close();
                } catch (IOException ignored) {
                    // El otro extremo ya no está.
                }
            }
            sock.close();
            synchronized (this) {
                if (socket == sock) {
                    socket = null;
                }
            }
        }
    }

    private void loop(SecureChannel channel) throws IOException {
        while (session.state() == SessionState.PAIRING || session.state() == SessionState.CONNECTED) {
            CloseReason reason = pendingClose.getAndSet(null);
            if (reason != null) {
                send(channel, session.close(reason));
                return;
            }
            int wait = (int) Math.min(POLL_MS, session.millisUntilNextTick(now()));
            try {
                Packet packet = channel.receive(wait);
                if (packet != null) {
                    send(channel, session.onPacket(packet, now()));
                }
            } catch (ProtocolException e) {
                // Datagrama inválido: se descarta sin contar como señal (SRS §5.5).
                LOG.fine("datagrama descartado: " + e.getMessage());
            }
            send(channel, session.tick(now()));
        }
    }

    private static void send(SecureChannel channel, List<Packet> packets) throws IOException {
        for (Packet packet : packets) {
            channel.send(packet);
        }
    }

    private static long now() {
        return System.nanoTime() / 1_000_000L;
    }
}
