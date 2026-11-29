package com.ryuclick.desktop.ui;

import java.awt.Color;
import java.awt.Font;
import javax.swing.Icon;
import javax.swing.JLabel;

/** Atajos para crear etiquetas con la tipografía y los colores de la marca. */
final class UiKit {

    private UiKit() {
    }

    static JLabel label(String text, int style, float size, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(Theme.font(style, size));
        label.setForeground(color);
        return label;
    }

    static JLabel title(String text) {
        return label(text, Font.BOLD, 15f, Theme.TEXT);
    }

    static JLabel muted(String text, float size) {
        return label(text, Font.PLAIN, size, Theme.TEXT_MUTED);
    }

    static JLabel icon(Icon icon) {
        return new JLabel(icon);
    }

    /**
     * Texto que se ajusta al ancho dado en píxeles de pantalla (JLabel con HTML mínimo). El motor HTML
     * de Swing interpreta los px de CSS como puntos (96/72), por eso se convierte el ancho.
     */
    static String wrap(String text, int widthPx) {
        String escaped = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        int cssWidth = widthPx * 72 / 96;
        return "<html><div style=\"width:" + cssWidth + "px\">" + escaped + "</div></html>";
    }
}
