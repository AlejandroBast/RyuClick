package com.ryuclick.desktop.ui;

import javax.accessibility.AccessibleRole;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.Icon;
import javax.swing.JComponent;

/** Recuadro de estadística: icono, valor grande y etiqueta. */
final class StatTile extends Widget {

    private final Icon icon;
    private final String caption;
    private String value = "0";

    StatTile(String iconName, String caption) {
        super(AccessibleRole.LABEL);
        this.icon = Assets.icon(iconName, 26, Theme.PRIMARY_HOVER);
        this.caption = caption;
        getAccessibleContext().setAccessibleName(caption + ": " + value);
    }

    void setValue(String value) {
        if (!value.equals(this.value)) {
            this.value = value;
            getAccessibleContext().setAccessibleName(caption + ": " + value);
            repaint();
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        Theme.antialias(g2);
        int w = getWidth();
        g2.setColor(Theme.withAlpha(Theme.BACKGROUND, 170));
        g2.fillRoundRect(0, 0, w - 1, getHeight() - 1, 14, 14);
        g2.setColor(Theme.BORDER);
        g2.drawRoundRect(0, 0, w - 1, getHeight() - 1, 14, 14);
        icon.paintIcon(this, g2, (w - icon.getIconWidth()) / 2, 12);
        g2.setFont(Theme.font(Font.BOLD, 20f));
        g2.setColor(Theme.TEXT);
        g2.drawString(value, (w - g2.getFontMetrics().stringWidth(value)) / 2, 66);
        g2.setFont(Theme.font(Font.PLAIN, 12f));
        g2.setColor(Theme.TEXT_MUTED);
        g2.drawString(caption, (w - g2.getFontMetrics().stringWidth(caption)) / 2, 88);
        g2.dispose();
    }
}
