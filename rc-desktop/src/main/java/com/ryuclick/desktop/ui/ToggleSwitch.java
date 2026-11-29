package com.ryuclick.desktop.ui;

import javax.accessibility.AccessibleRole;
import java.awt.Cursor;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.Consumer;
import javax.swing.JComponent;

/** Interruptor tipo "Permitir conexiones". Se activa con clic o con espacio. */
final class ToggleSwitch extends Widget {

    private boolean on;
    private Consumer<Boolean> onChange = v -> { };

    ToggleSwitch(String accessibleName) {
        super(AccessibleRole.TOGGLE_BUTTON);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setFocusable(true);
        getAccessibleContext().setAccessibleName(accessibleName);
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                toggle();
            }
        });
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_SPACE || e.getKeyCode() == KeyEvent.VK_ENTER) {
                    toggle();
                }
            }
        });
    }

    void onChange(Consumer<Boolean> listener) {
        this.onChange = listener;
    }

    /** Cambia el valor sin avisar (cuando lo decide el controlador). */
    void setOn(boolean value) {
        if (on != value) {
            on = value;
            repaint();
        }
    }

    boolean isOn() {
        return on;
    }

    private void toggle() {
        on = !on;
        repaint();
        onChange.accept(on);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        Theme.antialias(g2);
        int w = getWidth();
        int h = getHeight();
        g2.setColor(on ? Theme.PRIMARY : Theme.BORDER);
        g2.fillRoundRect(0, 0, w, h, h, h);
        int knob = h - 6;
        int x = on ? w - knob - 3 : 3;
        g2.setColor(on ? Theme.TEXT : Theme.TEXT_MUTED);
        g2.fillOval(x, 3, knob, knob);
        if (isFocusOwner()) {
            g2.setColor(Theme.PRIMARY_HOVER);
            g2.drawRoundRect(0, 0, w - 1, h - 1, h, h);
        }
        g2.dispose();
    }
}
