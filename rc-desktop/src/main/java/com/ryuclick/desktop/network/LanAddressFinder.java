package com.ryuclick.desktop.network;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Elige la IP de la red local que va en el QR (SRS §5.5).
 *
 * <p>Solo considera IPv4 privadas de interfaces activas. Las interfaces que parecen VPN, máquinas
 * virtuales o túneles quedan al final, para que con Wi-Fi, Ethernet y VPN a la vez se ofrezca
 * primero la LAN real. La interfaz puede mostrar la lista para que el usuario elija otra.
 */
public final class LanAddressFinder {

    private static final String[] VIRTUAL_HINTS = {
        "vpn", "virtual", "vmware", "vbox", "hyper-v", "vethernet", "wsl", "docker",
        "tap", "tun", "tailscale", "zerotier", "hamachi", "wireguard", "wg", "bluetooth", "loopback",
    };

    /** Una IP candidata y la interfaz donde está. */
    public record Candidate(String interfaceName, String displayName, InetAddress address, boolean likelyVirtual) {

        @Override
        public String toString() {
            return address.getHostAddress() + " (" + displayName + ")";
        }
    }

    private LanAddressFinder() {
    }

    /** Candidatas del equipo, la mejor primero. Lista vacía si no hay red local. */
    public static List<Candidate> find() throws SocketException {
        List<Candidate> all = new ArrayList<>();
        for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!nic.isUp() || nic.isLoopback() || nic.isPointToPoint()) {
                continue;
            }
            for (InetAddress address : Collections.list(nic.getInetAddresses())) {
                all.add(new Candidate(nic.getName(), nic.getDisplayName(), address,
                        nic.isVirtual() || looksVirtual(nic.getName(), nic.getDisplayName())));
            }
        }
        return rank(all);
    }

    /** Filtra y ordena candidatas. Separado de {@link #find()} para poder probarlo. */
    static List<Candidate> rank(List<Candidate> candidates) {
        List<Candidate> usable = new ArrayList<>();
        for (Candidate c : candidates) {
            InetAddress a = c.address();
            if (a instanceof Inet4Address && a.isSiteLocalAddress() && !a.isLoopbackAddress()) {
                usable.add(c);
            }
        }
        usable.sort(Comparator
                .comparing(Candidate::likelyVirtual)
                .thenComparingInt(c -> privateRangePreference(c.address()))
                .thenComparing(c -> c.address().getHostAddress()));
        return usable;
    }

    static boolean looksVirtual(String name, String displayName) {
        String text = (name + " " + displayName).toLowerCase(Locale.ROOT);
        for (String hint : VIRTUAL_HINTS) {
            if (containsWord(text, hint)) {
                return true;
            }
        }
        return false;
    }

    /** Busca la pista como palabra o prefijo de palabra, para que "wg0" cuente pero "Rowgate" no. */
    private static boolean containsWord(String text, String hint) {
        int from = 0;
        while (true) {
            int i = text.indexOf(hint, from);
            if (i < 0) {
                return false;
            }
            if (i == 0 || !Character.isLetterOrDigit(text.charAt(i - 1))) {
                return true;
            }
            from = i + 1;
        }
    }

    /** Las redes domésticas suelen ser 192.168.x; 172.16/12 es típico de Docker y WSL. */
    private static int privateRangePreference(InetAddress address) {
        int first = Byte.toUnsignedInt(address.getAddress()[0]);
        if (first == 192) {
            return 0;
        }
        if (first == 10) {
            return 1;
        }
        return 2;
    }
}
