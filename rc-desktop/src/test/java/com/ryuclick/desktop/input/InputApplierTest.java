package com.ryuclick.desktop.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ryuclick.protocol.enums.Button;
import com.ryuclick.protocol.enums.ButtonAction;
import com.ryuclick.protocol.packets.Ack;
import com.ryuclick.protocol.packets.ButtonEvent;
import com.ryuclick.protocol.packets.Move;
import com.ryuclick.protocol.packets.State;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InputApplierTest {

    private RecordingMouse mouse;
    private InputApplier applier;

    @BeforeEach
    void setUp() {
        mouse = new RecordingMouse();
        applier = new InputApplier(mouse);
        applier.reset();
    }

    private static ButtonEvent button(int seq, ButtonAction action, int x, int y) {
        return new ButtonEvent(seq, Button.LEFT, action, x, y, 0);
    }

    @Test
    void aplicaDiferenciasDeTotalesAcumulados() {
        applier.handle(new Move(1, 12, 0, 0, 0));
        applier.handle(new Move(2, 30, -4, 0, 0));

        assertEquals(List.of("move 12,0", "move 18,-4"), mouse.log, "SRS §5.2: de 12 a 30 aplica +18");
    }

    /** PA-03: omitir una actualización y entregar después otra antigua. */
    @Test
    void recuperaElTotalYDescartaLaActualizacionAntigua() {
        applier.handle(new Move(1, 10, 10, 0, 0));
        // La 2 (20,20) se pierde; llega la 3 con el total y después la 2 con retraso.
        applier.handle(new Move(3, 30, 30, 0, 0));
        applier.handle(new Move(2, 20, 20, 0, 0));

        assertEquals(30, mouse.x);
        assertEquals(30, mouse.y);
        assertEquals(List.of("move 10,10", "move 20,20"), mouse.log);
    }

    @Test
    void elStatePeriodicoTambienRecuperaMovimiento() {
        applier.handle(new Move(1, 5, 0, 0, 0));
        applier.handle(new State(4, 50, 7, 0, 0));
        assertEquals(50, mouse.x);
        assertEquals(7, mouse.y);
    }

    /** PA-04: 10 clics, se pierde un ACK y el teléfono reenvía: exactamente 10 clics. */
    @Test
    void diezClicsConAckPerdidoSonExactamenteDiez() {
        int seq = 0;
        for (int i = 0; i < 10; i++) {
            ButtonEvent down = button(++seq, ButtonAction.DOWN, 0, 0);
            ButtonEvent up = button(++seq, ButtonAction.UP, 0, 0);
            assertEquals(List.of(new Ack(down.buttonSequence())), applier.handle(down));
            assertEquals(List.of(new Ack(up.buttonSequence())), applier.handle(up));
            if (i == 4) {
                // El ACK del UP se perdió: el teléfono reenvía DOWN y UP.
                assertEquals(List.of(new Ack(seq)), applier.handle(down), "el duplicado repite el ACK");
                assertEquals(List.of(new Ack(seq)), applier.handle(up));
            }
        }
        assertEquals(10, mouse.count("LEFT DOWN"));
        assertEquals(10, mouse.count("LEFT UP"));
    }

    @Test
    void losBotonesAdelantadosEsperanAlQueFalta() {
        assertEquals(List.of(new Ack(0)), applier.handle(button(2, ButtonAction.UP, 0, 0)));
        assertEquals(0, mouse.count("LEFT"));

        assertEquals(List.of(new Ack(2)), applier.handle(button(1, ButtonAction.DOWN, 0, 0)));

        assertEquals(List.of("LEFT DOWN @0,0", "LEFT UP @0,0"), mouse.log);
    }

    /** PA-05: el DOWN de un arrastre llega tarde; el elemento debe tomarse en el punto previsto. */
    @Test
    void downRetrasadoTomaElElementoEnElPuntoPrevisto() {
        applier.handle(new Move(1, 100, 100, 0, 0)); // cursor sobre el archivo
        // El teléfono pulsa en (100,100) y arrastra; el DOWN se retrasa.
        ButtonEvent down = button(1, ButtonAction.DOWN, 100, 100);
        applier.handle(new Move(2, 150, 100, 0, 1)); // ya depende del DOWN: debe esperar
        applier.handle(new Move(3, 200, 120, 0, 1)); // sustituye a la anterior
        assertEquals(100, mouse.x, "sin el DOWN no se mueve");

        applier.handle(down);

        assertEquals(List.of("move 100,100", "LEFT DOWN @100,100", "move 100,20"), mouse.log);
        assertEquals(200, mouse.x);
        assertEquals(120, mouse.y);
    }

    @Test
    void unStateViejoNoHaceRetrocederElCursorTrasUnBoton() {
        applier.handle(new Move(1, 10, 10, 0, 0));
        applier.handle(button(1, ButtonAction.DOWN, 40, 40));
        // STATE generado antes del botón que llega tarde, con un total anterior.
        applier.handle(new State(2, 20, 20, 0, 0));

        assertEquals(40, mouse.x);
        assertEquals(40, mouse.y);
    }

    @Test
    void elBotonLlevaElCursorASuPuntoAntesDePulsar() {
        applier.handle(new Move(1, 10, 0, 0, 0));
        applier.handle(button(1, ButtonAction.DOWN, 25, 5));

        assertEquals("LEFT DOWN @25,5", mouse.log.get(mouse.log.size() - 1));
    }

    @Test
    void liberarSoloSueltaLosBotonesDeRc() {
        applier.handle(new ButtonEvent(1, Button.LEFT, ButtonAction.DOWN, 0, 0, 0));
        applier.handle(new ButtonEvent(2, Button.RIGHT, ButtonAction.DOWN, 0, 0, 0));
        applier.handle(new ButtonEvent(3, Button.RIGHT, ButtonAction.UP, 0, 0, 0));
        mouse.log.clear();

        applier.releaseAll();
        applier.releaseAll();

        assertEquals(List.of("LEFT UP @0,0"), mouse.log, "solo LEFT seguía pulsado, y una sola vez");
    }

    @Test
    void nuncaEnviaUpDeUnBotonQueRcNoPulso() {
        applier.handle(new ButtonEvent(1, Button.RIGHT, ButtonAction.UP, 0, 0, 0));
        assertEquals(0, mouse.count("RIGHT"));
    }

    @Test
    void laRuedaUsaDiferenciasDeTotales() {
        applier.handle(new Move(1, 0, 0, -120, 0));
        applier.handle(new Move(2, 0, 0, -360, 0));
        assertEquals(-360, mouse.wheel);
        assertEquals(List.of("wheel -120", "wheel -240"), mouse.log);
    }

    @Test
    void saltosAbsurdosSeLimitan() {
        applier.handle(new Move(1, Integer.MAX_VALUE, Integer.MIN_VALUE, 0, 0));
        assertEquals(InputApplier.MAX_STEP_PX, mouse.x);
        assertEquals(-InputApplier.MAX_STEP_PX, mouse.y);
    }

    @Test
    void botonesMuyAdelantadosSeDescartan() {
        applier.handle(button(InputApplier.MAX_PENDING_BUTTONS + 5, ButtonAction.DOWN, 0, 0));
        for (int i = 1; i < InputApplier.MAX_PENDING_BUTTONS + 5; i++) {
            applier.handle(new ButtonEvent(i, Button.RIGHT, i % 2 == 1 ? ButtonAction.DOWN : ButtonAction.UP, 0, 0, 0));
        }
        assertEquals(0, mouse.count("LEFT"), "el que estaba fuera de rango no se aplicó");
    }

    @Test
    void sesionNuevaEmpiezaDeCeroYSueltaLoPendiente() {
        applier.handle(new Move(1, 50, 50, 0, 0));
        applier.handle(button(1, ButtonAction.DOWN, 50, 50));
        mouse.log.clear();

        applier.reset();
        applier.handle(new Move(1, 5, 0, 0, 0));

        assertEquals(List.of("LEFT UP @50,50", "move 5,0"), mouse.log);
        assertEquals(new State(9, 5, 0, 0, 0), applier.snapshot(9));
    }

    @Test
    void snapshotInformaLoAplicado() {
        applier.handle(new Move(1, 7, 8, 120, 0));
        applier.handle(new ButtonEvent(1, Button.LEFT, ButtonAction.DOWN, 7, 8, 120));
        applier.handle(new ButtonEvent(2, Button.LEFT, ButtonAction.UP, 7, 8, 120));
        assertEquals(new State(3, 7, 8, 120, 2), applier.snapshot(3));
        assertTrue(applier.held().isEmpty());
    }
}
