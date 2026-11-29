package com.ryuclick.protocol.client;

import com.ryuclick.protocol.packets.Packet;
import com.ryuclick.protocol.security.DtlsPhone;
import com.ryuclick.protocol.security.PairingInfo;
import com.ryuclick.protocol.security.SecureChannel;
import com.ryuclick.protocol.validation.ProtocolException;
import java.io.Closeable;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.NoRouteToHostException;
import java.net.PortUnreachableException;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bouncycastle.tls.TlsFatalAlertReceived;
import org.bouncycastle.tls.TlsTimeoutException;

/**
 * Cliente de red del teléfono: vincula por DTLS con los datos del QR y mantiene la sesión en el
 * hilo {@code rc-phone}. La interfaz alimenta {@link #session()} con los gestos.
 *
 * <p>Sin dependencias de Android, para poder probarlo contra el receptor real en el PC.
 */
public final class PhoneClient implements Closeable {

    private final PhoneSession session;
    private final PhoneSession.Listener listener;
    private final AtomicBoolean closeRequested = new AtomicBoolean();
    private Thread worker;

    public PhoneClient(String phoneName, PhoneSession.Listener listener) {
        this.listener = listener;
        this.session = new PhoneSession(phoneName, listener);
    }

    /** Sesión para entregar gestos (addMotion, button...). */
    public PhoneSession session() {
        return session;
    }

    /** Conecta en segundo plano. El resultado llega por el listener (onConnected u onClosed). */
    public synchronized void connect(PairingInfo info) {
        if (worker != null && worker.isAlive()) {
            throw new IllegalStateException("ya hay una conexión en curso");
        }
        closeRequested.set(false);
        worker = new Thread(() -> run(info), "rc-phone");
        worker.setDaemon(true);
        worker.start();
    }

    /** Desconectar: envía CLOSE al PC y termina. Vuelve enseguida. */
    public void disconnect() {
        closeRequested.set(true);
    }

    public void awaitIdle(long timeoutMs) throws InterruptedException {
        Thread current;
        synchronized (this) {
            current = worker;
        }
        if (current != null) {
            current.join(timeoutMs);
        }
    }

    @Override
    public void close() {
        disconnect();
        try {
            awaitIdle(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void run(PairingInfo info) {
        try (DatagramSocket socket = new DatagramSocket()) {
            SecureChannel channel;
            try {
                channel = DtlsPhone.connect(socket, info);
            } catch (IOException e) {
                if (!closeRequested.get()) {
                    listener.onClosed(describeHandshakeFailure(e), false);
                }
                return;
            }
            try (SecureChannel open = channel) {
                if (closeRequested.get()) {
                    send(open, session.channelOpened(now()));
                    send(open, session.close());
                    return;
                }
                send(open, session.channelOpened(now()));
                loop(open);
            } catch (IOException e) {
                session.connectionLost("se perdió la conexión con el PC");
            }
        } catch (IOException e) {
            listener.onClosed("no se pudo abrir la conexión de red: " + e.getMessage(), false);
        }
    }

    private void loop(SecureChannel channel) throws IOException {
        while (session.isOpen()) {
            if (closeRequested.get()) {
                send(channel, session.close());
                return;
            }
            try {
                Packet packet = channel.receive(session.millisUntilNextTick(now()));
                if (packet != null) {
                    send(channel, session.onPacket(packet, now()));
                }
            } catch (ProtocolException ignored) {
                // Datagrama inválido: se descarta.
            }
            send(channel, session.tick(now()));
        }
    }

    /** Traduce el fallo del handshake a un mensaje que el usuario entienda (RF-019). */
    static String describeHandshakeFailure(IOException e) {
        if (e instanceof TlsFatalAlertReceived) {
            return "el código ya no es válido (caducó o ya se usó); genera uno nuevo en el PC";
        }
        if (e instanceof TlsTimeoutException || e instanceof java.net.SocketTimeoutException) {
            return "el PC no responde; comprueba que esté en la misma red y que el firewall permita RyuClick";
        }
        if (e instanceof NoRouteToHostException || e instanceof PortUnreachableException) {
            return "no se llega al PC; comprueba la red Wi-Fi y que RyuClick esté abierto en el PC";
        }
        return "no se pudo conectar con el PC: " + e.getMessage();
    }

    private static void send(SecureChannel channel, List<Packet> packets) throws IOException {
        for (Packet p : packets) {
            channel.send(p);
        }
    }

    private static long now() {
        return System.nanoTime() / 1_000_000L;
    }
}
