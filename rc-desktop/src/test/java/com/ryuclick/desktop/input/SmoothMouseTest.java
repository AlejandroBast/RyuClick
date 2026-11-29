package com.ryuclick.desktop.input;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ryuclick.protocol.enums.Button;
import com.ryuclick.protocol.enums.ButtonAction;
import org.junit.jupiter.api.Test;

class SmoothMouseTest {

    private static final long MS = 1_000_000L;

    @Test
    void repartePasosPequenosYLlegaExactoAlTotal() {
        RecordingMouse out = new RecordingMouse();
        SmoothMouse smooth = SmoothMouse.manual(out);

        smooth.move(100, -40, 0);
        assertEquals(0, out.x, "no salta al recibir");

        int maxStep = 0;
        for (int i = 0; i < 100; i++) {
            int before = out.x;
            smooth.step(4);
            maxStep = Math.max(maxStep, Math.abs(out.x - before));
        }

        assertEquals(100, out.x);
        assertEquals(-40, out.y);
        assertArrayEquals(new long[] {0, 0}, smooth.debt());
        assertTrue(maxStep < 50, "el salto se reparte en varios pasos: " + maxStep);
        assertTrue(out.count("move") > 4);
    }

    @Test
    void elBotonPagaLaDeudaAntesDeClicar() {
        RecordingMouse out = new RecordingMouse();
        SmoothMouse smooth = SmoothMouse.manual(out);

        smooth.move(30, 12, 0);
        smooth.step(4);
        smooth.button(Button.LEFT, ButtonAction.DOWN);

        assertEquals("LEFT DOWN @30,12", out.log.get(out.log.size() - 1));
        assertArrayEquals(new long[] {0, 0}, smooth.debt());
    }

    @Test
    void laRuedaPasaDirecta() {
        RecordingMouse out = new RecordingMouse();
        SmoothMouse smooth = SmoothMouse.manual(out);
        smooth.wheel(-120);
        assertEquals(-120, out.wheel);
    }

    @Test
    void laConstanteDeTiempoSeAdaptaAlRitmoDeLosPaquetes() {
        SmoothMouse fast = SmoothMouse.manual(new RecordingMouse());
        for (int i = 0; i < 40; i++) {
            fast.move(1, 0, i * 8 * MS);
        }
        SmoothMouse bursty = SmoothMouse.manual(new RecordingMouse());
        for (int i = 0; i < 40; i++) {
            bursty.move(1, 0, i * 45 * MS);
        }

        assertTrue(fast.tauMs() < 10, "red fluida: casi sin retardo, tau=" + fast.tauMs());
        assertTrue(bursty.tauMs() > 30, "red a ráfagas: reparte más, tau=" + bursty.tauMs());
        assertTrue(bursty.tauMs() <= SmoothMouse.MAX_TAU_MS);
    }

    @Test
    void unaPausaDelDedoNoCuentaComoRedLenta() {
        SmoothMouse smooth = SmoothMouse.manual(new RecordingMouse());
        smooth.move(1, 0, 0);
        smooth.move(1, 0, 10 * MS);
        double before = smooth.tauMs();
        smooth.move(1, 0, 3000 * MS);
        assertEquals(before, smooth.tauMs(), 1e-9);
    }

    @Test
    void conHiloRealTerminaEnElDestino() throws InterruptedException {
        RecordingMouse out = new RecordingMouse();
        try (SmoothMouse smooth = SmoothMouse.start(out)) {
            smooth.move(200, 50);
            long deadline = System.currentTimeMillis() + 2000;
            while ((out.x != 200 || out.y != 50) && System.currentTimeMillis() < deadline) {
                Thread.sleep(5);
            }
        }
        assertEquals(200, out.x);
        assertEquals(50, out.y);
    }
}
