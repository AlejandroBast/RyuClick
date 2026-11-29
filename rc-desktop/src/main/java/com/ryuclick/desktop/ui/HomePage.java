package com.ryuclick.desktop.ui;

import javax.accessibility.AccessibleRole;
import com.ryuclick.desktop.session.ReceiverController.Status;
import com.ryuclick.desktop.session.SessionState;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.datatransfer.StringSelection;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.function.Consumer;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.Timer;

/**
 * Página Inicio del receptor (diseño del usuario, escalado a 1024x576): estado con el interruptor
 * "Permitir conexiones", datos del equipo, QR real, conexión actual y estadísticas.
 */
final class HomePage extends JPanel {

    private static final NumberFormat NUMBERS = NumberFormat.getIntegerInstance(Locale.forLanguageTag("es-ES"));

    private final JLabel statusTitle = UiKit.label("", Font.BOLD, 20f, Theme.TEXT);
    private final JLabel statusSubtitle = UiKit.muted("", 13f);
    private final ToggleSwitch allowSwitch = new ToggleSwitch("Permitir conexiones");

    private final JLabel serverState = UiKit.muted("", 13f);
    private final StatusDot serverDot = new StatusDot();
    private final JLabel ipLabel = UiKit.label("", Font.PLAIN, 14f, Theme.TEXT);
    private final JLabel portLabel = UiKit.label("", Font.PLAIN, 14f, Theme.TEXT);

    private final QrView qrView = new QrView();
    private final JLabel qrHint = UiKit.label("", Font.PLAIN, 13f, Theme.TEXT);
    private final JLabel qrExpiry = UiKit.muted("", 12f);
    private final OutlineButton copyButton;

    private final JPanel connectionRow = new RowPanel();
    private final JLabel peerName = UiKit.label("", Font.BOLD, 14f, Theme.TEXT);
    private final JLabel peerIp = UiKit.muted("", 12f);
    private final JLabel noConnection = UiKit.muted("Ningún teléfono conectado", 13f);

    private final StatTile moves = new StatTile("cursor", "Movimientos");
    private final StatTile clicks = new StatTile("mouse", "Clicks");
    private final StatTile active = new StatTile("clock", "Tiempo activo");

    private Status status;
    private final Timer copiedReset;

    HomePage(String pcName, Consumer<Boolean> onAllowChanged, Runnable onDisconnect) {
        super(null);
        setOpaque(false);

        // Tarjeta de estado.
        Card statusCard = new Card(false);
        statusCard.setBounds(12, 10, 797, 72);
        statusCard.add(at(UiKit.icon(Assets.icon("monitor", 40, Theme.PRIMARY_HOVER)), 22, 16, 40, 40));
        statusCard.add(at(statusTitle, 80, 12, 480, 28));
        statusCard.add(at(statusSubtitle, 80, 38, 500, 20));
        allowSwitch.onChange(onAllowChanged);
        statusCard.add(at(allowSwitch, 590, 24, 48, 26));
        statusCard.add(at(UiKit.label("Permitir conexiones", Font.PLAIN, 14f, Theme.TEXT), 650, 24, 140, 26));
        add(statusCard);

        // Mi dispositivo.
        Card device = new Card(true);
        device.setBounds(12, 96, 440, 192);
        device.add(at(UiKit.title("Mi dispositivo"), 20, 14, 200, 22));
        device.add(at(UiKit.icon(Assets.icon("monitor", 64, Theme.PRIMARY_HOVER)), 82, 50, 64, 64));
        JLabel name = UiKit.label(pcName, Font.BOLD, 18f, Theme.TEXT);
        name.setHorizontalAlignment(JLabel.CENTER);
        device.add(at(name, 14, 116, 200, 26));
        device.add(at(serverDot, 44, 150, 10, 10));
        device.add(at(serverState, 60, 145, 150, 20));
        device.add(at(new Divider(), 224, 56, 1, 112));
        device.add(at(UiKit.icon(Assets.icon("wifi", 22, Theme.PRIMARY_HOVER)), 246, 58, 22, 22));
        device.add(at(ipLabel, 280, 58, 150, 22));
        device.add(at(UiKit.icon(Assets.icon("port", 22, Theme.PRIMARY_HOVER)), 246, 96, 22, 22));
        device.add(at(portLabel, 280, 96, 150, 22));
        device.add(at(UiKit.icon(Assets.icon("shield", 22, Theme.PRIMARY_HOVER)), 246, 134, 22, 22));
        device.add(at(UiKit.label("Seguridad: DTLS", Font.PLAIN, 14f, Theme.TEXT), 280, 134, 150, 22));
        add(device);

        // Código QR.
        Card qrCard = new Card(false);
        qrCard.setBounds(466, 96, 343, 192);
        qrCard.add(at(UiKit.title("Código QR de conexión"), 20, 14, 300, 22));
        qrCard.add(at(qrView, 16, 42, 138, 138));
        qrHint.setVerticalAlignment(JLabel.TOP);
        qrCard.add(at(qrHint, 168, 48, 160, 64));
        qrCard.add(at(qrExpiry, 168, 112, 160, 18));
        copyButton = new OutlineButton("Copiar código", "copy", this::copyCode);
        qrCard.add(at(copyButton, 168, 138, 158, 34));
        add(qrCard);

        // Conexiones actuales.
        Card connections = new Card(false);
        connections.setBounds(12, 300, 426, 168);
        connections.add(at(UiKit.title("Conexiones actuales"), 20, 14, 300, 22));
        connectionRow.add(at(UiKit.icon(Assets.icon("phone", 28, Theme.TEXT)), 12, 13, 28, 28));
        connectionRow.add(at(peerName, 52, 8, 160, 20));
        connectionRow.add(at(peerIp, 52, 28, 160, 18));
        connectionRow.add(at(new Badge("Conectado", Theme.SUCCESS, Theme.BACKGROUND), 214, 15, 84, 24));
        Badge latency = new Badge("— ms", Theme.BORDER, Theme.TEXT);
        latency.setToolTipText("La latencia se mostrará cuando la app móvil la mida");
        connectionRow.add(at(latency, 306, 15, 52, 24));
        connectionRow.add(at(new MoreButton(onDisconnect), 364, 13, 26, 28));
        connections.add(at(connectionRow, 14, 46, 398, 56));
        noConnection.setHorizontalAlignment(JLabel.CENTER);
        connections.add(at(noConnection, 14, 60, 398, 24));
        add(connections);

        // Estadísticas.
        Card stats = new Card(false);
        stats.setBounds(452, 300, 357, 168);
        stats.add(at(UiKit.title("Estadísticas de sesión"), 20, 14, 300, 22));
        stats.add(at(moves, 16, 46, 104, 104));
        stats.add(at(clicks, 127, 46, 104, 104));
        stats.add(at(active, 238, 46, 104, 104));
        add(stats);

        copiedReset = new Timer(1500, e -> copyButton.setText("Copiar código"));
        copiedReset.setRepeats(false);
    }

    void apply(Status s) {
        this.status = s;
        allowSwitch.setOn(s.allowConnections());
        boolean connected = s.state() == SessionState.CONNECTED;
        boolean waiting = s.pairing() != null;

        if (connected) {
            statusTitle.setText("Conectado a " + s.peerName());
            statusSubtitle.setForeground(Theme.TEXT_MUTED);
            statusSubtitle.setText("Tu móvil controla este PC. Desconéctalo desde la conexión actual.");
        } else if (s.allowConnections()) {
            statusTitle.setText("Esperando conexión...");
            showSubtitle(s.error(), "Permite el control de tu PC desde tu móvil en la misma red local.");
        } else {
            statusTitle.setText("Conexiones desactivadas");
            showSubtitle(s.error(), "Activa \"Permitir conexiones\" para mostrar un código QR.");
        }

        boolean serverOn = s.allowConnections() || connected;
        serverDot.setColor(serverOn ? Theme.SUCCESS : Theme.TEXT_MUTED);
        serverState.setText(serverOn ? "Servidor activo" : "Servidor detenido");
        ipLabel.setText("IP: " + (s.advertisedIp() == null ? "sin red local" : s.advertisedIp()));
        portLabel.setText("Puerto (UDP): " + s.port());

        if (waiting) {
            qrView.showCode(s.pairing().toUri());
            qrHint.setText(UiKit.wrap("Escanea este código desde la app móvil RyuClick para conectar.", 156));
        } else if (connected) {
            qrView.showPlaceholder("phone", Theme.SUCCESS, "Vinculado");
            qrHint.setText(UiKit.wrap("Al desconectar se generará un código nuevo.", 156));
        } else if (s.allowConnections()) {
            qrView.showPlaceholder("qr", Theme.TEXT_MUTED, "Generando...");
            qrHint.setText(UiKit.wrap("Preparando un código de un solo uso.", 156));
        } else {
            qrView.showPlaceholder("qr", Theme.TEXT_MUTED, "Desactivado");
            qrHint.setText(UiKit.wrap("Activa \"Permitir conexiones\" para vincular tu móvil.", 156));
        }
        copyButton.setEnabled(waiting);

        connectionRow.setVisible(connected);
        noConnection.setVisible(!connected);
        if (connected) {
            peerName.setText(s.peerName());
            peerIp.setText(s.peerAddress() == null ? "" : s.peerAddress());
        }
        updateExpiry(System.currentTimeMillis());
    }

    /** Se llama cada segundo para refrescar contadores y la cuenta atrás del QR. */
    void updateStats(long movements, long clickCount, long activeMillis, long nowMs) {
        moves.setValue(NUMBERS.format(movements));
        clicks.setValue(NUMBERS.format(clickCount));
        long seconds = activeMillis / 1000;
        active.setValue(String.format("%02d:%02d:%02d", seconds / 3600, (seconds / 60) % 60, seconds % 60));
        updateExpiry(nowMs);
    }

    private void updateExpiry(long nowMs) {
        if (status == null || status.pairing() == null) {
            qrExpiry.setText("");
            return;
        }
        long left = Math.max(0, (status.pairingExpiresAtMs() - nowMs) / 1000);
        qrExpiry.setText(String.format("Caduca en %d:%02d", left / 60, left % 60));
    }

    private void showSubtitle(String error, String normal) {
        if (error != null) {
            statusSubtitle.setForeground(Theme.ERROR);
            statusSubtitle.setText(capitalize(error));
        } else {
            statusSubtitle.setForeground(Theme.TEXT_MUTED);
            statusSubtitle.setText(normal);
        }
    }

    private void copyCode() {
        if (status != null && status.pairing() != null) {
            getToolkit().getSystemClipboard().setContents(new StringSelection(status.pairing().toUri()), null);
            copyButton.setText("¡Copiado!");
            copiedReset.restart();
        }
    }

    private static String capitalize(String text) {
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    static <T extends JComponent> T at(T component, int x, int y, int w, int h) {
        component.setBounds(x, y, w, h);
        return component;
    }

    /** Fila de la conexión actual. */
    private static final class RowPanel extends JPanel {
        RowPanel() {
            super(null);
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            Theme.antialias(g2);
            g2.setColor(Theme.withAlpha(Theme.BACKGROUND, 170));
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
            g2.setColor(Theme.BORDER);
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
            g2.dispose();
        }
    }

    /** Etiqueta en forma de píldora ("Conectado", latencia). */
    private static final class Badge extends Widget {
        private final String text;
        private final Color fill;
        private final Color fg;

        Badge(String text, Color fill, Color fg) {
            super(AccessibleRole.LABEL);
            this.text = text;
            this.fill = fill;
            this.fg = fg;
            getAccessibleContext().setAccessibleName(text);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            Theme.antialias(g2);
            int h = getHeight();
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, getWidth(), h, h, h);
            g2.setFont(Theme.font(Font.BOLD, 12f));
            g2.setColor(fg);
            int tw = g2.getFontMetrics().stringWidth(text);
            int baseline = (h + g2.getFontMetrics().getAscent() - g2.getFontMetrics().getDescent()) / 2;
            g2.drawString(text, (getWidth() - tw) / 2, baseline);
            g2.dispose();
        }
    }

    /** Punto de color del estado del servidor. */
    private static final class StatusDot extends JComponent {
        private Color color = Theme.TEXT_MUTED;

        void setColor(Color color) {
            this.color = color;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            Theme.antialias(g2);
            g2.setColor(color);
            g2.fillOval(0, 0, getWidth(), getHeight());
            g2.dispose();
        }
    }

    /** Línea vertical entre columnas. */
    private static final class Divider extends JComponent {
        @Override
        protected void paintComponent(Graphics g) {
            g.setColor(Theme.BORDER);
            g.fillRect(0, 0, getWidth(), getHeight());
        }
    }

    /** Botón ⋮ con el menú de la conexión (Desconectar). */
    private static final class MoreButton extends Widget {
        MoreButton(Runnable onDisconnect) {
            super(AccessibleRole.PUSH_BUTTON);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText("Opciones de la conexión");
            getAccessibleContext().setAccessibleName("Opciones de la conexión");
            JPopupMenu menu = new JPopupMenu();
            menu.setBackground(Theme.SURFACE);
            menu.setBorder(javax.swing.BorderFactory.createLineBorder(Theme.BORDER));
            JMenuItem disconnect = new JMenuItem("Desconectar", Assets.icon("power", 16, Theme.PRIMARY_HOVER));
            disconnect.setBackground(Theme.SURFACE);
            disconnect.setForeground(Theme.TEXT);
            disconnect.setFont(Theme.font(Font.PLAIN, 13f));
            disconnect.addActionListener(e -> onDisconnect.run());
            menu.add(disconnect);
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    menu.show(MoreButton.this, 0, getHeight());
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            Theme.antialias(g2);
            g2.setColor(Theme.TEXT);
            int cx = getWidth() / 2;
            for (int i = 0; i < 3; i++) {
                g2.fillOval(cx - 2, 6 + i * 7, 4, 4);
            }
            g2.setStroke(new BasicStroke(1f));
            g2.dispose();
        }
    }
}
