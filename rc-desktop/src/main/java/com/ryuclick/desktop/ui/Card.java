package com.ryuclick.desktop.ui;

import java.awt.BasicStroke;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.JPanel;

/** Tarjeta translúcida con borde. Las destacadas llevan borde magenta con brillo neón. */
class Card extends JPanel {

    private static final int RADIUS = 16;
    private final boolean highlighted;

    Card(boolean highlighted) {
        super(null);
        this.highlighted = highlighted;
        setOpaque(false);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        Theme.antialias(g2);
        int w = getWidth();
        int h = getHeight();
        RoundRectangle2D shape = new RoundRectangle2D.Double(3, 3, w - 6, h - 6, RADIUS, RADIUS);
        if (highlighted) {
            for (int i = 4; i >= 1; i--) {
                g2.setColor(Theme.withAlpha(Theme.PRIMARY, 18 + (4 - i) * 10));
                g2.setStroke(new BasicStroke(i * 2f));
                g2.draw(shape);
            }
        }
        g2.setColor(Theme.withAlpha(Theme.SURFACE, highlighted ? 235 : 215));
        g2.fill(shape);
        g2.setStroke(new BasicStroke(highlighted ? 1.6f : 1f));
        g2.setColor(highlighted ? Theme.PRIMARY : Theme.BORDER);
        g2.draw(shape);
        g2.dispose();
        super.paintComponent(g);
    }
}
