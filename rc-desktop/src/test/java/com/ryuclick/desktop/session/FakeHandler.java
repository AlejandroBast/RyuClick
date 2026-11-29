package com.ryuclick.desktop.session;

import com.ryuclick.protocol.packets.Packet;
import com.ryuclick.protocol.packets.State;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/** Manejador falso que registra lo que recibe. */
final class FakeHandler implements ControlEventHandler {

    final List<Packet> handled = new CopyOnWriteArrayList<>();
    final AtomicInteger resets = new AtomicInteger();
    final AtomicInteger releases = new AtomicInteger();

    @Override
    public void reset() {
        resets.incrementAndGet();
    }

    @Override
    public List<Packet> handle(Packet packet) {
        handled.add(packet);
        return List.of();
    }

    @Override
    public State snapshot(int updateSequence) {
        return new State(updateSequence, 0, 0, 0, 0);
    }

    @Override
    public void releaseAll() {
        releases.incrementAndGet();
    }
}
