package com.ryuclick.desktop.session;

import com.ryuclick.protocol.enums.ButtonAction;
import com.ryuclick.protocol.packets.ButtonEvent;
import com.ryuclick.protocol.packets.Move;
import com.ryuclick.protocol.packets.Packet;
import com.ryuclick.protocol.packets.State;
import java.util.List;

/** Decorador que cuenta movimientos y clics para las estadísticas y delega el resto. */
final class CountingHandler implements ControlEventHandler {

    private final ControlEventHandler delegate;
    private final SessionStats stats;

    CountingHandler(ControlEventHandler delegate, SessionStats stats) {
        this.delegate = delegate;
        this.stats = stats;
    }

    @Override
    public void reset() {
        stats.reset();
        delegate.reset();
    }

    @Override
    public List<Packet> handle(Packet packet) {
        if (packet instanceof Move) {
            stats.countMovement();
        } else if (packet instanceof ButtonEvent b && b.action() == ButtonAction.DOWN) {
            stats.countClick();
        }
        return delegate.handle(packet);
    }

    @Override
    public State snapshot(int updateSequence) {
        return delegate.snapshot(updateSequence);
    }

    @Override
    public void releaseAll() {
        delegate.releaseAll();
    }
}
