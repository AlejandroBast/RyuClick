package com.ryuclick.desktop.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ryuclick.desktop.session.ReceiverController.Status;
import com.ryuclick.protocol.enums.Button;
import com.ryuclick.protocol.enums.ButtonAction;
import com.ryuclick.protocol.enums.CloseReason;
import com.ryuclick.protocol.packets.ButtonEvent;
import com.ryuclick.protocol.packets.Close;
import com.ryuclick.protocol.packets.Hello;
import com.ryuclick.protocol.packets.Move;
import com.ryuclick.protocol.security.DtlsPhone;
import com.ryuclick.protocol.security.PairingInfo;
import com.ryuclick.protocol.security.SecureChannel;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(value = 30, unit = TimeUnit.SECONDS)
class ReceiverControllerTest {

    private final Object lock = new Object();
    private Status last;
    private ReceiverController controller;

    private ReceiverController create(List<InetAddress> addresses, Duration ttl) {
        controller = new ReceiverController("PC-Prueba", new FakeHandler(), () -> addresses, 0, ttl, status -> {
            synchronized (lock) {
                last = status;
                lock.notifyAll();
            }
        });
        return controller;
    }

    @AfterEach
    void tearDown() {
        if (controller != null) {
            controller.close();
        }
    }

    private Status await(Predicate<Status> condition) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 8000;
        synchronized (lock) {
            while (last == null || !condition.test(last)) {
                long left = deadline - System.currentTimeMillis();
                if (left <= 0) {
                    throw new AssertionError("estado no alcanzado; último: " + last);
                }
                lock.wait(left);
            }
            return last;
        }
    }

    @Test
    void permitirConexionesMuestraQrYSeConectaUnTelefono() throws Exception {
        create(List.of(InetAddress.getLoopbackAddress()), Duration.ofSeconds(20));

        controller.setAllowConnections(true);
        Status pairing = await(s -> s.pairing() != null);
        assertEquals(SessionState.PAIRING, pairing.state());
        assertEquals("127.0.0.1", pairing.advertisedIp());

        try (DatagramSocket socket = new DatagramSocket();
                SecureChannel phone = DtlsPhone.connect(socket, pairing.pairing())) {
            phone.send(new Hello("Pixel"));
            Status connected = await(s -> s.state() == SessionState.CONNECTED);
            assertEquals("Pixel", connected.peerName());
            assertEquals("127.0.0.1", connected.peerAddress());
            assertNull(connected.pairing(), "con sesión activa el QR ya no se muestra");

            phone.send(new Move(1, 5, 5, 0, 0));
            phone.send(new ButtonEvent(1, Button.LEFT, ButtonAction.DOWN, 5, 5, 0));
            phone.send(new ButtonEvent(2, Button.LEFT, ButtonAction.UP, 5, 5, 0));
            long deadline = System.currentTimeMillis() + 3000;
            while (controller.stats().clicks() < 1 && System.currentTimeMillis() < deadline) {
                Thread.sleep(20);
            }
            assertEquals(1, controller.stats().movements());
            assertEquals(1, controller.stats().clicks());
            assertTrue(controller.stats().activeMillis(System.currentTimeMillis()) >= 0);

            phone.send(new Close(CloseReason.USER));
        }
        // Al terminar la sesión aparece un QR nuevo.
        Status renewed = await(s -> s.pairing() != null);
        assertNotEquals(pairing.pairing().sessionId(), renewed.pairing().sessionId());
    }

    @Test
    void desactivarCancelaLaVinculacion() throws Exception {
        create(List.of(InetAddress.getLoopbackAddress()), Duration.ofSeconds(20));
        controller.setAllowConnections(true);
        await(s -> s.pairing() != null);

        controller.setAllowConnections(false);

        Status off = await(s -> s.state() == SessionState.DISCONNECTED && !s.allowConnections());
        assertNull(off.pairing());
        assertNull(off.error());
    }

    @Test
    void unQrCaducadoSeRenuevaSinMostrarError() throws Exception {
        create(List.of(InetAddress.getLoopbackAddress()), Duration.ofMillis(700));
        controller.setAllowConnections(true);
        PairingInfo first = await(s -> s.pairing() != null).pairing();

        Status second = await(s -> s.pairing() != null && s.pairing().sessionId() != first.sessionId());

        assertTrue(second.allowConnections());
        assertNull(second.error());
    }

    @Test
    void sinRedLocalAvisaYApagaElInterruptor() throws Exception {
        create(List.of(), Duration.ofSeconds(20));

        controller.setAllowConnections(true);

        Status status = await(s -> s.error() != null);
        assertFalse(status.allowConnections());
        assertTrue(status.error().contains("red local"));
    }
}
