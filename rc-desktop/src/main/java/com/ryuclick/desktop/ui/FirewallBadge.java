package com.ryuclick.desktop.ui;

import java.awt.BasicStroke;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Set;
import javax.accessibility.AccessibleRole;

/**
 * Aviso de la barra lateral cuando el firewall de Windows no deja entrar al teléfono: clic para
 * crear el permiso (Windows pide confirmar). Invisible mientras todo está bien.
 */
final class FirewallBadge extends Widget {

    private Set<String> blocked = Set.of();
    private boolean working;
    private boolean hover;

    FirewallBadge(Runnable onAllow) {
        super(AccessibleRole.PUSH_BUTTON);
        setVisible(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (!blocked.isEmpty() && !working) {
                    onAllow.run();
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

    /**
     * @param blocked tipos de red sin permiso (vacío oculta el aviso)
     * @param working {@code true} mientras se espera la confirmación de Windows
     */
    void show(Set<String> blocked, boolean working) {
        this.blocked = Set.copyOf(blocked);
        this.working = working;
        setVisible(!blocked.isEmpty());
        String where = blocked.contains("Public") && !blocked.contains("Private")
                ? "Tu red está marcada como pública. " : "";
        setToolTipText("<html>" + where + "El firewall de Windows no deja que el teléfono se conecte.<br>"
                + "Pulsa para permitir RyuClick (solo UDP). Windows te pedirá confirmar.</html>");
        getAccessibleContext().setAccessibleName(working
                ? "Esperando la confirmación de Windows"
                : "El firewall bloquea las conexiones del teléfono. Pulsa para permitir RyuClick");
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        if (blocked.isEmpty()) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        Theme.antialias(g2);
        int w = getWidth();
        int h = getHeight();
        int alpha = hover && !working ? 80 : 50;
        g2.setPaint(new GradientPaint(0, 0, Theme.withAlpha(Theme.ERROR, alpha), w, h,
                Theme.withAlpha(Theme.PRIMARY, alpha)));
        g2.fillRoundRect(0, 0, w - 1, h - 1, 12, 12);
        g2.setColor(Theme.ERROR);
        g2.setStroke(new BasicStroke(1.3f));
        g2.drawRoundRect(0, 0, w - 1, h - 1, 12, 12);

        g2.setFont(Theme.font(Font.BOLD, 12f));
        g2.setColor(Theme.TEXT);
        g2.drawString("Firewall bloquea", 12, 20);
        g2.setFont(Theme.font(Font.PLAIN, 12f));
        g2.setColor(working ? Theme.TEXT_MUTED : Theme.PRIMARY_HOVER);
        g2.drawString(working ? "Confirma en Windows…" : "Permitir ›", 12, 38);
        g2.dispose();
    }
}
