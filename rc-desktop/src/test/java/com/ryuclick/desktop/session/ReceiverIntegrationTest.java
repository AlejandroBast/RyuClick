package com.ryuclick.desktop.session;

import static com.ryuclick.desktop.session.SessionState.CONNECTED;
import static com.ryuclick.desktop.session.SessionState.DISCONNECTED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ryuclick.protocol.enums.CloseReason;
import com.ryuclick.protocol.packets.Close;
import com.ryuclick.protocol.packets.Hello;
import com.ryuclick.protocol.packets.Move;
import com.ryuclick.protocol.packets.Packet;
import com.ryuclick.protocol.packets.State;
import com.ryuclick.protocol.security.DtlsPhone;
import com.ryuclick.protocol.security.PairingInfo;
import com.ryuclick.protocol.security.SecureChannel;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Receptor real con un teléfono simulado por DTLS en localhost. */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class ReceiverIntegrationTest {

    private FakeHandler handler;
    private RecordingListener listener;
    private Receiver receiver;

    @BeforeEach
    void setUp() {
        handler = new FakeHandler();
        listener = new RecordingListener();
        receiver = new Receiver("PC-Prueba", handler, listener);
    }

    @AfterEach
    void tearDown() {
        receiver.close();
    }

    private PairingInfo pair(Duration ttl) throws IOException {
        return receiver.startPairing(InetAddress.getLoopbackAddress(), 0, ttl);
    }

    /** Lee hasta encontrar un paquete del tipo pedido, ignorando los STATE periódicos. */
    private static <T extends Packet> T receiveType(SecureChannel phone, Class<T> type) throws Exception {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            Packet p = phone.receive(500);
            if (type.isInstance(p)) {
                return type.cast(p);
            }
        }
        throw new AssertionError("no llegó " + type.getSimpleName());
    }

    @Test
    void vinculaRecibeGestosYEnviaEstadoPeriodico() throws Exception {
        PairingInfo info = pair(Duration.ofSeconds(20));

        try (DatagramSocket socket = new DatagramSocket();
                SecureChannel phone = DtlsPhone.connect(socket, info)) {
            assertEquals(new Hello("PC-Prueba"), receiveType(phone, Hello.class));
            phone.send(new Hello("Pixel"));
            listener.await(CONNECTED, 1, 5000);
            assertEquals("Pixel", listener.lastPeerName);

            phone.send(new Move(1, 15, -4, 0, 0));
            State heartbeat = receiveType(phone, State.class);
            assertTrue(heartbeat.updateSequence() >= 1);
            assertTrue(handler.handled.contains(new Move(1, 15, -4, 0, 0)));

            phone.send(new Close(CloseReason.USER));
            listener.await(DISCONNECTED, 1, 5000);
        }
        assertEquals(1, handler.releases.get());
    }

    @Test
    void siElTelefonoDejaDeResponderSeLiberanLosBotonesTrasDosSegundos() throws Exception {
        PairingInfo info = pair(Duration.ofSeconds(20));

        try (DatagramSocket socket = new DatagramSocket();
                SecureChannel phone = DtlsPhone.connect(socket, info)) {
            receiveType(phone, Hello.class);
            phone.send(new Hello("Pixel"));
            listener.await(CONNECTED, 1, 5000);
            long silentSince = System.nanoTime();

            // El teléfono se calla (corte de Wi-Fi).
            listener.await(DISCONNECTED, 1, 5000);
            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - silentSince);

            assertTrue(elapsedMs >= 1800 && elapsedMs <= 3000, "cerró a los " + elapsedMs + " ms");
            assertEquals(1, handler.releases.get());
            assertEquals(new Close(CloseReason.TIMEOUT), receiveType(phone, Close.class));
        }
    }

    @Test
    void desconectarDesdeElPcAvisaAlTelefono() throws Exception {
        PairingInfo info = pair(Duration.ofSeconds(20));

        try (DatagramSocket socket = new DatagramSocket();
                SecureChannel phone = DtlsPhone.connect(socket, info)) {
            receiveType(phone, Hello.class);
            phone.send(new Hello("Pixel"));
            listener.await(CONNECTED, 1, 5000);

            receiver.disconnect();

            assertEquals(new Close(CloseReason.USER), receiveType(phone, Close.class));
            listener.await(DISCONNECTED, 1, 5000);
        }
    }

    @Test
    void cancelarLaVinculacionLiberaElPuertoYPermiteUnQrNuevo() throws Exception {
        PairingInfo first = pair(Duration.ofSeconds(20));

        receiver.disconnect();
        receiver.awaitIdle(5000);
        assertEquals(DISCONNECTED, receiver.state());
        assertTrue(listener.errors.isEmpty(), "cancelar no es un error");

        PairingInfo second = pair(Duration.ofSeconds(20));
        assertTrue(first.sessionId() != second.sessionId() || !first.equals(second), "QR nuevo");

        // El QR viejo ya no sirve.
        try (DatagramSocket socket = new DatagramSocket()) {
            PairingInfo stale = new PairingInfo(first.host(), second.port(), first.sessionId(), first.key());
            assertThrows(IOException.class, () -> DtlsPhone.connect(socket, stale));
        }
        // El nuevo sí.
        try (DatagramSocket socket = new DatagramSocket();
                SecureChannel phone = DtlsPhone.connect(socket, second)) {
            assertInstanceOf(Hello.class, receiveType(phone, Hello.class));
        }
    }

    @Test
    void qrCaducadoAvisaYVuelveADesconectado() throws Exception {
        pair(Duration.ofMillis(600));

        listener.await(DISCONNECTED, 1, 5000);

        assertTrue(listener.errors.get(0).contains("caducó"), listener.errors.toString());
    }
}
