package com.ryuclick.mobile.gestures;

import com.ryuclick.protocol.enums.Button;
import com.ryuclick.protocol.enums.ButtonAction;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Convierte toques en acciones de mouse (SRS §3.1). No usa clases de Android: recibe coordenadas en
 * píxeles de pantalla y el tiempo en ms, para poder probarse en la JVM.
 *
 * <ul>
 *   <li>Un dedo que se desliza mueve el cursor de forma relativa; levantar y volver a apoyar no
 *       produce saltos (RF-006, RF-007).
 *   <li>Toque breve: clic izquierdo. Dos toques rápidos: dos clics (RF-008, RF-009).
 *   <li>Doble toque manteniendo el segundo: arrastre hasta levantar el dedo (RF-012).
 *   <li>Toque breve con dos dedos: clic derecho (RF-010).
 *   <li>Dos dedos en vertical: scroll; termina al levantar ambos (RF-011).
 *   <li>Modo precisión: reduce el recorrido de los movimientos nuevos (RF-013).
 * </ul>
 *
 * <p>Los gestos son excluyentes: durante un scroll o un arrastre no se generan clics.
 */
public final class GestureRecognizer {

    /** Sensaciones táctiles que acompañan a los gestos (las convierte en vibración la interfaz). */
    public enum Feedback {
        /** Grano fino mientras el dedo mueve el cursor: uno cada {@link #TEXTURE_STEP_DP} de recorrido. */
        TEXTURE,
        /** Una muesca de rueda en el desplazamiento con dos dedos. */
        NOTCH,
        /** Clic izquierdo, derecho o inicio de arrastre. */
        CLICK
    }

    /** Destino de las acciones reconocidas. */
    public interface Output {
        void move(int dx, int dy);

        /** Rueda en unidades de Windows (120 = una muesca). Positivo sube el contenido. */
        void wheel(int delta);

        void button(Button button, ButtonAction action);

        /** Sensación táctil para el gesto; por defecto no hace nada. */
        default void feedback(Feedback kind) {
        }
    }

    /** Duración máxima de un toque (ms). Umbral inicial, a calibrar en dispositivos reales. */
    static final long TAP_MAX_MS = 220;
    /** Tiempo máximo entre el fin de un toque y el inicio del siguiente para doble toque. */
    static final long DOUBLE_TAP_MS = 300;
    /** Duración máxima del toque con dos dedos para el clic derecho. */
    static final long TWO_FINGER_TAP_MS = 300;
    /** Distancia (dp) a partir de la cual un toque pasa a ser deslizamiento. */
    static final float SLOP_DP = 8f;
    /** Píxeles de cursor por dp de dedo. */
    static final float GAIN = 2.4f;
    /** Factor del modo precisión. */
    static final float PRECISION_FACTOR = 0.35f;
    /** Límites de la sensibilidad elegida por el usuario (1 = normal). */
    public static final float MIN_SENSITIVITY = 0.25f;
    public static final float MAX_SENSITIVITY = 3f;
    /** Recorrido del dedo (dp) entre dos toques de textura: ~1 mm. */
    static final float TEXTURE_STEP_DP = 7f;
    /** Unidades de rueda de una muesca. */
    static final int NOTCH_UNITS = 120;
    /** Unidades de rueda por dp de desplazamiento de los dos dedos (~30 dp por muesca). */
    static final float WHEEL_PER_DP = 4f;

    private enum Mode { IDLE, ONE, DRAG, TWO, SCROLL, ENDING }

    private final Output out;
    private final float density;
    private final Map<Integer, float[]> pointers = new LinkedHashMap<>();

    private Mode mode = Mode.IDLE;
    private boolean precision;
    private float sensitivity = 1f;
    private boolean scrollMode;

    private long downAt;
    private float downX;
    private float downY;
    private boolean moved;
    private long lastTapUpAt = Long.MIN_VALUE / 2;

    private float twoStartY;
    private float lastCentroidY;
    private float residualX;
    private float residualY;
    private float residualWheel;
    private float textureTravelDp;
    private int notchUnits;

    /** @param density píxeles por dp de la pantalla del teléfono */
    public GestureRecognizer(Output out, float density) {
        this.out = out;
        this.density = density;
    }

    public void setPrecision(boolean enabled) {
        precision = enabled;
        residualX = residualY = 0;
    }

    public boolean isPrecision() {
        return precision;
    }

    /**
     * Multiplicador de la velocidad del cursor elegido por el usuario (1 = normal). Se combina con
     * el modo precisión y no afecta al desplazamiento con dos dedos.
     */
    public void setSensitivity(float value) {
        sensitivity = Math.max(MIN_SENSITIVITY, Math.min(MAX_SENSITIVITY, value));
    }

    public float getSensitivity() {
        return sensitivity;
    }

    /** Modo "Scroll" del botón inferior: un dedo desplaza en vez de mover el cursor. */
    public void setScrollMode(boolean enabled) {
        scrollMode = enabled;
    }

    public boolean isScrollMode() {
        return scrollMode;
    }

    public void pointerDown(int id, float x, float y, long t) {
        pointers.put(id, new float[] {x, y});
        int count = pointers.size();
        if (count == 1 && mode == Mode.IDLE) {
            downAt = t;
            downX = x;
            downY = y;
            moved = false;
            residualX = residualY = residualWheel = 0;
            textureTravelDp = 0;
            notchUnits = 0;
            if (t - lastTapUpAt <= DOUBLE_TAP_MS && !scrollMode) {
                // Segundo toque de un doble toque: se pulsa ya; si se mantiene es arrastre.
                out.button(Button.LEFT, ButtonAction.DOWN);
                out.feedback(Feedback.CLICK);
                mode = Mode.DRAG;
            } else {
                mode = Mode.ONE;
            }
        } else if (count == 2 && mode == Mode.ONE) {
            mode = Mode.TWO;
            downAt = Math.min(downAt, t);
            lastCentroidY = centroidY();
            twoStartY = lastCentroidY;
            lastTapUpAt = Long.MIN_VALUE / 2;
        } else if (count > 2 && (mode == Mode.TWO || mode == Mode.SCROLL)) {
            // Tres o más dedos: no es un gesto del MVP.
            mode = Mode.ENDING;
        }
    }

    public void pointerMove(int id, float x, float y, long t) {
        float[] p = pointers.get(id);
        if (p == null) {
            return;
        }
        float dx = x - p[0];
        float dy = y - p[1];
        p[0] = x;
        p[1] = y;

        switch (mode) {
            case ONE:
                if (!moved && distanceDp(x - downX, y - downY) > SLOP_DP) {
                    moved = true;
                }
                if (moved) {
                    if (scrollMode) {
                        scroll(dy);
                    } else {
                        moveCursor(dx, dy);
                    }
                }
                break;
            case DRAG:
                if (!moved && distanceDp(x - downX, y - downY) > SLOP_DP) {
                    moved = true;
                }
                if (moved) {
                    moveCursor(dx, dy);
                }
                break;
            case TWO:
            case SCROLL: {
                float cy = centroidY();
                if (mode == Mode.TWO && Math.abs(cy - twoStartY) / density > SLOP_DP) {
                    mode = Mode.SCROLL;
                }
                if (mode == Mode.SCROLL) {
                    scroll(cy - lastCentroidY);
                }
                lastCentroidY = cy;
                break;
            }
            default:
                break;
        }
    }

    public void pointerUp(int id, long t) {
        pointers.remove(id);
        int remaining = pointers.size();

        switch (mode) {
            case ONE:
                if (remaining == 0) {
                    if (!moved && t - downAt <= TAP_MAX_MS) {
                        out.button(Button.LEFT, ButtonAction.DOWN);
                        out.button(Button.LEFT, ButtonAction.UP);
                        out.feedback(Feedback.CLICK);
                        lastTapUpAt = t;
                    } else {
                        lastTapUpAt = Long.MIN_VALUE / 2;
                    }
                    mode = Mode.IDLE;
                }
                break;
            case DRAG:
                if (remaining == 0) {
                    out.button(Button.LEFT, ButtonAction.UP);
                    // El segundo toque cerró el doble toque: no encadena un tercero.
                    lastTapUpAt = Long.MIN_VALUE / 2;
                    mode = Mode.IDLE;
                }
                break;
            case TWO:
                if (t - downAt <= TWO_FINGER_TAP_MS) {
                    out.button(Button.RIGHT, ButtonAction.DOWN);
                    out.button(Button.RIGHT, ButtonAction.UP);
                    out.feedback(Feedback.CLICK);
                }
                mode = remaining == 0 ? Mode.IDLE : Mode.ENDING;
                break;
            case SCROLL:
            case ENDING:
                if (remaining == 0) {
                    mode = Mode.IDLE;
                } else {
                    mode = Mode.ENDING;
                }
                break;
            default:
                break;
        }
    }

    /** El sistema canceló el gesto (por ejemplo, la app pasó a segundo plano). */
    public void cancel() {
        if (mode == Mode.DRAG) {
            out.button(Button.LEFT, ButtonAction.UP);
        }
        pointers.clear();
        mode = Mode.IDLE;
        lastTapUpAt = Long.MIN_VALUE / 2;
    }

    private void moveCursor(float dxPx, float dyPx) {
        // La textura sigue al dedo, no al cursor: se siente igual con cualquier sensibilidad.
        textureTravelDp += (float) Math.hypot(dxPx, dyPx) / density;
        if (textureTravelDp >= TEXTURE_STEP_DP) {
            textureTravelDp %= TEXTURE_STEP_DP;
            out.feedback(Feedback.TEXTURE);
        }
        float factor = GAIN * sensitivity * (precision ? PRECISION_FACTOR : 1f) / density;
        residualX += dxPx * factor;
        residualY += dyPx * factor;
        int ix = (int) residualX;
        int iy = (int) residualY;
        if (ix != 0 || iy != 0) {
            residualX -= ix;
            residualY -= iy;
            out.move(ix, iy);
        }
    }

    private void scroll(float dyPx) {
        // Desplazamiento natural: subir los dedos baja el contenido (rueda negativa).
        residualWheel += dyPx / density * WHEEL_PER_DP;
        int units = (int) residualWheel;
        if (units != 0) {
            residualWheel -= units;
            out.wheel(units);
            notchUnits += units;
            if (Math.abs(notchUnits) >= NOTCH_UNITS) {
                notchUnits %= NOTCH_UNITS;
                out.feedback(Feedback.NOTCH);
            }
        }
    }

    private float centroidY() {
        float sum = 0;
        for (float[] p : pointers.values()) {
            sum += p[1];
        }
        return pointers.isEmpty() ? 0 : sum / pointers.size();
    }

    private float distanceDp(float dx, float dy) {
        return (float) Math.hypot(dx, dy) / density;
    }
}
