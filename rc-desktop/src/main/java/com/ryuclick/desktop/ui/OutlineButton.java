package com.ryuclick.desktop.ui;

import javax.accessibility.AccessibleRole;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.Icon;
import javax.swing.JComponent;

/** Botón con borde magenta redondeado (por ejemplo "Copiar código"). */
final class OutlineButton extends Widget {

    private String text;
    private final Icon icon;
    private final Icon disabledIcon;
    private final Runnable onClick;
    private boolean hover;

    OutlineButton(String text, String iconName, Runnable onClick) {
        super(AccessibleRole.PUSH_BUTTON);
        this.text = text;
        this.icon = iconName == null ? null : Assets.icon(iconName, 18, Theme.PRIMARY_HOVER);
        this.disabledIcon = iconName == null ? null : Assets.icon(iconName, 18, Theme.BORDER);
        this.onClick = onClick;
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setFocusable(true);
        getAccessibleContext().setAccessibleName(text);
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (isEnabled()) {
                    OutlineButton.this.onClick.run();
                }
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
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                boolean activate = e.getKeyCode() == KeyEvent.VK_SPACE || e.getKeyCode() == KeyEvent.VK_ENTER;
                if (isEnabled() && activate) {
                    OutlineButton.this.onClick.run();
                }
            }
        });
    }

    void setText(String text) {
        this.text = text;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        Theme.antialias(g2);
        int w = getWidth();
        int h = getHeight();
        boolean enabled = isEnabled();
        if (enabled && hover) {
            g2.setColor(Theme.withAlpha(Theme.PRIMARY, 40));
            g2.fillRoundRect(0, 0, w - 1, h - 1, h, h);
        }
        g2.setColor(enabled ? Theme.PRIMARY : Theme.BORDER);
        g2.drawRoundRect(0, 0, w - 1, h - 1, h, h);
        if (isFocusOwner()) {
            g2.drawRoundRect(2, 2, w - 5, h - 5, h - 4, h - 4);
        }
        g2.setFont(Theme.font(Font.BOLD, 13f));
        int textW = g2.getFontMetrics().stringWidth(text);
        Icon shown = enabled ? icon : disabledIcon;
        int iconW = shown == null ? 0 : shown.getIconWidth() + 8;
        int x = (w - textW - iconW) / 2;
        if (shown != null) {
            shown.paintIcon(this, g2, x, (h - shown.getIconHeight()) / 2);
        }
        g2.setColor(enabled ? Theme.PRIMARY_HOVER : Theme.TEXT_MUTED);
        int baseline = (h + g2.getFontMetrics().getAscent() - g2.getFontMetrics().getDescent()) / 2;
        g2.drawString(text, x + iconW, baseline);
        g2.dispose();
    }
}
