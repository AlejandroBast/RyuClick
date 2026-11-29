package com.ryuclick.desktop.ui;

import javax.accessibility.AccessibleRole;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.Icon;
import javax.swing.JComponent;

/** Elemento de la barra lateral. El seleccionado se pinta con el degradado de marca. */
final class NavButton extends Widget {

    private final String text;
    private final Icon activeIcon;
    private final Icon idleIcon;
    private final Runnable onClick;
    private boolean selected;
    private boolean hover;

    NavButton(String text, String iconName, Runnable onClick) {
        super(AccessibleRole.PAGE_TAB);
        this.text = text;
        this.activeIcon = Assets.icon(iconName, 22, Theme.TEXT);
        this.idleIcon = Assets.icon(iconName, 22, Theme.TEXT_MUTED);
        this.onClick = onClick;
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setFocusable(false);
        getAccessibleContext().setAccessibleName(text);
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                NavButton.this.onClick.run();
            }

            @Override
            public void mouseEntered(MouseEvent e) {
                hover = true;
                repaint();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hover = false;
                repaint();
            }
        });
    }

    void setSelected(boolean selected) {
        this.selected = selected;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        Theme.antialias(g2);
        int w = getWidth();
        int h = getHeight();
        if (selected) {
            g2.setPaint(new GradientPaint(0, 0, Theme.PRIMARY, w, h, Theme.withAlpha(Theme.PRIMARY, 200)));
            g2.fillRoundRect(0, 0, w, h, 12, 12);
        } else if (hover) {
            g2.setColor(Theme.withAlpha(Theme.SURFACE, 230));
            g2.fillRoundRect(0, 0, w, h, 12, 12);
        }
        Icon icon = selected || hover ? activeIcon : idleIcon;
        icon.paintIcon(this, g2, 14, (h - icon.getIconHeight()) / 2);
        g2.setFont(Theme.font(selected ? Font.BOLD : Font.PLAIN, 14f));
        g2.setColor(selected || hover ? Theme.TEXT : Theme.withAlpha(Theme.TEXT, 210));
        int baseline = (h + g2.getFontMetrics().getAscent() - g2.getFontMetrics().getDescent()) / 2;
        g2.drawString(text, 48, baseline);
        g2.dispose();
    }
}
