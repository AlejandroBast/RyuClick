package com.ryuclick.desktop.ui;

import com.ryuclick.protocol.update.ReleaseInfo;
import java.awt.BasicStroke;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.Consumer;
import javax.accessibility.AccessibleRole;

/**
 * Aviso de versión nueva en la barra lateral: clic para abrir la descarga y "×" para posponerla.
 * Invisible mientras no haya actualización.
 */
final class UpdateBadge extends Widget {

    private static final int CLOSE_SIZE = 22;

    private ReleaseInfo release;
    private boolean hover;

    UpdateBadge(Consumer<ReleaseInfo> onOpen, Consumer<ReleaseInfo> onDismiss) {
        super(AccessibleRole.PUSH_BUTTON);
        setVisible(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (release == null) {
                    return;
                }
                ReleaseInfo r = release;
                if (e.getX() >= getWidth() - CLOSE_SIZE - 4 && e.getY() <= CLOSE_SIZE + 4) {
                    show(null);
                    onDismiss.accept(r);
                } else {
                    onOpen.accept(r);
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
    }

    /** Muestra la versión nueva, o se oculta con {@code null}. */
    void show(ReleaseInfo release) {
        this.release = release;
        setVisible(release != null);
        if (release != null) {
            setToolTipText("Abrir la descarga de " + release.title());
            getAccessibleContext().setAccessibleName(
                    "Nueva versión " + release.version() + " disponible. Pulsa para abrir la descarga");
        }
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        if (release == null) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        Theme.antialias(g2);
        int w = getWidth();
        int h = getHeight();
        g2.setPaint(new GradientPaint(0, 0, Theme.withAlpha(Theme.PRIMARY, hover ? 90 : 60), w, h,
                Theme.withAlpha(Theme.SECONDARY, hover ? 90 : 60)));
        g2.fillRoundRect(0, 0, w - 1, h - 1, 12, 12);
        g2.setColor(Theme.PRIMARY);
        g2.setStroke(new BasicStroke(1.3f));
        g2.drawRoundRect(0, 0, w - 1, h - 1, 12, 12);

        g2.setFont(Theme.font(Font.BOLD, 12f));
        g2.setColor(Theme.TEXT);
        g2.drawString("Nueva versión " + release.version(), 12, 20);
        g2.setFont(Theme.font(Font.PLAIN, 12f));
        g2.setColor(Theme.PRIMARY_HOVER);
        g2.drawString("Descargar ›", 12, 38);

        int cx = w - 14;
        int cy = 13;
        g2.setColor(Theme.TEXT_MUTED);
        g2.drawLine(cx - 4, cy - 4, cx + 4, cy + 4);
        g2.drawLine(cx + 4, cy - 4, cx - 4, cy + 4);
        g2.dispose();
    }
}
