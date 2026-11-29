package com.ryuclick.protocol.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PhoneSessionTest {

    private final List<String> events = new ArrayList<>();
    private final List<Integer> latencies = new ArrayList<>();
    private PhoneSession session;

    @BeforeEach
    void setUp() {
        session = new PhoneSession("Pixel", new PhoneSession.Listener() {
            @Override
            public void onConnected(String pcName) {
                events.add("conectado:" + pcName);
            }

            @Override
            public void onLatency(int millis) {
                latencies.add(millis);
            }

            @Override
            public void onClosed(String message, boolean byUser) {
                events.add("cerrado:" + byUser + ":" + message);
            }
        });
    }

    private void connect() {
        assertEquals(List.of(new Hello("Pixel")), session.channelOpened(0));
        session.onPacket(new Hello("NICO-PC"), 5);
    }

    private static <T extends Packet> List<T> only(List<Packet> packets, Class<T> type) {
        List<T> out = new ArrayList<>();
        for (Packet p : packets) {
            if (type.isInstance(p)) {
                out.add(type.cast(p));
            }
        }
        return out;
    }

    @Test
    void conectaAlRecibirElHelloDelPc() {
        connect();
        assertTrue(session.isConnected());
        assertEquals(List.of("conectado:NICO-PC"), events);
    }

    @Test
    void sinSesionNoSeEmitenGestos() {
        session.addMotion(10, 10);
        session.button(Button.LEFT, ButtonAction.DOWN);
        session.channelOpened(0);
        session.addMotion(10, 10);

        assertTrue(session.tick(10).isEmpty());
        assertArrayEquals(new int[] {0, 0, 0}, session.totals());
    }

    @Test
    void elMovimientoSeAcumulaYSeEnviaComoTotales() {
        connect();
        session.addMotion(12, 0);
        assertEquals(List.of(new Move(1, 12, 0, 0, 0)), only(session.tick(10), Move.class));

        session.addMotion(18, -4);
        session.addMotion(0, -1);
        // Antes de 1/120 s no se envía otro MOVE.
        assertTrue(only(session.tick(15), Move.class).isEmpty());
        assertEquals(List.of(new Move(2, 30, -5, 0, 0)), only(session.tick(18), Move.class));

        // Sin cambios no hay MOVE.
        assertTrue(only(session.tick(60), Move.class).isEmpty());
    }

    @Test
    void laRuedaViajaEnLosTotales() {
        connect();
        session.addWheel(-120);
        assertEquals(List.of(new Move(1, 0, 0, -120, 0)), only(session.tick(10), Move.class));
    }

    @Test
    void elBotonLlevaLosTotalesDelInstanteYSeReenviaHastaElAck() {
        connect();
        session.addMotion(30, 5);
        session.button(Button.LEFT, ButtonAction.DOWN);
        session.addMotion(10, 0);

        List<Packet> first = session.tick(10);
        ButtonEvent down = only(first, ButtonEvent.class).get(0);
        assertEquals(new ButtonEvent(1, Button.LEFT, ButtonAction.DOWN, 30, 5, 0), down);
        assertEquals(1, only(first, Move.class).get(0).lastButtonSequence());
        assertTrue(first.indexOf(down) < first.indexOf(only(first, Move.class).get(0)), "botón antes que MOVE");

        assertTrue(only(session.tick(50), ButtonEvent.class).isEmpty(), "aún no toca reenviar");
        assertEquals(List.of(down), only(session.tick(110), ButtonEvent.class), "reenvío sin ACK");

        session.onPacket(new Ack(1), 130);
        assertTrue(only(session.tick(300), ButtonEvent.class).isEmpty());
        assertEquals(List.of(20), latencies);
    }

    @Test
    void unStateDelPcTambienConfirmaBotonesSiSePierdeElAck() {
        connect();
        session.button(Button.LEFT, ButtonAction.DOWN);
        session.button(Button.LEFT, ButtonAction.UP);
        session.tick(10);

        session.onPacket(new State(3, 0, 0, 0, 2), 40);

        assertTrue(only(session.tick(200), ButtonEvent.class).isEmpty());
    }

    @Test
    void ackParcialSoloConfirmaHastaEsaSecuencia() {
        connect();
        session.button(Button.LEFT, ButtonAction.DOWN);
        session.button(Button.LEFT, ButtonAction.UP);
        session.tick(10);

        session.onPacket(new Ack(1), 20);

        List<ButtonEvent> resent = only(session.tick(120), ButtonEvent.class);
        assertEquals(1, resent.size());
        assertEquals(2, resent.get(0).buttonSequence());
    }

    @Test
    void enviaStateCadaMedioSegundo() {
        connect();
        assertTrue(only(session.tick(499), State.class).isEmpty());
        session.onPacket(new State(1, 0, 0, 0, 0), 450);
        assertEquals(1, only(session.tick(500), State.class).size());
        session.onPacket(new State(2, 0, 0, 0, 0), 900);
        assertEquals(1, only(session.tick(1000), State.class).size());
    }

    @Test
    void sinNoticiasDelPcEnDosSegundosSeCierra() {
        connect();
        session.onPacket(new State(1, 0, 0, 0, 0), 100);

        assertTrue(only(session.tick(2099), Close.class).isEmpty());
        assertEquals(List.of(new Close(CloseReason.TIMEOUT)), session.tick(2100));
        assertFalse(session.isConnected());
        assertTrue(events.get(events.size() - 1).startsWith("cerrado:false:se perdió"));
    }

    @Test
    void siElPcNoSaludaSeAvisaDeRedOFirewall() {
        session.channelOpened(0);
        session.tick(2000);
        assertTrue(events.get(0).contains("firewall"));
    }

    @Test
    void closeDelPcAvisaSinResponder() {
        connect();
        session.onPacket(new Close(CloseReason.USER), 50);
        assertFalse(session.isConnected());
        assertEquals("cerrado:false:el PC cerró la conexión", events.get(1));
        assertTrue(session.tick(100).isEmpty());
    }

    @Test
    void desconectarDesdeElTelefonoEnviaClose() {
        connect();
        assertEquals(List.of(new Close(CloseReason.USER)), session.close());
        assertEquals("cerrado:true:desconectado", events.get(1));
        assertTrue(session.close().isEmpty(), "cerrar dos veces no envía nada");
    }

    @Test
    void unaSesionNuevaEmpiezaConTotalesACero() {
        connect();
        session.addMotion(50, 50);
        session.close();

        connect();

        assertArrayEquals(new int[] {0, 0, 0}, session.totals());
        session.addMotion(1, 1);
        assertEquals(List.of(new Move(1, 1, 1, 0, 0)), only(session.tick(10), Move.class));
    }
}
