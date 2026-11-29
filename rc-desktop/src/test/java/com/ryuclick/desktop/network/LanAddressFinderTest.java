package com.ryuclick.desktop.network;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ryuclick.desktop.network.LanAddressFinder.Candidate;
import java.net.InetAddress;
import java.util.List;
import org.junit.jupiter.api.Test;

class LanAddressFinderTest {

    private static Candidate candidate(String name, String display, String ip) throws Exception {
        return new Candidate(name, display, InetAddress.getByName(ip), LanAddressFinder.looksVirtual(name, display));
    }

    @Test
    void prefiereLaLanRealSobreVpnYMaquinasVirtuales() throws Exception {
        List<Candidate> ranked = LanAddressFinder.rank(List.of(
                candidate("eth5", "vEthernet (WSL)", "172.20.0.1"),
                candidate("net1", "TAP-Windows Adapter V9 (VPN)", "10.8.0.2"),
                candidate("wlan0", "Intel(R) Wi-Fi 6 AX201", "192.168.1.34"),
                candidate("eth0", "Realtek PCIe GbE", "10.0.0.15")));

        assertEquals("192.168.1.34", ranked.get(0).address().getHostAddress());
        assertEquals("10.0.0.15", ranked.get(1).address().getHostAddress());
        assertTrue(ranked.get(2).likelyVirtual());
        assertTrue(ranked.get(3).likelyVirtual());
    }

    @Test
    void descartaIpsPublicasLoopbackEIpv6() throws Exception {
        List<Candidate> ranked = LanAddressFinder.rank(List.of(
                candidate("lo", "Loopback", "127.0.0.1"),
                candidate("eth0", "Ethernet", "8.8.8.8"),
                candidate("eth0", "Ethernet", "fe80::1"),
                candidate("eth0", "Ethernet", "169.254.10.10")));

        assertTrue(ranked.isEmpty());
    }

    @Test
    void reconoceNombresDeInterfacesVirtuales() {
        assertTrue(LanAddressFinder.looksVirtual("wg0", "WireGuard Tunnel"));
        assertTrue(LanAddressFinder.looksVirtual("eth3", "VirtualBox Host-Only Ethernet Adapter"));
        assertTrue(LanAddressFinder.looksVirtual("eth4", "Hyper-V Virtual Ethernet Adapter"));
        assertFalse(LanAddressFinder.looksVirtual("wlan0", "Intel(R) Wi-Fi 6 AX201 160MHz"));
        assertFalse(LanAddressFinder.looksVirtual("eth0", "Realtek PCIe GbE Family Controller"));
    }

    @Test
    void funcionaEnEsteEquipo() {
        assertDoesNotThrow(LanAddressFinder::find);
    }
}
