package com.ryuclick.desktop.ui;

import java.awt.Frame;
import java.awt.Point;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import javax.swing.JFrame;
import javax.swing.WindowConstants;

/** Ventana sin marco del sistema, de tamaño fijo 1024x576, con esquinas redondeadas y arrastrable. */
public final class MainWindow extends JFrame {

    public MainWindow(MainView view) {
        super("RyuClick");
        setUndecorated(true);
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        setContentPane(view);
        setSize(Theme.WINDOW_WIDTH, Theme.WINDOW_HEIGHT);
        setResizable(false);
        setShape(new RoundRectangle2D.Double(0, 0, Theme.WINDOW_WIDTH, Theme.WINDOW_HEIGHT, 26, 26));
        setLocationRelativeTo(null);
        setIconImage(windowIcon());

        MouseAdapter drag = new MouseAdapter() {
            private Point grab;

            @Override
            public void mousePressed(MouseEvent e) {
                grab = e.getY() <= MainView.dragAreaHeight() ? e.getPoint() : null;
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (grab != null) {
                    Point screen = e.getLocationOnScreen();
                    setLocation(screen.x - grab.x, screen.y - grab.y);
                }
            }
        };
        view.addMouseListener(drag);
        view.addMouseMotionListener(drag);
    }

    public void minimize() {
        setState(Frame.ICONIFIED);
    }

    private static java.awt.Image windowIcon() {
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(64, 64,
                java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = image.createGraphics();
        Assets.paint("brand/logo-transparent", g, 10, 0, 44, 64);
        g.dispose();
        return image;
    }
}
