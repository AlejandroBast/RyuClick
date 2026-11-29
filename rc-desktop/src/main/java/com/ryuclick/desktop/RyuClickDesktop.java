package com.ryuclick.desktop;

import com.ryuclick.protocol.ProtocolVersion;
import java.awt.Color;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

/** Punto de entrada del receptor Windows. De momento solo abre la ventana base. */
public final class RyuClickDesktop {

    private RyuClickDesktop() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("RyuClick");
            JLabel label = new JLabel(
                    "RyuClick · protocolo v" + ProtocolVersion.CURRENT, SwingConstants.CENTER);
            label.setForeground(new Color(0xF8F5FF));
            frame.getContentPane().setBackground(new Color(0x0D0A12));
            frame.add(label);
            frame.setSize(420, 300);
            frame.setLocationRelativeTo(null);
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setVisible(true);
        });
    }
}
