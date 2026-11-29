package com.ryuclick.desktop.input;

import com.ryuclick.protocol.enums.Button;
import com.ryuclick.protocol.enums.ButtonAction;

/**
 * Destino de las acciones de mouse ya validadas y ordenadas (patrón Adapter: la implementación real
 * es {@link SendInputMouse}; en pruebas se usa una que registra).
 */
public interface MouseOutput {

    /** Desplazamiento relativo del cursor en píxeles. */
    void move(int dx, int dy);

    /** Rueda vertical en unidades de Windows (120 = una muesca; positivo sube el contenido). */
    void wheel(int delta);

    void button(Button button, ButtonAction action);
}
