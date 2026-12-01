package com.ryuclick.desktop;

import com.ryuclick.desktop.input.InputApplier;
import com.ryuclick.desktop.input.SendInputMouse;
import com.ryuclick.desktop.input.SmoothMouse;
import com.ryuclick.desktop.network.FirewallMonitor;
import com.ryuclick.desktop.network.LanAddressFinder;
import com.ryuclick.desktop.network.LanAddressFinder.Candidate;
import com.ryuclick.desktop.session.ReceiverController;
import com.ryuclick.desktop.session.SessionStats;
import com.ryuclick.desktop.ui.MainView;
import com.ryuclick.desktop.ui.MainWindow;
import com.ryuclick.desktop.update.DesktopUpdates;
import com.ryuclick.protocol.update.ReleaseInfo;
import com.ryuclick.protocol.ProtocolLimits;
import java.net.InetAddress;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/** Punto de entrada del receptor Windows. */
public final class RyuClickDesktop {

    public static final String VERSION = "1.4.0";

    /** Duración de cada código QR (provisional, SRS §5.5). */
    static final Duration QR_TTL = Duration.ofMinutes(2);

    private RyuClickDesktop() {
    }

    public static void main(String[] args) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        SwingUtilities.invokeLater(RyuClickDesktop::start);
    }

    private static void start() {
        String pcName = pcName();
        List<Candidate> candidates = findCandidates();
        AtomicReference<MainView> viewRef = new AtomicReference<>();
        AtomicReference<MainWindow> windowRef = new AtomicReference<>();
        DesktopUpdates updates = new DesktopUpdates(VERSION, release -> SwingUtilities.invokeLater(() -> {
            MainView view = viewRef.get();
            if (view != null) {
                view.showUpdate(release);
            }
        }));

        ReceiverController controller = new ReceiverController(
                pcName,
                new InputApplier(SmoothMouse.start(SendInputMouse.createOrNoOp())),
                () -> addresses(findCandidates()),
                ProtocolLimits.DEFAULT_PORT,
                QR_TTL,
                status -> SwingUtilities.invokeLater(() -> {
                    MainView view = viewRef.get();
                    if (view != null) {
                        view.apply(status);
                    }
                }));

        java.util.Optional<FirewallMonitor> firewall = FirewallMonitor.forThisProcess(
                (blocked, working) -> SwingUtilities.invokeLater(() -> {
                    MainView v = viewRef.get();
                    if (v != null) {
                        v.showFirewall(blocked, working);
                    }
                }));

        MainView view = new MainView(pcName, VERSION, candidates, new MainView.Actions() {
            @Override
            public void setAllowConnections(boolean allow) {
                controller.setAllowConnections(allow);
            }

            @Override
            public void disconnect() {
                controller.disconnect();
            }

            @Override
            public void setAdvertisedAddress(InetAddress address) {
                controller.setAdvertisedAddress(address);
            }

            @Override
            public void minimize() {
                windowRef.get().minimize();
            }

            @Override
            public void openRelease(ReleaseInfo release) {
                DesktopUpdates.openReleasePage(release);
            }

            @Override
            public void dismissRelease(ReleaseInfo release) {
                updates.dismiss(release);
            }

            @Override
            public void checkUpdatesNow() {
                updates.checkNow(found -> SwingUtilities.invokeLater(() -> {
                    MainView v = viewRef.get();
                    if (found.isPresent()) {
                        v.showUpdate(found.get());
                        v.showUpdateCheckResult("Hay una versión nueva: " + found.get().version()
                                + ". Pulsa el aviso de la barra lateral.", false);
                    } else {
                        v.showUpdateCheckResult("Tienes la última versión (" + VERSION + ").", false);
                    }
                }), message -> SwingUtilities.invokeLater(() -> viewRef.get().showUpdateCheckResult(message, true)));
            }

            @Override
            public void allowFirewall() {
                firewall.ifPresent(FirewallMonitor::allow);
            }

            @Override
            public void exit() {
                firewall.ifPresent(FirewallMonitor::close);
                updates.close();
                controller.close();
                windowRef.get().dispose();
                System.exit(0);
            }
        });
        viewRef.set(view);
        MainWindow window = new MainWindow(view);
        windowRef.set(window);
        // Cerrar desde la barra de tareas o al actualizar: salir avisando al teléfono.
        window.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                MainView v = viewRef.get();
                if (v != null) {
                    v.requestExit();
                }
            }
        });

        SessionStats stats = controller.stats();
        new Timer(1000, e -> {
            long now = System.currentTimeMillis();
            view.updateStats(stats.movements(), stats.clicks(), stats.activeMillis(now), now);
        }).start();

        controller.refresh();
        window.setVisible(true);
        // Como en el diseño: al abrir, el receptor ya muestra un QR para vincular.
        controller.setAllowConnections(true);
        // Revisa versiones nuevas en GitHub al menos una vez al día (sin Internet no hace nada).
        updates.start();
        // Avisa si el firewall de Windows no deja entrar al teléfono.
        firewall.ifPresent(FirewallMonitor::start);
    }

    /** Nombre visible del PC, recortado al límite del protocolo. */
    static String pcName() {
        Map<String, String> env = System.getenv();
        String name = env.getOrDefault("COMPUTERNAME", "");
        if (name.isBlank()) {
            try {
                name = InetAddress.getLocalHost().getHostName();
            } catch (java.net.UnknownHostException e) {
                name = "PC";
            }
        }
        while (name.getBytes(StandardCharsets.UTF_8).length > ProtocolLimits.MAX_NAME_BYTES) {
            name = name.substring(0, name.length() - 1);
        }
        return name;
    }

    private static List<Candidate> findCandidates() {
        try {
            return LanAddressFinder.find();
        } catch (SocketException e) {
            return List.of();
        }
    }

    private static List<InetAddress> addresses(List<Candidate> candidates) {
        List<InetAddress> out = new ArrayList<>();
        for (Candidate c : candidates) {
            out.add(c.address());
        }
        return out;
    }
}
