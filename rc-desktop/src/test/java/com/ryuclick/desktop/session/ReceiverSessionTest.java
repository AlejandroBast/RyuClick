package com.ryuclick.desktop.session;

import static com.ryuclick.desktop.session.SessionState.CLOSING;
import static com.ryuclick.desktop.session.SessionState.CONNECTED;
import static com.ryuclick.desktop.session.SessionState.DISCONNECTED;
import static com.ryuclick.desktop.session.SessionState.PAIRING;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ryuclick.protocol.enums.Button;
import com.ryuclick.protocol.enums.ButtonAction;
import com.ryuclick.protocol.enums.CloseReason;
import com.ryuclick.protocol.packets.ButtonEvent;
import com.ryuclick.protocol.packets.Close;
import com.ryuclick.protocol.packets.Hello;
import com.ryuclick.protocol.packets.Move;
import com.ryuclick.protocol.packets.State;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReceiverSessionTest {

    private FakeHandler handler;
    private RecordingListener listener;
    private ReceiverSession session;

    @BeforeEach
    void setUp() {
        handler = new FakeHandler();
        listener = new RecordingListener();
        session = new ReceiverSession("PC-Salon", handler, listener, 500, 2000);
    }

    private void connect() {
        session.beginPairing();
        session.channelOpened(0);
        session.onPacket(new Hello("Pixel"), 10);
    }

    @Test
    void flujoCompletoDeVinculacion() {
        session.beginPairing();
        assertEquals(PAIRING, session.state());

        assertEquals(List.of(new Hello("PC-Salon")), session.channelOpened(0));
        assertEquals(PAIRING, session.state(), "sin HELLO del teléfono sigue vinculando");

        session.onPacket(new Hello("Pixel"), 10);
        assertEquals(CONNECTED, session.state());
        assertEquals("Pixel", session.peerName());
        assertEquals("Pixel", listener.lastPeerName);
        assertEquals(1, handler.resets.get(), "los totales empiezan de cero en cada sesión");
    }

    @Test
    void noSePuedeVincularDosVecesALaVez() {
        session.beginPairing();
        assertThrows(IllegalStateException.class, session::beginPairing);
    }

    @Test
    void antesDelHelloNoSeAceptanGestos() {
        session.beginPairing();
        session.channelOpened(0);

        session.onPacket(new Move(1, 10, 10, 0, 0), 5);

        assertTrue(handler.handled.isEmpty());
    }

    @Test
    void conectadoReenviaMoveStateYButtonAlManejador() {
        connect();
        Move move = new Move(1, 10, 10, 0, 0);
        State state = new State(2, 10, 10, 0, 0);
        ButtonEvent button = new ButtonEvent(1, Button.LEFT, ButtonAction.DOWN, 10, 10, 0);

        session.onPacket(move, 20);
        session.onPacket(state, 30);
        session.onPacket(button, 40);

        assertEquals(List.of(move, state, button), handler.handled);
    }

    @Test
    void helloRepetidoSeContestaConOtroHello() {
        connect();
        assertEquals(List.of(new Hello("PC-Salon")), session.onPacket(new Hello("Pixel"), 50));
    }

    @Test
    void enviaStateCadaMedioSegundo() {
        connect();

        assertTrue(session.tick(499).isEmpty());
        session.onPacket(new State(1, 0, 0, 0, 0), 480);
        assertEquals(List.of(new State(1, 0, 0, 0, 0)), session.tick(500));
        assertTrue(session.tick(700).isEmpty());
        session.onPacket(new State(2, 0, 0, 0, 0), 900);
        assertEquals(List.of(new State(2, 0, 0, 0, 0)), session.tick(1000));
    }

    @Test
    void sinSenalDuranteDosSegundosCierraYLiberaBotones() {
        connect();
        session.onPacket(new Move(1, 1, 1, 0, 0), 100);

        assertEquals(CONNECTED, session.state());
        session.tick(2099);
        assertEquals(CONNECTED, session.state());

        assertEquals(List.of(new Close(CloseReason.TIMEOUT)), session.tick(2100));
        assertEquals(DISCONNECTED, session.state());
        assertEquals(1, handler.releases.get());
        assertEquals(List.of(PAIRING, CONNECTED, CLOSING, DISCONNECTED), listener.states);
        assertEquals(1, listener.errors.size());
    }

    @Test
    void siElTelefonoNoSaludaATiempoSeCancela() {
        session.beginPairing();
        session.channelOpened(0);

        session.tick(2000);

        assertEquals(DISCONNECTED, session.state());
        assertTrue(listener.errors.get(0).contains("no completó"));
    }

    @Test
    void closeDelTelefonoCierraSinResponder() {
        connect();

        assertTrue(session.onPacket(new Close(CloseReason.USER), 100).isEmpty());

        assertEquals(DISCONNECTED, session.state());
        assertEquals(1, handler.releases.get());
    }

    @Test
    void desconectarDesdeElPcEnviaCloseYLiberaBotones() {
        connect();

        assertEquals(List.of(new Close(CloseReason.USER)), session.close(CloseReason.USER));

        assertEquals(DISCONNECTED, session.state());
        assertEquals(1, handler.releases.get());
        assertTrue(listener.errors.isEmpty(), "un cierre pedido por el usuario no es un error");
    }

    @Test
    void cancelarAntesDelHandshakeNoEnviaNada() {
        session.beginPairing();

        assertTrue(session.close(CloseReason.USER).isEmpty());
        assertEquals(DISCONNECTED, session.state());
    }

    @Test
    void trasDesconectarSePuedeVincularDeNuevo() {
        connect();
        session.close(CloseReason.USER);

        connect();

        assertEquals(CONNECTED, session.state());
        assertEquals(2, handler.resets.get());
    }

    @Test
    void desconectadoIgnoraPaquetesYTicks() {
        assertTrue(session.onPacket(new Move(1, 1, 1, 0, 0), 0).isEmpty());
        assertTrue(session.tick(10_000).isEmpty());
        assertTrue(handler.handled.isEmpty());
    }

    @Test
    void calculaCuantoEsperarHastaElSiguienteTick() {
        connect();
        assertEquals(490, session.millisUntilNextTick(10));
        session.tick(500);
        assertEquals(500, session.millisUntilNextTick(500));
    }
}
