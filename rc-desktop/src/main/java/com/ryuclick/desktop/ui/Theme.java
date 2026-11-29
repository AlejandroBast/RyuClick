package com.ryuclick.desktop.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.Arrays;

/** Colores y tipografía de marca (SRS §6.3 y assets/theme/colors.css). */
public final class Theme {

    public static final Color PRIMARY = new Color(0xFF00AA);
    public static final Color PRIMARY_HOVER = new Color(0xFF45D4);
    public static final Color SECONDARY = new Color(0x8000FF);
    public static final Color BACKGROUND = new Color(0x0D0A12);
    public static final Color SURFACE = new Color(0x1B1523);
    public static final Color BORDER = new Color(0x30243D);
    public static final Color TEXT = new Color(0xF8F5FF);
    public static final Color TEXT_MUTED = new Color(0xA99AB8);
    public static final Color SUCCESS = new Color(0x36D399);
    /** Texto de error legible sobre fondo oscuro. */
    public static final Color ERROR = new Color(0xFF7A9C);

    /** Ancho y alto fijos de la ventana pedidos por el diseño. */
    public static final int WINDOW_WIDTH = 1024;
    public static final int WINDOW_HEIGHT = 576;

    private static final String FAMILY = pickFamily();

    private Theme() {
    }

    /** Fuente de la interfaz. Inter si está instalada; si no, Segoe UI (Windows) o la lógica Dialog. */
    public static Font font(int style, float size) {
        return new Font(FAMILY, style, 1).deriveFont(style, size);
    }

    public static Color withAlpha(Color c, int alpha) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha);
    }

    public static void antialias(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    }

    private static String pickFamily() {
        String[] available = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
        for (String wanted : new String[] {"Inter", "Segoe UI", "Arial"}) {
            if (Arrays.asList(available).contains(wanted)) {
                return wanted;
            }
        }
        return Font.DIALOG;
    }
}
