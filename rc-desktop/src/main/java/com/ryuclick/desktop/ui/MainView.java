package com.ryuclick.desktop.ui;

import javax.accessibility.AccessibleRole;
import static com.ryuclick.desktop.ui.HomePage.at;

import com.ryuclick.desktop.network.LanAddressFinder.Candidate;
import com.ryuclick.desktop.session.ReceiverController.Status;
import com.ryuclick.desktop.session.SessionState;
import com.ryuclick.protocol.update.ReleaseInfo;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.net.InetAddress;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JComponent;
import javax.swing.JPanel;

/**
 * Contenido completo de la ventana a 1024x576: fondo, cabecera con logo, barra lateral y páginas.
 * Separado del JFrame para poder pintarlo sin pantalla (capturas de verificación).
 */
public final class MainView extends JPanel {

    /** Acciones que la vista pide al controlador. */
    public interface Actions {
        void setAllowConnections(boolean allow);

        void disconnect();

        void setAdvertisedAddress(InetAddress address);

        void minimize();

        void exit();

        /** Abre la página de descarga de la versión nueva. */
        void openRelease(ReleaseInfo release);

        /** "Más tarde": no volver a avisar de esa versión. */
        void dismissRelease(ReleaseInfo release);

        /** Botón "Buscar actualizaciones" de Acerca de; el resultado llega por {@link #showUpdateCheckResult}. */
        void checkUpdatesNow();

        /** Aviso del firewall: crear el permiso (Windows pide confirmar). */
        void allowFirewall();
    }

    private static final int TITLE_HEIGHT = 70;
    private static final int SIDEBAR_WIDTH = 186;

    private final CardLayout pages = new CardLayout();
    private final JPanel pageHost = new JPanel(pages);
    private final Map<String, NavButton> nav = new LinkedHashMap<>();
    private final HomePage home;
    private final SecondaryPages.ConnectionsPage connections = new SecondaryPages.ConnectionsPage();
    private final SecondaryPages.AboutPage about;
    private final UpdateBadge updateBadge;
    private final FirewallBadge firewallBadge;
    private final String version;
    private final Actions actions;
    private SessionState lastState = SessionState.DISCONNECTED;

    public MainView(String pcName, String version, List<Candidate> candidates, Actions actions) {
        super(null);
        this.version = version;
        this.actions = actions;
        setPreferredSize(new java.awt.Dimension(Theme.WINDOW_WIDTH, Theme.WINDOW_HEIGHT));
        setSize(Theme.WINDOW_WIDTH, Theme.WINDOW_HEIGHT);
        setBackground(Theme.BACKGROUND);

        home = new HomePage(pcName, actions::setAllowConnections, actions::disconnect);
        pageHost.setOpaque(false);
        pageHost.add(home, "Inicio");
        pageHost.add(connections, "Conexiones");
        pageHost.add(new SecondaryPages.SettingsPage(candidates, actions::setAdvertisedAddress), "Configuración");
        about = new SecondaryPages.AboutPage(version, actions::checkUpdatesNow);
        pageHost.add(about, "Acerca de");
        add(at(pageHost, SIDEBAR_WIDTH + 4, TITLE_HEIGHT + 2, 824, 480));

        String[][] items = {{"Inicio", "home"}, {"Conexiones", "monitor"}, {"Configuración", "settings"},
            {"Acerca de", "info"}};
        int y = 92;
        for (String[] item : items) {
            NavButton button = new NavButton(item[0], item[1], () -> show(item[0]));
            nav.put(item[0], button);
            add(at(button, 16, y, 158, 42));
            y += 50;
        }
        updateBadge = new UpdateBadge(actions::openRelease, actions::dismissRelease);
        add(at(updateBadge, 14, 462, 158, 48));
        firewallBadge = new FirewallBadge(actions::allowFirewall);
        add(at(firewallBadge, 14, 406, 158, 48));
        add(at(new WindowButton(false, actions::minimize), 942, 16, 34, 30));
        add(at(new WindowButton(true, actions::exit), 980, 16, 34, 30));
        show("Inicio");
    }

    /** Cierra la aplicación como el botón × de la ventana. */
    public void requestExit() {
        actions.exit();
    }

    /** Muestra una página de la barra lateral. */
    public void show(String page) {
        pages.show(pageHost, page);
        nav.forEach((name, button) -> button.setSelected(name.equals(page)));
    }

    /** Aplica un estado del controlador. Llamar en el hilo de Swing. */
    public void apply(Status status) {
        home.apply(status);
        if (status.state() == SessionState.CONNECTED && lastState != SessionState.CONNECTED) {
            connections.connected(status.peerName(), status.peerAddress());
        } else if (status.state() != SessionState.CONNECTED && lastState == SessionState.CONNECTED) {
            connections.disconnected();
        }
        lastState = status.state();
    }

    /** Muestra el aviso de versión nueva en la barra lateral. Llamar en el hilo de Swing. */
    public void showUpdate(ReleaseInfo release) {
        updateBadge.show(release);
    }

    /**
     * Estado del firewall: tipos de red sin permiso (vacío oculta el aviso) y si se espera la
     * confirmación de Windows. Llamar en el hilo de Swing.
     */
    public void showFirewall(java.util.Set<String> blocked, boolean working) {
        firewallBadge.show(blocked, working);
    }

    /** Resultado de "Buscar actualizaciones". Llamar en el hilo de Swing. */
    public void showUpdateCheckResult(String message, boolean error) {
        about.showCheckResult(message, error);
    }

    /** Refresca contadores y la cuenta atrás. Llamar en el hilo de Swing. */
    public void updateStats(long movements, long clicks, long activeMillis, long nowMs) {
        home.updateStats(movements, clicks, activeMillis, nowMs);
    }

    /** Altura de la zona por la que se arrastra la ventana. */
    public static int dragAreaHeight() {
        return TITLE_HEIGHT;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        Theme.antialias(g2);
        int w = getWidth();
        int h = getHeight();
        g2.setColor(Theme.BACKGROUND);
        g2.fillRect(0, 0, w, h);
        Assets.paint("backgrounds/desktop-background", g2, 0, 0, w, h);

        // Marca de agua del dragón en la barra lateral.
        Graphics2D faded = (Graphics2D) g2.create();
        faded.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.16f));
        Assets.paint("brand/dragon-watermark", faded, 28, 392, 132, 114);
        faded.dispose();

        // Logo y nombre.
        Assets.paint("brand/logo-transparent", g2, 26, 12, 32, 47);
        g2.setFont(Theme.font(Font.BOLD | Font.ITALIC, 27f));
        int baseline = 46;
        g2.setColor(Theme.TEXT);
        g2.drawString("Ryu", 66, baseline);
        int ryuW = g2.getFontMetrics().stringWidth("Ryu");
        g2.setColor(Theme.PRIMARY);
        g2.drawString("Click", 66 + ryuW, baseline);
        int textEnd = 66 + ryuW + g2.getFontMetrics().stringWidth("Click") + 8;
        g2.setFont(Theme.font(Font.BOLD | Font.ITALIC, 14f));
        g2.setStroke(new BasicStroke(1.6f));
        g2.drawRoundRect(textEnd, 26, 32, 22, 8, 8);
        g2.drawString("RC", textEnd + 6, 42);

        // Separadores.
        g2.setColor(Theme.withAlpha(Theme.BORDER, 200));
        g2.fillRect(14, TITLE_HEIGHT - 4, w - 28, 1);
        g2.fillRect(SIDEBAR_WIDTH, TITLE_HEIGHT + 4, 1, h - TITLE_HEIGHT - 24);

        g2.setFont(Theme.font(Font.PLAIN, 12f));
        g2.setColor(Theme.TEXT_MUTED);
        String v = "RyuClick v" + version;
        g2.drawString(v, (SIDEBAR_WIDTH - g2.getFontMetrics().stringWidth(v)) / 2, h - 26);
        g2.dispose();
    }

    /** Botón de minimizar o cerrar de la cabecera propia (la ventana es de tamaño fijo, sin maximizar). */
    private static final class WindowButton extends Widget {
        private final boolean close;
        private boolean hover;

        WindowButton(boolean close, Runnable action) {
            super(AccessibleRole.PUSH_BUTTON);
            this.close = close;
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText(close ? "Cerrar" : "Minimizar");
            getAccessibleContext().setAccessibleName(close ? "Cerrar" : "Minimizar");
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    action.run();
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

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            Theme.antialias(g2);
            if (hover) {
                g2.setColor(close ? Theme.withAlpha(Theme.PRIMARY, 170) : Theme.withAlpha(Theme.SURFACE, 230));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
            }
            g2.setColor(hover ? Color.WHITE : Theme.TEXT);
            g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            int cx = getWidth() / 2;
            int cy = getHeight() / 2;
            if (close) {
                g2.drawLine(cx - 7, cy - 7, cx + 7, cy + 7);
                g2.drawLine(cx + 7, cy - 7, cx - 7, cy + 7);
            } else {
                g2.drawLine(cx - 8, cy, cx + 8, cy);
            }
            g2.dispose();
        }
    }
}
