package com.ryuclick.desktop.ui;

import com.github.weisj.jsvg.SVGDocument;
import com.github.weisj.jsvg.parser.SVGLoader;
import com.github.weisj.jsvg.view.ViewBox;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import javax.swing.Icon;

/** Carga los SVG de marca e iconos desde los recursos y los pinta nítidos a cualquier escala. */
public final class Assets {

    private static final String BASE = "/com/ryuclick/desktop/assets/";
    private static final SVGLoader LOADER = new SVGLoader();
    private static final Map<String, SVGDocument> CACHE = new HashMap<>();

    private Assets() {
    }

    /** Documento SVG, por ejemplo {@code "brand/logo-transparent"} o {@code "icons/home"}. */
    public static synchronized SVGDocument svg(String path) {
        return CACHE.computeIfAbsent(path, p -> {
            URL url = Assets.class.getResource(BASE + p + ".svg");
            if (url == null) {
                throw new IllegalArgumentException("falta el recurso " + p);
            }
            SVGDocument doc = LOADER.load(url);
            if (doc == null) {
                throw new IllegalStateException("SVG inválido: " + p);
            }
            return doc;
        });
    }

    /** Pinta un SVG ajustado al rectángulo, conservando su proporción. */
    public static void paint(String path, Graphics2D g, double x, double y, double w, double h) {
        SVGDocument doc = svg(path);
        Graphics2D copy = (Graphics2D) g.create();
        Theme.antialias(copy);
        doc.render((Component) null, copy, new ViewBox((float) x, (float) y, (float) w, (float) h));
        copy.dispose();
    }

    /** Icono lineal de 24x24 recoloreado. */
    public static Icon icon(String name, int size, Color tint) {
        return new TintedIcon("icons/" + name, size, tint);
    }

    /** Icono SVG recoloreado; se rasteriza al doble para pantallas con escalado. */
    private static final class TintedIcon implements Icon {
        private final int size;
        private final BufferedImage image;

        TintedIcon(String path, int size, Color tint) {
            this.size = size;
            int px = size * 2;
            image = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = image.createGraphics();
            paint(path, g, 0, 0, px, px);
            g.setComposite(AlphaComposite.SrcIn);
            g.setColor(tint);
            g.fillRect(0, 0, px, px);
            g.dispose();
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            Theme.antialias(g2);
            g2.drawImage(image, x, y, size, size, null);
            g2.dispose();
        }

        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }
    }
}
