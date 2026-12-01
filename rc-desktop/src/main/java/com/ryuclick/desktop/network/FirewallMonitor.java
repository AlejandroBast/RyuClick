package com.ryuclick.desktop.network;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

/**
 * Revisa el firewall al abrir y cada pocos minutos (la red puede cambiar de privada a pública), en
 * un hilo propio porque cada consulta tarda unos segundos. Solo actúa en Windows.
 */
public final class FirewallMonitor implements AutoCloseable {

    static final long INTERVAL_MINUTES = 2;

    private final String program;
    private final BiConsumer<Set<String>, Boolean> listener;
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "rc-firewall");
        t.setDaemon(true);
        return t;
    });
    private volatile Set<String> lastBlocked = Set.of();

    /**
     * @param listener recibe los tipos de red bloqueados y si se espera la confirmación de Windows;
     *                 se llama desde el hilo del monitor
     */
    public FirewallMonitor(String program, BiConsumer<Set<String>, Boolean> listener) {
        this.program = program;
        this.listener = listener;
    }

    /** Monitor para este proceso, o nada si no es Windows o no se conoce la ruta del programa. */
    public static java.util.Optional<FirewallMonitor> forThisProcess(BiConsumer<Set<String>, Boolean> listener) {
        if (!FirewallCheck.isWindows()) {
            return java.util.Optional.empty();
        }
        return FirewallCheck.currentProgram().map(p -> new FirewallMonitor(p, listener));
    }

    public void start() {
        worker.scheduleWithFixedDelay(this::check, 0, INTERVAL_MINUTES, TimeUnit.MINUTES);
    }

    /** Botón "Permitir": crea la regla (Windows pide confirmar) y vuelve a comprobar. */
    public void allow() {
        worker.execute(() -> {
            Set<String> blocked = lastBlocked;
            listener.accept(blocked, true);
            FirewallCheck.allow(program, blocked);
            check();
        });
    }

    private void check() {
        try {
            lastBlocked = FirewallCheck.check(program);
        } catch (IOException e) {
            // Sin PowerShell o sin permiso para leer reglas: mejor no avisar que avisar en falso.
            lastBlocked = Set.of();
        }
        listener.accept(lastBlocked, false);
    }

    @Override
    public void close() {
        worker.shutdownNow();
    }
}
