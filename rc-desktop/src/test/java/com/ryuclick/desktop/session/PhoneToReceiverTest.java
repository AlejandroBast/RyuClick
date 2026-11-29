package com.ryuclick.desktop.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ryuclick.protocol.client.PhoneClient;
import com.ryuclick.protocol.client.PhoneSession;
import com.ryuclick.protocol.enums.Button;
import com.ryuclick.protocol.enums.ButtonAction;
import com.ryuclick.protocol.packets.ButtonEvent;
import com.ryuclick.protocol.packets.Move;
import com.ryuclick.protocol.packets.Packet;
import com.ryuclick.protocol.security.PairingInfo;
import java.net.InetAddress;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Cliente del teléfono contra el receptor real, ambos por DTLS en localhost. */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class PhoneToReceiverTest {

    private final BlockingQueue<String> phoneEvents = new LinkedBlockingQueue<>();
    private final FakeAckingHandler handler = new FakeAckingHandler();
    private final RecordingListener receiverListener = new RecordingListener();
    private Receiver receiver;
    private PhoneClient phone;

    /** Como FakeHandler, pero confirma botones como hará el adaptador real. */
    private static final class FakeAckingHandler implements ControlEventHandler {
        final com.ryuclick.desktop.input.RecordingMouse mouse = new com.ryuclick.desktop.input.RecordingMouse();
        final com.ryuclick.desktop.input.InputApplier acks = new com.ryuclick.desktop.input.InputApplier(mouse);
        final List<Packet> handled = new java.util.concurrent.CopyOnWriteArrayList<>();
        final java.util.concurrent.atomic.AtomicInteger releases = new java.util.concurrent.atomic.AtomicInteger();

        @Override
        public void reset() {
            acks.reset();
        }

        @Override
        public List<Packet> handle(Packet packet) {
            handled.add(packet);
            return acks.handle(packet);
        }

        @Override
        public com.ryuclick.protocol.packets.State snapshot(int updateSequence) {
            return acks.snapshot(updateSequence);
        }

        @Override
        public void releaseAll() {
            releases.incrementAndGet();
            acks.releaseAll();
        }
    }

    private void start() throws Exception {
        receiver = new Receiver("PC-Prueba", handler, receiverListener);
        PairingInfo info = receiver.startPairing(InetAddress.getLoopbackAddress(), 0, Duration.ofSeconds(20));
        phone = new PhoneClient("Pixel", new PhoneSession.Listener() {
            @Override
            public void onConnected(String pcName) {
                phoneEvents.add("conectado:" + pcName);
            }

            @Override
            public void onLatency(int millis) {
                phoneEvents.add("latencia");
            }

            @Override
            public void onClosed(String message, boolean byUser) {
                phoneEvents.add("cerrado:" + message);
            }
        });
        phone.connect(info);
        assertEquals("conectado:PC-Prueba", phoneEvents.poll(10, TimeUnit.SECONDS));
        receiverListener.await(SessionState.CONNECTED, 1, 5000);
    }

    @AfterEach
    void tearDown() {
        if (phone != null) {
            phone.close();
        }
        if (receiver != null) {
            receiver.close();
        }
    }

    @Test
    void movimientoYClicLleganAlReceptorConAck() throws Exception {
        start();
        phone.session().addMotion(40, -10);
        phone.session().button(Button.LEFT, ButtonAction.DOWN);
        phone.session().button(Button.LEFT, ButtonAction.UP);

        assertEquals("latencia", phoneEvents.poll(5, TimeUnit.SECONDS), "el ACK vuelve al teléfono");
        long deadline = System.currentTimeMillis() + 3000;
        while (handler.handled.stream().noneMatch(p -> p instanceof Move) && System.currentTimeMillis() < deadline) {
            Thread.sleep(10);
        }
        Move move = (Move) handler.handled.stream().filter(p -> p instanceof Move).findFirst().orElseThrow();
        assertEquals(40, move.totalX());
        assertEquals(-10, move.totalY());
        long until = System.currentTimeMillis() + 3000;
        while (handler.mouse.count("LEFT UP") < 1 && System.currentTimeMillis() < until) {
            Thread.sleep(10);
        }
        assertEquals(40, handler.mouse.x, "el cursor se desplazó lo mismo que el dedo");
        assertEquals(-10, handler.mouse.y);
        assertEquals(1, handler.mouse.count("LEFT DOWN"), "un solo clic aunque haya reenvíos");
        assertEquals(1, handler.mouse.count("LEFT UP"));
        long downs = handler.handled.stream()
                .filter(p -> p instanceof ButtonEvent b && b.action() == ButtonAction.DOWN).count();
        assertTrue(downs >= 1);
    }

    @Test
    void desconectarDesdeElTelefonoCierraAmbosLados() throws Exception {
        start();

        phone.disconnect();

        assertEquals("cerrado:desconectado", phoneEvents.poll(5, TimeUnit.SECONDS));
        receiverListener.await(SessionState.DISCONNECTED, 1, 5000);
        assertEquals(1, handler.releases.get(), "el receptor suelta los botones");
    }

    @Test
    void desconectarDesdeElPcAvisaAlTelefono() throws Exception {
        start();

        receiver.disconnect();

        assertEquals("cerrado:el PC cerró la conexión", phoneEvents.poll(5, TimeUnit.SECONDS));
    }

    @Test
    void codigoViejoDaMensajeComprensible() throws Exception {
        receiver = new Receiver("PC-Prueba", handler, receiverListener);
        PairingInfo info = receiver.startPairing(InetAddress.getLoopbackAddress(), 0, Duration.ofSeconds(20));
        PairingInfo wrong = new PairingInfo(info.host(), info.port(), info.sessionId(), new byte[32]);
        phone = new PhoneClient("Pixel", new PhoneSession.Listener() {
            @Override
            public void onConnected(String pcName) {
                phoneEvents.add("conectado");
            }

            @Override
            public void onLatency(int millis) {
            }

            @Override
            public void onClosed(String message, boolean byUser) {
                phoneEvents.add(message);
            }
        });

        phone.connect(wrong);

        String message = phoneEvents.poll(10, TimeUnit.SECONDS);
        assertTrue(message != null && (message.contains("ya no es válido") || message.contains("no responde")), message);
    }
}
