package com.ryuclick.desktop.input;

import com.ryuclick.protocol.enums.Button;
import com.ryuclick.protocol.enums.ButtonAction;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Mouse falso: lleva la posición y registra cada acción. */
public final class RecordingMouse implements MouseOutput {
    public final List<String> log = new CopyOnWriteArrayList<>();
    public volatile int x;
    public volatile int y;
    public volatile int wheel;

    @Override
    public synchronized void move(int dx, int dy) {
        x += dx;
        y += dy;
        log.add("move " + dx + "," + dy);
    }

    @Override
    public synchronized void wheel(int delta) {
        wheel += delta;
        log.add("wheel " + delta);
    }

    @Override
    public synchronized void button(Button button, ButtonAction action) {
        log.add(button + " " + action + " @" + x + "," + y);
    }

    public synchronized long count(String prefix) {
        return log.stream().filter(s -> s.startsWith(prefix)).count();
    }
}
