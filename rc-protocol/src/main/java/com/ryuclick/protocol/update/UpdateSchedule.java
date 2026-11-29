package com.ryuclick.protocol.update;

import java.io.IOException;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Decide cuándo revisar actualizaciones: como máximo una vez cada 24 h y, mientras la app esté
 * abierta, comprobando cada hora si ya toca, así se revisa al menos una vez al día.
 *
 * <p>El almacenamiento (Preferences en Windows, SharedPreferences en Android) lo pone cada app.
 */
public final class UpdateSchedule {

    public static final long CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000;
    /** Cada cuánto la app abierta comprueba si ya toca revisar. */
    public static final long POLL_INTERVAL_MS = 60L * 60 * 1000;
    /** Tras un fallo de red se reintenta antes que a las 24 h. */
    public static final long RETRY_AFTER_FAILURE_MS = 3L * 60 * 60 * 1000;

    /** Persistencia de la última revisión y de la versión que el usuario pospuso. */
    public interface Store {
        long lastCheckMs();

        void setLastCheckMs(long value);

        String dismissedVersion();

        void setDismissedVersion(String version);
    }

    private final UpdateChecker checker;
    private final AppVersion current;
    private final Store store;
    private long lastFailureMs = Long.MIN_VALUE / 2;

    public UpdateSchedule(UpdateChecker checker, AppVersion current, Store store) {
        this.checker = checker;
        this.current = current;
        this.store = store;
    }

    public synchronized boolean isDue(long nowMs) {
        long last = store.lastCheckMs();
        boolean dayPassed = last <= 0 || nowMs - last >= CHECK_INTERVAL_MS || nowMs < last;
        boolean retryWindow = nowMs - lastFailureMs >= RETRY_AFTER_FAILURE_MS;
        return dayPassed && retryWindow;
    }

    /**
     * Revisa si toca y avisa por {@code onUpdate} si hay una versión nueva que el usuario no pospuso.
     * Pensado para llamarse desde un hilo de fondo; nunca lanza excepciones.
     *
     * @return {@code true} si se llegó a consultar GitHub
     */
    public boolean checkIfDue(long nowMs, Consumer<ReleaseInfo> onUpdate) {
        if (!isDue(nowMs)) {
            return false;
        }
        Optional<ReleaseInfo> release;
        try {
            release = checker.newerThan(current);
        } catch (IOException | RuntimeException e) {
            synchronized (this) {
                lastFailureMs = nowMs;
            }
            return true;
        }
        synchronized (this) {
            store.setLastCheckMs(nowMs);
        }
        release.filter(r -> !r.version().toString().equals(store.dismissedVersion())).ifPresent(onUpdate);
        return true;
    }

    /** "Más tarde": no volver a avisar de esta versión (sí de las siguientes). */
    public void dismiss(ReleaseInfo release) {
        store.setDismissedVersion(release.version().toString());
    }
}
