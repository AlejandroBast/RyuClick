package com.ryuclick.desktop.input;

import com.ryuclick.protocol.enums.Button;
import com.ryuclick.protocol.enums.ButtonAction;
import com.sun.jna.Platform;
import com.sun.jna.platform.win32.BaseTSD;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.platform.win32.WinUser;
import java.util.logging.Logger;

/**
 * Mouse real de Windows mediante la API SendInput (JNA, SRS §2).
 *
 * <p>Cada evento lleva {@link #RC_MARKER} en {@code dwExtraInfo} para identificar lo que inyecta
 * RyuClick. Windows ignora la entrada dirigida a aplicaciones elevadas o al escritorio seguro (UIPI):
 * en ese caso SendInput devuelve 0 y se avisa una vez en el log; no se promete controlarlas.
 */
public final class SendInputMouse implements MouseOutput {

    private static final Logger LOG = Logger.getLogger(SendInputMouse.class.getName());

    /** 'RCLK': marca de los eventos inyectados por RyuClick. */
    public static final long RC_MARKER = 0x52434C4BL;

    static final int MOUSEEVENTF_MOVE = 0x0001;
    static final int MOUSEEVENTF_LEFTDOWN = 0x0002;
    static final int MOUSEEVENTF_LEFTUP = 0x0004;
    static final int MOUSEEVENTF_RIGHTDOWN = 0x0008;
    static final int MOUSEEVENTF_RIGHTUP = 0x0010;
    static final int MOUSEEVENTF_WHEEL = 0x0800;

    private final User32 user32;
    private final WinUser.INPUT[] buffer;
    private boolean warnedBlocked;

    private SendInputMouse(User32 user32) {
        this.user32 = user32;
        this.buffer = (WinUser.INPUT[]) new WinUser.INPUT().toArray(1);
        buffer[0].type = new WinDef.DWORD(WinUser.INPUT.INPUT_MOUSE);
        buffer[0].input.setType("mi");
    }

    /** Mouse real en Windows; en otros sistemas o si falla JNA, uno que no hace nada (y avisa). */
    public static MouseOutput createOrNoOp() {
        if (Platform.isWindows()) {
            try {
                return new SendInputMouse(User32.INSTANCE);
            } catch (LinkageError e) {
                LOG.warning("no se pudo cargar SendInput: " + e.getMessage());
            }
        } else {
            LOG.warning("SendInput solo existe en Windows: el cursor no se moverá");
        }
        return new MouseOutput() {
            @Override
            public void move(int dx, int dy) {
            }

            @Override
            public void wheel(int delta) {
            }

            @Override
            public void button(Button button, ButtonAction action) {
            }
        };
    }

    @Override
    public void move(int dx, int dy) {
        send(MOUSEEVENTF_MOVE, dx, dy, 0);
    }

    @Override
    public void wheel(int delta) {
        send(MOUSEEVENTF_WHEEL, 0, 0, delta);
    }

    @Override
    public void button(Button button, ButtonAction action) {
        send(flagFor(button, action), 0, 0, 0);
    }

    static int flagFor(Button button, ButtonAction action) {
        boolean down = action == ButtonAction.DOWN;
        if (button == Button.LEFT) {
            return down ? MOUSEEVENTF_LEFTDOWN : MOUSEEVENTF_LEFTUP;
        }
        return down ? MOUSEEVENTF_RIGHTDOWN : MOUSEEVENTF_RIGHTUP;
    }

    private void send(int flags, int dx, int dy, int mouseData) {
        WinUser.MOUSEINPUT mi = buffer[0].input.mi;
        mi.dx = new WinDef.LONG(dx);
        mi.dy = new WinDef.LONG(dy);
        // mouseData es DWORD: los valores negativos de rueda viajan en complemento a dos.
        mi.mouseData = new WinDef.DWORD(mouseData & 0xFFFFFFFFL);
        mi.dwFlags = new WinDef.DWORD(flags);
        mi.time = new WinDef.DWORD(0);
        mi.dwExtraInfo = new BaseTSD.ULONG_PTR(RC_MARKER);
        int inserted = user32.SendInput(new WinDef.DWORD(1), buffer, buffer[0].size()).intValue();
        if (inserted == 0 && !warnedBlocked) {
            warnedBlocked = true;
            LOG.warning("Windows bloqueó la entrada (ventana con privilegios de administrador o escritorio seguro)");
        }
    }
}
