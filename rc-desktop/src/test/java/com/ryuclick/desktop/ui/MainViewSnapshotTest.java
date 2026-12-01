package com.ryuclick.desktop.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ryuclick.desktop.network.LanAddressFinder.Candidate;
import com.ryuclick.desktop.session.ReceiverController.Status;
import com.ryuclick.desktop.session.SessionState;
import com.ryuclick.protocol.security.PairingInfo;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.net.InetAddress;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/**
 * Pinta la ventana sin mostrarla en varios estados y guarda capturas en
 * {@code rc-desktop/build/snapshots} para revisarlas a ojo contra el diseño.
 */
class MainViewSnapshotTest {

    private static final File OUT = new File("build/snapshots");

    private static final MainView.Actions NO_OP = new MainView.Actions() {
        @Override
        public void allowFirewall() {
        }

        @Override
        public void setAllowConnections(boolean allow) {
        }

        @Override
        public void disconnect() {
        }

        @Override
        public void setAdvertisedAddress(InetAddress address) {
        }

        @Override
        public void minimize() {
        }

        @Override
        public void exit() {
        }

        @Override
        public void openRelease(com.ryuclick.protocol.update.ReleaseInfo release) {
        }

        @Override
        public void dismissRelease(com.ryuclick.protocol.update.ReleaseInfo release) {
        }

        @Override
        public void checkUpdatesNow() {
        }
    };

    @Test
    void pintaTodosLosEstados() throws Exception {
        OUT.mkdirs();
        SwingUtilities.invokeAndWait(() -> {
            try {
                render();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    private void render() throws Exception {
        List<Candidate> candidates = List.of(new Candidate("wlan0", "Intel(R) Wi-Fi 6 AX201",
                InetAddress.getByName("192.168.1.42"), false));
        MainView view = new MainView("NICO-PC", "0.1.0", candidates, NO_OP);
        long now = System.currentTimeMillis();

        view.apply(new Status(false, SessionState.DISCONNECTED, null, 0, "192.168.1.42", 47820, null, null, null));
        save(view, "1-desactivado");

        PairingInfo info = new PairingInfo("192.168.1.42", 47820, 0x1A2B3C4D, new byte[32]);
        view.apply(new Status(true, SessionState.PAIRING, info, now + 104_000, "192.168.1.42", 47820,
                null, null, null));
        view.updateStats(0, 0, 0, now);
        save(view, "2-esperando");

        view.apply(new Status(true, SessionState.CONNECTED, null, 0, "192.168.1.42", 47820,
                "Pixel de Nico", "192.168.1.37", null));
        view.updateStats(18_420, 324, 28 * 60_000 + 14_000, now);
        save(view, "3-conectado");

        view.apply(new Status(false, SessionState.DISCONNECTED, null, 0, null, 47820, null, null,
                "no se encontró una red local; conecta el PC al Wi-Fi o por cable"));
        save(view, "4-error");

        view.showUpdate(new com.ryuclick.protocol.update.ReleaseInfo(
                com.ryuclick.protocol.update.AppVersion.parse("0.2.0"), "RyuClick v0.2.0",
                "https://github.com/AlejandroBast/RyuClick/releases/tag/v0.2.0"));
        view.showUpdateCheckResult("Hay una versión nueva: 0.2.0", false);
        for (String page : new String[] {"Conexiones", "Configuración", "Acerca de"}) {
            view.show(page);
            save(view, "5-" + page.toLowerCase().replace(' ', '-').replace('ó', 'o'));
        }

        view.show("Inicio");
        view.showFirewall(java.util.Set.of("Private"), false);
        save(view, "6-firewall");
        view.showFirewall(java.util.Set.of("Private"), true);
        save(view, "6-firewall-esperando");
        view.showFirewall(java.util.Set.of(), false);
    }

    private static void save(MainView view, String name) throws Exception {
        view.setSize(Theme.WINDOW_WIDTH, Theme.WINDOW_HEIGHT);
        view.doLayout();
        layoutAll(view);
        BufferedImage image = new BufferedImage(Theme.WINDOW_WIDTH, Theme.WINDOW_HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        view.printAll(g);
        g.dispose();
        File file = new File(OUT, name + ".png");
        ImageIO.write(image, "png", file);
        assertTrue(file.length() > 10_000, "captura vacía: " + name);
        assertEquals(Theme.WINDOW_WIDTH, image.getWidth());
    }

    private static void layoutAll(java.awt.Container c) {
        c.doLayout();
        for (java.awt.Component child : c.getComponents()) {
            if (child instanceof java.awt.Container container) {
                layoutAll(container);
            }
        }
    }
}
