package com.ryuclick.desktop.input;

import com.ryuclick.protocol.enums.Button;
import com.ryuclick.protocol.enums.ButtonAction;
import java.util.concurrent.locks.LockSupport;

/**
 * Reparte el movimiento recibido en pasos pequeños a alta frecuencia para que el cursor se deslice
 * en vez de saltar (patrón Decorator sobre {@link MouseOutput}).
 *
 * <p>El Wi-Fi del teléfono entrega los datagramas en ráfagas (ahorro de energía, reintentos de radio):
 * aplicados tal cual, el cursor se queda quieto y luego salta. Aquí cada desplazamiento se suma a una
 * deuda que un hilo propio paga a unos 250 Hz con un decaimiento exponencial. La constante de tiempo
 * se adapta al intervalo real entre paquetes: con buena red casi no añade retardo y con ráfagas
 * reparte el salto en el hueco.
 *
 * <ul>
 *   <li>El total movido es exactamente el recibido: solo cambia el reparto en el tiempo.
 *   <li>Antes de un botón se paga la deuda entera, así el clic cae donde estaba el cursor en el
 *       teléfono (RF-016).
 *   <li>La rueda no depende de la posición y pasa directa.
 * </ul>
 */
public final class SmoothMouse implements MouseOutput, AutoCloseable {

    /** Periodo del hilo de salida. */
    static final long TICK_NANOS = 4_000_000L;
    /** Límites de la constante de tiempo del suavizado. */
    static final double MIN_TAU_MS = 6;
    static final double MAX_TAU_MS = 40;
    /** Fracción del intervalo medio entre paquetes usada como constante de tiempo. */
    static final double TAU_PER_INTERVAL = 0.8;
    /** Un hueco mayor es una pausa del dedo, no jitter de red: no cuenta para la media. */
    static final double MAX_INTERVAL_MS = 120;

    private final MouseOutput target;
    private final Object lock = new Object();
    private final Thread worker;
    private volatile boolean running = true;

    private long debtX;
    private long debtY;
    private double avgIntervalMs = 16;
    private long lastMoveAt = Long.MIN_VALUE;

    /** Crea el suavizador y arranca su hilo. */
    public static SmoothMouse start(MouseOutput target) {
        SmoothMouse mouse = new SmoothMouse(target, true);
        mouse.worker.start();
        return mouse;
    }

    /** Sin hilo: las pruebas llaman a {@link #step(double)} con el tiempo que quieran. */
    static SmoothMouse manual(MouseOutput target) {
        return new SmoothMouse(target, false);
    }

    private SmoothMouse(MouseOutput target, boolean threaded) {
        this.target = target;
        this.worker = threaded ? new Thread(this::run, "rc-smooth") : null;
        if (worker != null) {
            worker.setDaemon(true);
            worker.setPriority(Thread.MAX_PRIORITY);
        }
    }

    @Override
    public void move(int dx, int dy) {
        move(dx, dy, System.nanoTime());
    }

    void move(int dx, int dy, long nowNanos) {
        synchronized (lock) {
            if (lastMoveAt != Long.MIN_VALUE) {
                double gap = (nowNanos - lastMoveAt) / 1e6;
                if (gap >= 0 && gap <= MAX_INTERVAL_MS) {
                    avgIntervalMs += (gap - avgIntervalMs) * 0.2;
                }
            }
            lastMoveAt = nowNanos;
            debtX += dx;
            debtY += dy;
        }
    }

    @Override
    public void wheel(int delta) {
        target.wheel(delta);
    }

    @Override
    public void button(Button button, ButtonAction action) {
        synchronized (lock) {
            flush();
            target.button(button, action);
        }
    }

    /** Constante de tiempo actual del suavizado en milisegundos. */
    double tauMs() {
        synchronized (lock) {
            return Math.max(MIN_TAU_MS, Math.min(MAX_TAU_MS, avgIntervalMs * TAU_PER_INTERVAL));
        }
    }

    /** Desplazamiento aún no aplicado (para pruebas). */
    long[] debt() {
        synchronized (lock) {
            return new long[] {debtX, debtY};
        }
    }

    /** Paga la parte de la deuda que corresponde a {@code elapsedMs} milisegundos. */
    void step(double elapsedMs) {
        synchronized (lock) {
            if (debtX == 0 && debtY == 0) {
                return;
            }
            double fraction = 1 - Math.exp(-elapsedMs / tauMs());
            int sx = portion(debtX, fraction);
            int sy = portion(debtY, fraction);
            if (sx != 0 || sy != 0) {
                debtX -= sx;
                debtY -= sy;
                target.move(sx, sy);
            }
        }
    }

    private void flush() {
        if (debtX != 0 || debtY != 0) {
            target.move((int) debtX, (int) debtY);
            debtX = 0;
            debtY = 0;
        }
    }

    /** Parte entera de la deuda a pagar; al menos un píxel para que nunca quede un resto colgado. */
    private static int portion(long debt, double fraction) {
        if (debt == 0) {
            return 0;
        }
        long part = Math.round(debt * fraction);
        if (part == 0) {
            part = Long.signum(debt);
        }
        return (int) part;
    }

    private void run() {
        long last = System.nanoTime();
        while (running) {
            LockSupport.parkNanos(TICK_NANOS);
            long now = System.nanoTime();
            step((now - last) / 1e6);
            last = now;
        }
    }

    @Override
    public void close() {
        running = false;
        synchronized (lock) {
            flush();
        }
    }
}
