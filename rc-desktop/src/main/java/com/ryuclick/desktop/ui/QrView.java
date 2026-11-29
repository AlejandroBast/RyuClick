package com.ryuclick.desktop.ui;

import javax.accessibility.AccessibleRole;
import io.nayuki.qrcodegen.QrCode;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import javax.swing.Icon;
import javax.swing.JComponent;

/**
 * Muestra el QR real de vinculación con esquinas neón. Sin QR muestra un icono y un texto
 * (desactivado, conectado...). Los módulos van en negro sobre blanco para que cualquier cámara lo lea.
 */
final class QrView extends Widget {

    private QrCode qr;
    private String shownText;
    private Icon placeholderIcon;
    private String placeholderText;

    QrView() {
        super(AccessibleRole.ICON);
        getAccessibleContext().setAccessibleName("Código QR de conexión");
    }

    void showCode(String text) {
        if (text.equals(shownText)) {
            return;
        }
        shownText = text;
        qr = QrCode.encodeText(text, QrCode.Ecc.MEDIUM);
        placeholderIcon = null;
        placeholderText = null;
        repaint();
    }

    void showPlaceholder(String iconName, Color tint, String text) {
        if (qr == null && text.equals(placeholderText)) {
            return;
        }
        qr = null;
        shownText = null;
        placeholderIcon = Assets.icon(iconName, 40, tint);
        placeholderText = text;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        Theme.antialias(g2);
        int size = Math.min(getWidth(), getHeight());
        int inset = 10;
        int inner = size - inset * 2;

        if (qr != null) {
            g2.setColor(Color.WHITE);
            g2.fillRoundRect(inset, inset, inner, inner, 8, 8);
            int quiet = 2;
            int modules = qr.size + quiet * 2;
            double cell = (double) (inner - 8) / modules;
            double origin = inset + 4 + quiet * cell;
            g2.setColor(Color.BLACK);
            for (int y = 0; y < qr.size; y++) {
                for (int x = 0; x < qr.size; x++) {
                    if (qr.getModule(x, y)) {
                        g2.fill(new Rectangle2D.Double(origin + x * cell, origin + y * cell, cell + 0.5, cell + 0.5));
                    }
                }
            }
        } else {
            g2.setColor(Theme.withAlpha(Theme.BACKGROUND, 200));
            g2.fillRoundRect(inset, inset, inner, inner, 8, 8);
            if (placeholderIcon != null) {
                placeholderIcon.paintIcon(this, g2, (size - 40) / 2, size / 2 - 34);
            }
            if (placeholderText != null) {
                g2.setFont(Theme.font(Font.PLAIN, 12f));
                g2.setColor(Theme.TEXT_MUTED);
                int tw = g2.getFontMetrics().stringWidth(placeholderText);
                g2.drawString(placeholderText, (size - tw) / 2, size / 2 + 24);
            }
        }

        // Esquinas neón.
        g2.setColor(Theme.PRIMARY);
        g2.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int arm = 18;
        int s = 2;
        int e = size - 2;
        g2.drawPolyline(new int[] {s, s, s + arm}, new int[] {s + arm, s, s}, 3);
        g2.drawPolyline(new int[] {e - arm, e, e}, new int[] {s, s, s + arm}, 3);
        g2.drawPolyline(new int[] {s, s, s + arm}, new int[] {e - arm, e, e}, 3);
        g2.drawPolyline(new int[] {e - arm, e, e}, new int[] {e, e, e - arm}, 3);
        g2.dispose();
    }
}
