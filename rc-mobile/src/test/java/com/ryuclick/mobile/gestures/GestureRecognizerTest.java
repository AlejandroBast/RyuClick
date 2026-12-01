package com.ryuclick.mobile.gestures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ryuclick.protocol.enums.Button;
import com.ryuclick.protocol.enums.ButtonAction;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GestureRecognizerTest {

    /** Densidad 1: 1 px = 1 dp, para que las cuentas sean fáciles. */
    private static final float DENSITY = 1f;

    private final List<String> out = new ArrayList<>();
    private int movedX;
    private int movedY;
    private int wheel;
    private final List<GestureRecognizer.Feedback> felt = new ArrayList<>();
    private GestureRecognizer g;

    @BeforeEach
    void setUp() {
        g = new GestureRecognizer(new GestureRecognizer.Output() {
            @Override
            public void move(int dx, int dy) {
                movedX += dx;
                movedY += dy;
            }

            @Override
            public void wheel(int delta) {
                wheel += delta;
            }

            @Override
            public void button(Button button, ButtonAction action) {
                out.add(button + "_" + action);
            }

            @Override
            public void feedback(GestureRecognizer.Feedback kind) {
                felt.add(kind);
            }
        }, DENSITY);
    }

    private long count(GestureRecognizer.Feedback kind) {
        return felt.stream().filter(k -> k == kind).count();
    }

    private void tap(float x, float y, long t) {
        g.pointerDown(0, x, y, t);
        g.pointerUp(0, t + 80);
    }

    private void swipe(int id, float x, float y, float dx, float dy, long t, int steps) {
        g.pointerDown(id, x, y, t);
        for (int i = 1; i <= steps; i++) {
            g.pointerMove(id, x + dx * i / steps, y + dy * i / steps, t + i * 10L);
        }
        g.pointerUp(id, t + steps * 10L + 10);
    }

    @Test
    void toqueBreveEsClicIzquierdo() {
        tap(100, 100, 0);
        assertEquals(List.of("LEFT_DOWN", "LEFT_UP"), out);
    }

    @Test
    void deslizarMueveSinHacerClic() {
        swipe(0, 100, 100, 100, 0, 0, 10);
        assertTrue(out.isEmpty());
        // Los primeros 8 dp son de tolerancia del toque; el resto se mueve con ganancia 2,4.
        assertTrue(movedX > 200 && movedX <= 240, "movió " + movedX);
        assertEquals(0, movedY);
    }

    @Test
    void levantarYVolverAApoyarNoProduceSaltos() {
        swipe(0, 100, 100, 50, 0, 0, 5);
        int afterFirst = movedX;
        // El dedo vuelve a apoyarse muy lejos: no debe saltar.
        g.pointerDown(0, 600, 900, 1000);
        g.pointerMove(0, 600, 900, 1010);
        assertEquals(afterFirst, movedX);
        assertEquals(0, movedY);
    }

    @Test
    void dosToquesRapidosSonDosClics() {
        tap(100, 100, 0);
        tap(102, 101, 200);
        assertEquals(List.of("LEFT_DOWN", "LEFT_UP", "LEFT_DOWN", "LEFT_UP"), out);
    }

    @Test
    void dosToquesLentosSonDosClicsSueltos() {
        tap(100, 100, 0);
        tap(100, 100, 1000);
        assertEquals(List.of("LEFT_DOWN", "LEFT_UP", "LEFT_DOWN", "LEFT_UP"), out);
    }

    @Test
    void dobleToqueManteniendoEsArrastre() {
        tap(100, 100, 0);
        g.pointerDown(0, 100, 100, 200);
        assertEquals(List.of("LEFT_DOWN", "LEFT_UP", "LEFT_DOWN"), out, "el botón queda pulsado");
        for (int i = 1; i <= 10; i++) {
            g.pointerMove(0, 100 + i * 10, 100, 200 + i * 20L);
        }
        assertTrue(movedX > 0, "se mueve con el botón pulsado");
        assertEquals(List.of("LEFT_DOWN", "LEFT_UP", "LEFT_DOWN"), out, "sin clics durante el arrastre");
        g.pointerUp(0, 500);
        assertEquals("LEFT_UP", out.get(out.size() - 1), "levantar el dedo suelta el botón");
    }

    @Test
    void trasUnArrastreElSiguienteToqueNoEsArrastre() {
        tap(100, 100, 0);
        g.pointerDown(0, 100, 100, 200);
        g.pointerUp(0, 260);
        out.clear();

        swipe(0, 100, 100, 60, 0, 300, 6);

        assertTrue(out.isEmpty());
    }

    @Test
    void toqueConDosDedosEsClicDerecho() {
        g.pointerDown(0, 100, 100, 0);
        g.pointerDown(1, 160, 100, 20);
        g.pointerUp(1, 120);
        g.pointerUp(0, 130);
        assertEquals(List.of("RIGHT_DOWN", "RIGHT_UP"), out);
        assertEquals(0, movedX);
    }

    @Test
    void dosDedosEnVerticalHacenScrollSinClics() {
        g.pointerDown(0, 100, 300, 0);
        g.pointerDown(1, 160, 300, 10);
        for (int i = 1; i <= 10; i++) {
            g.pointerMove(0, 100, 300 - i * 10, 10 + i * 20L);
            g.pointerMove(1, 160, 300 - i * 10, 10 + i * 20L);
        }
        g.pointerUp(0, 400);
        g.pointerUp(1, 410);

        assertTrue(out.isEmpty(), "sin clics durante el scroll: " + out);
        assertTrue(wheel < -300, "subir los dedos baja el contenido: " + wheel);
        assertEquals(0, movedX);
    }

    @Test
    void elScrollTerminaAlLevantarAmbosDedos() {
        g.pointerDown(0, 100, 300, 0);
        g.pointerDown(1, 160, 300, 10);
        g.pointerMove(0, 100, 250, 30);
        g.pointerMove(1, 160, 250, 30);
        g.pointerUp(1, 40);
        int wheelBefore = wheel;
        // El dedo que queda no mueve el cursor ni hace scroll.
        g.pointerMove(0, 300, 100, 60);
        assertEquals(wheelBefore, wheel);
        assertEquals(0, movedX);
        g.pointerUp(0, 70);

        tap(100, 100, 1000);
        assertEquals(List.of("LEFT_DOWN", "LEFT_UP"), out, "tras el scroll vuelve a funcionar el toque");
    }

    @Test
    void precisionReduceElRecorridoSinSaltos() {
        swipe(0, 0, 0, 108, 0, 0, 12);
        int normal = movedX;
        movedX = 0;

        g.setPrecision(true);
        assertEquals(0, movedX, "activar precisión no mueve el cursor");
        swipe(0, 0, 0, 108, 0, 1000, 12);

        assertTrue(movedX < normal * 0.5 && movedX > 0, "normal " + normal + ", precisión " + movedX);
    }

    @Test
    void laSensibilidadEscalaElRecorrido() {
        swipe(0, 0, 0, 100, 0, 0, 10);
        int normal = movedX;

        movedX = 0;
        g.setSensitivity(2f);
        swipe(0, 0, 0, 100, 0, 1000, 10);
        assertEquals(normal * 2, movedX, 1);

        movedX = 0;
        g.setSensitivity(0.5f);
        swipe(0, 0, 0, 100, 0, 2000, 10);
        assertEquals(normal / 2, movedX, 1);
    }

    @Test
    void laSensibilidadNoCambiaElScrollYTieneLimites() {
        g.setSensitivity(3f);
        g.pointerDown(0, 0, 100, 0);
        g.pointerDown(1, 40, 100, 5);
        for (int i = 1; i <= 6; i++) {
            g.pointerMove(0, 0, 100 - 10 * i, 10L * i);
            g.pointerMove(1, 40, 100 - 10 * i, 10L * i);
        }
        int conSensibilidad = wheel;

        GestureRecognizerTest other = new GestureRecognizerTest();
        other.setUp();
        other.g.pointerDown(0, 0, 100, 0);
        other.g.pointerDown(1, 40, 100, 5);
        for (int i = 1; i <= 6; i++) {
            other.g.pointerMove(0, 0, 100 - 10 * i, 10L * i);
            other.g.pointerMove(1, 40, 100 - 10 * i, 10L * i);
        }
        assertEquals(other.wheel, conSensibilidad, "el scroll no depende de la sensibilidad");

        g.setSensitivity(100f);
        assertEquals(GestureRecognizer.MAX_SENSITIVITY, g.getSensitivity());
        g.setSensitivity(0f);
        assertEquals(GestureRecognizer.MIN_SENSITIVITY, g.getSensitivity());
    }

    @Test
    void deslizarDaTexturaSegunElRecorridoDelDedo() {
        swipe(0, 0, 0, 70, 0, 0, 35);
        assertEquals((70 - GestureRecognizer.SLOP_DP) / GestureRecognizer.TEXTURE_STEP_DP, count(GestureRecognizer.Feedback.TEXTURE), 1);
        assertEquals(0, count(GestureRecognizer.Feedback.CLICK), "deslizar no es clic");

        felt.clear();
        g.setSensitivity(3f);
        swipe(0, 0, 0, 70, 0, 1000, 35);
        assertEquals((70 - GestureRecognizer.SLOP_DP) / GestureRecognizer.TEXTURE_STEP_DP, count(GestureRecognizer.Feedback.TEXTURE), 1,
                "la textura sigue al dedo, no a la sensibilidad");
    }

    @Test
    void unMovimientoMinimoNoVibra() {
        swipe(0, 0, 0, 3, 0, 0, 3);
        assertEquals(0, count(GestureRecognizer.Feedback.TEXTURE));
    }

    @Test
    void losClicsSeSientenUnaVezCadaUno() {
        tap(10, 10, 0);
        assertEquals(1, count(GestureRecognizer.Feedback.CLICK));

        felt.clear();
        g.pointerDown(0, 10, 10, 2000);
        g.pointerDown(1, 40, 10, 2010);
        g.pointerUp(1, 2080);
        g.pointerUp(0, 2090);
        assertEquals(List.of(GestureRecognizer.Feedback.CLICK), felt, "clic derecho");
    }

    @Test
    void elScrollDaUnaMuescaCada120Unidades() {
        g.pointerDown(0, 0, 300, 0);
        g.pointerDown(1, 40, 300, 5);
        for (int i = 1; i <= 30; i++) {
            g.pointerMove(0, 0, 300 - 5 * i, 10L * i);
            g.pointerMove(1, 40, 300 - 5 * i, 10L * i);
        }
        long notches = count(GestureRecognizer.Feedback.NOTCH);
        assertEquals(Math.abs(wheel) / GestureRecognizer.NOTCH_UNITS, notches, 1);
        assertTrue(notches >= 3, "muescas: " + notches + ", rueda: " + wheel);
        assertEquals(0, count(GestureRecognizer.Feedback.TEXTURE), "el scroll no usa la textura del cursor");
    }

    @Test
    void modoScrollDeUnDedo() {
        g.setScrollMode(true);
        swipe(0, 100, 300, 0, -100, 0, 10);
        assertTrue(wheel < 0);
        assertEquals(0, movedY);
    }

    @Test
    void cancelarDuranteArrastreSueltaElBoton() {
        tap(100, 100, 0);
        g.pointerDown(0, 100, 100, 200);

        g.cancel();

        assertEquals("LEFT_UP", out.get(out.size() - 1));
    }

    @Test
    void laDensidadDeLaPantallaSeRespeta() {
        GestureRecognizer hd = new GestureRecognizer(new GestureRecognizer.Output() {
            @Override
            public void move(int dx, int dy) {
                movedX += dx;
            }

            @Override
            public void wheel(int delta) {
            }

            @Override
            public void button(Button button, ButtonAction action) {
            }
        }, 3f);
        hd.pointerDown(0, 0, 0, 0);
        for (int i = 1; i <= 30; i++) {
            hd.pointerMove(0, i * 10, 0, i * 10L);
        }
        // 300 px a densidad 3 = 100 dp; menos la tolerancia, por 2,4.
        assertTrue(movedX > 200 && movedX <= 240, "movió " + movedX);
    }
}
