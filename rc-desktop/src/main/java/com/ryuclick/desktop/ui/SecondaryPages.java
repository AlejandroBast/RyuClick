package com.ryuclick.desktop.ui;

import static com.ryuclick.desktop.ui.HomePage.at;

import com.ryuclick.desktop.network.LanAddressFinder.Candidate;
import com.ryuclick.protocol.ProtocolLimits;
import java.awt.Font;
import java.net.InetAddress;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;

/** Páginas Conexiones, Configuración y Acerca de. */
final class SecondaryPages {

    private SecondaryPages() {
    }

    /** Historial de conexiones desde que se abrió la aplicación (no se guarda en disco). */
    static final class ConnectionsPage extends JPanel {
        private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH:mm:ss");
        private static final int MAX_ROWS = 8;

        private final List<String> rows = new ArrayList<>();
        private final JLabel list = UiKit.label("", Font.PLAIN, 14f, Theme.TEXT);
        private LocalTime currentStart;
        private String currentText;

        ConnectionsPage() {
            super(null);
            setOpaque(false);
            Card card = new Card(false);
            card.setBounds(12, 10, 797, 458);
            card.add(at(UiKit.title("Conexiones"), 20, 14, 400, 22));
            card.add(at(UiKit.muted("Historial de esta ejecución. RyuClick no guarda datos en disco.", 13f),
                    20, 38, 600, 20));
            list.setVerticalAlignment(JLabel.TOP);
            card.add(at(list, 20, 72, 757, 370));
            add(card);
            render();
        }

        void connected(String name, String ip) {
            currentStart = LocalTime.now();
            currentText = name + (ip == null ? "" : "  ·  " + ip);
            render();
        }

        void disconnected() {
            if (currentStart == null) {
                return;
            }
            rows.add(0, currentText + "  ·  " + HOUR.format(currentStart) + " – " + HOUR.format(LocalTime.now()));
            while (rows.size() > MAX_ROWS) {
                rows.remove(rows.size() - 1);
            }
            currentStart = null;
            render();
        }

        private void render() {
            StringBuilder html = new StringBuilder("<html>");
            if (currentStart != null) {
                html.append("<p style=\"margin-bottom:10px\"><b style=\"color:#36D399\">● Conectado</b>&nbsp;&nbsp;")
                        .append(escape(currentText)).append("  ·  desde ").append(HOUR.format(currentStart))
                        .append("</p>");
            }
            if (rows.isEmpty() && currentStart == null) {
                html.append("<p style=\"color:#A99AB8\">Todavía no se ha conectado ningún teléfono.</p>");
            }
            for (String row : rows) {
                html.append("<p style=\"margin-bottom:8px;color:#A99AB8\">").append(escape(row)).append("</p>");
            }
            list.setText(html.append("</html>").toString());
        }

        private static String escape(String text) {
            return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        }
    }

    /** Elección de la red local que va en el QR y datos de conexión. */
    static final class SettingsPage extends JPanel {
        SettingsPage(List<Candidate> candidates, Consumer<InetAddress> onAddressChosen) {
            super(null);
            setOpaque(false);

            Card network = new Card(false);
            network.setBounds(12, 10, 797, 200);
            network.add(at(UiKit.title("Red local"), 20, 14, 400, 22));
            network.add(at(UiKit.muted(
                    "Elige la conexión por la que llegará el teléfono si el PC tiene Wi-Fi, cable y VPN a la vez.",
                    13f), 20, 40, 760, 20));

            List<Object> items = new ArrayList<>();
            items.add("Automática (recomendada)");
            items.addAll(candidates);
            JComboBox<Object> combo = new JComboBox<>(items.toArray());
            combo.setFont(Theme.font(Font.PLAIN, 14f));
            combo.setBackground(Theme.BACKGROUND);
            combo.setForeground(Theme.TEXT);
            combo.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
            combo.setRenderer(new DefaultListCellRenderer() {
                @Override
                public java.awt.Component getListCellRendererComponent(
                        JList<?> list, Object value, int index, boolean selected, boolean focus) {
                    super.getListCellRendererComponent(list, value, index, selected, focus);
                    setBackground(selected ? Theme.PRIMARY : Theme.SURFACE);
                    setForeground(Theme.TEXT);
                    setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
                    return this;
                }
            });
            combo.getAccessibleContext().setAccessibleName("Red local para el código QR");
            combo.addActionListener(e -> {
                Object chosen = combo.getSelectedItem();
                onAddressChosen.accept(chosen instanceof Candidate c ? c.address() : null);
            });
            network.add(at(combo, 20, 72, 440, 34));
            if (candidates.isEmpty()) {
                JLabel none = UiKit.label("No se encontró ninguna red local. Conecta el PC al Wi-Fi o por cable.",
                        Font.PLAIN, 13f, Theme.ERROR);
                network.add(at(none, 20, 116, 760, 20));
            }
            JLabel help = UiKit.muted(UiKit.wrap(
                    "Si el móvil no conecta: comprueba que ambos estén en la misma red, que el firewall de Windows "
                            + "permita RyuClick en redes privadas y que el router no aísle a los clientes Wi-Fi.",
                    750), 13f);
            help.setVerticalAlignment(JLabel.TOP);
            network.add(at(help, 20, 142, 760, 44));
            add(network);

            Card pairing = new Card(false);
            pairing.setBounds(12, 224, 797, 150);
            pairing.add(at(UiKit.title("Vinculación"), 20, 14, 400, 22));
            pairing.add(at(UiKit.label("Puerto UDP preferido: " + ProtocolLimits.DEFAULT_PORT
                    + " (si está ocupado se usa otro libre)", Font.PLAIN, 14f, Theme.TEXT), 20, 48, 760, 22));
            pairing.add(at(UiKit.label("Duración del código QR: 2 minutos; se renueva solo mientras esté activado",
                    Font.PLAIN, 14f, Theme.TEXT), 20, 78, 760, 22));
            pairing.add(at(UiKit.label("Seguridad: DTLS 1.2 con clave de un solo uso",
                    Font.PLAIN, 14f, Theme.TEXT), 20, 108, 760, 22));
            add(pairing);
        }
    }

    /** Información de la aplicación. */
    static final class AboutPage extends JPanel {
        private final JLabel checkResult = UiKit.muted("", 13f);
        private final OutlineButton checkButton;

        AboutPage(String version, Runnable onCheckUpdates) {
            super(null);
            setOpaque(false);
            Card card = new Card(true);
            card.setBounds(12, 10, 797, 458);
            card.add(at(new LogoView(), 40, 60, 140, 205));
            card.add(at(UiKit.label("RyuClick", Font.BOLD | Font.ITALIC, 34f, Theme.TEXT), 220, 70, 400, 44));
            card.add(at(UiKit.muted("Versión " + version, 14f), 222, 114, 300, 20));
            card.add(at(UiKit.label("Your touch. Your control.", Font.ITALIC, 18f, Theme.PRIMARY_HOVER),
                    222, 148, 500, 26));
            card.add(at(UiKit.label(UiKit.wrap("Convierte la pantalla de tu teléfono en un touchpad para controlar "
                    + "este PC por la red local. El control funciona sin Internet y sin nube.", 530),
                    Font.PLAIN, 14f, Theme.TEXT), 222, 186, 540, 44));
            card.add(at(UiKit.muted("Seguridad: DTLS 1.2 con clave temporal de un solo uso.", 13f), 222, 244, 520, 20));
            card.add(at(UiKit.muted("Licencia: pendiente de definir.", 13f), 222, 266, 520, 20));
            checkButton = new OutlineButton("Buscar actualizaciones", null, () -> {
                checkResult.setForeground(Theme.TEXT_MUTED);
                checkResult.setText("Consultando GitHub...");
                onCheckUpdates.run();
            });
            card.add(at(checkButton, 222, 306, 220, 36));
            card.add(at(checkResult, 222, 350, 540, 20));
            JLabel note = UiKit.muted(UiKit.wrap("Una vez al día RyuClick consulta en GitHub si hay versiones nuevas "
                    + "(solo la versión, ningún dato tuyo). Sin Internet sigue funcionando por la red local.", 540), 12f);
            note.setVerticalAlignment(JLabel.TOP);
            card.add(at(note, 222, 378, 560, 40));
            add(card);
        }

        void showCheckResult(String message, boolean error) {
            checkResult.setForeground(error ? Theme.ERROR : Theme.SUCCESS);
            checkResult.setText(message);
        }
    }

    /** Logo de marca a tamaño grande. */
    private static final class LogoView extends javax.swing.JComponent {
        @Override
        protected void paintComponent(java.awt.Graphics g) {
            Assets.paint("brand/logo-transparent", (java.awt.Graphics2D) g, 0, 0, getWidth(), getHeight());
        }
    }
}
