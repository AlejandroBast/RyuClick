package com.ryuclick.desktop.update;

import com.ryuclick.protocol.update.AppVersion;
import com.ryuclick.protocol.update.ReleaseInfo;
import com.ryuclick.protocol.update.UpdateChecker;
import com.ryuclick.protocol.update.UpdateSchedule;
import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Logger;
import java.util.prefs.Preferences;

/**
 * Revisión de actualizaciones del receptor: 5 s después de abrir y, mientras esté abierto, cada
 * hora comprueba si ya pasó un día desde la última revisión. La fecha se guarda en las preferencias
 * de usuario de Windows. Sin Internet no hace nada (RNF-001).
 */
public final class DesktopUpdates implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(DesktopUpdates.class.getName());
    private static final long FIRST_CHECK_DELAY_MS = 5000;

    private final AppVersion current;
    private final UpdateChecker checker;
    private final UpdateSchedule schedule;
    private final Consumer<ReleaseInfo> onUpdate;
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "rc-updates");
        t.setDaemon(true);
        return t;
    });

    /** @param onUpdate se llama desde un hilo de fondo cuando hay una versión nueva */
    public DesktopUpdates(String currentVersion, Consumer<ReleaseInfo> onUpdate) {
        this.current = AppVersion.parse(currentVersion);
        this.checker = new UpdateChecker("RyuClick-Desktop", current);
        this.schedule = new UpdateSchedule(checker, current, new PreferencesStore());
        this.onUpdate = onUpdate;
    }

    public void start() {
        timer.scheduleWithFixedDelay(() -> schedule.checkIfDue(System.currentTimeMillis(), onUpdate),
                FIRST_CHECK_DELAY_MS, UpdateSchedule.POLL_INTERVAL_MS, TimeUnit.MILLISECONDS);
    }

    /**
     * Revisión manual ("Buscar actualizaciones"), sin esperar al calendario.
     *
     * @param result versión nueva, o vacío si está al día
     * @param failed mensaje si no se pudo consultar
     */
    public void checkNow(Consumer<Optional<ReleaseInfo>> result, Consumer<String> failed) {
        timer.execute(() -> {
            try {
                result.accept(checker.newerThan(current));
            } catch (IOException | RuntimeException e) {
                failed.accept("No se pudo consultar GitHub. Comprueba la conexión a Internet.");
            }
        });
    }

    /** "Más tarde": no volver a avisar de esta versión. */
    public void dismiss(ReleaseInfo release) {
        schedule.dismiss(release);
    }

    /** Abre la página de la release en el navegador, solo si es del repositorio oficial. */
    public static void openReleasePage(ReleaseInfo release) {
        String url = release.pageUrl();
        if (!url.startsWith(UpdateChecker.TRUSTED_PAGE_PREFIX)) {
            return;
        }
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
            }
        } catch (IOException | RuntimeException e) {
            LOG.warning("no se pudo abrir el navegador: " + e.getMessage());
        }
    }

    @Override
    public void close() {
        timer.shutdownNow();
    }

    /** Guarda fecha y versión pospuesta en el registro de usuario (HKCU), sin datos personales. */
    private static final class PreferencesStore implements UpdateSchedule.Store {
        private final Preferences prefs = Preferences.userRoot().node("com/ryuclick/desktop/updates");

        @Override
        public long lastCheckMs() {
            return prefs.getLong("lastCheckMs", 0);
        }

        @Override
        public void setLastCheckMs(long value) {
            prefs.putLong("lastCheckMs", value);
        }

        @Override
        public String dismissedVersion() {
            return prefs.get("dismissedVersion", null);
        }

        @Override
        public void setDismissedVersion(String version) {
            prefs.put("dismissedVersion", version);
        }
    }
}
