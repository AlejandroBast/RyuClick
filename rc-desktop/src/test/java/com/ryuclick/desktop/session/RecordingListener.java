package com.ryuclick.desktop.session;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

/** Listener que guarda estados y errores, y permite esperar un estado desde las pruebas. */
final class RecordingListener implements SessionListener {

    final List<SessionState> states = new CopyOnWriteArrayList<>();
    final List<String> errors = new CopyOnWriteArrayList<>();
    volatile String lastPeerName;

    @Override
    public synchronized void onStateChanged(SessionState state, String peerName) {
        states.add(state);
        lastPeerName = peerName;
        notifyAll();
    }

    @Override
    public void onError(String message) {
        errors.add(message);
    }

    /** Espera hasta que aparezca {@code count} veces el estado, o falla. */
    synchronized void await(SessionState state, int count, long timeoutMs) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        while (states.stream().filter(s -> s == state).count() < count) {
            long left = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
            if (left <= 0) {
                throw new AssertionError("no se llegó a " + state + "; estados: " + states);
            }
            wait(left);
        }
    }
}
