package com.ryuclick.desktop.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ryuclick.desktop.network.FirewallCheck.Rule;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FirewallCheckTest {

    private static Rule allow(String profile, String protocol) {
        return new Rule(true, true, true, profile, protocol);
    }

    @Test
    void permisoSoloEnPublicaBloqueaUnaRedPrivada() {
        // El caso real: el aviso de Windows se aceptó en una red pública y la red pasó a privada.
        List<Rule> rules = List.of(allow("Public", "TCP"), allow("Public", "UDP"));
        assertEquals(Set.of("Private"), FirewallCheck.blockedProfiles(List.of("Private"), rules));
        assertTrue(FirewallCheck.blockedProfiles(List.of("Public"), rules).isEmpty());
    }

    @Test
    void laReglaDeRyuClickPermiteRedesPrivadasYDeDominio() {
        List<Rule> rules = List.of(allow("Domain, Private", "UDP"));
        assertTrue(FirewallCheck.blockedProfiles(List.of("Private", "DomainAuthenticated"), rules).isEmpty());
        assertEquals(Set.of("Public"), FirewallCheck.blockedProfiles(List.of("Public"), rules));
    }

    @Test
    void sinReglasTodoEstaBloqueadoYSinRedNada() {
        assertEquals(Set.of("Private", "Public"),
                FirewallCheck.blockedProfiles(List.of("Private", "Public"), List.of()));
        assertTrue(FirewallCheck.blockedProfiles(List.of(), List.of()).isEmpty());
    }

    @Test
    void unBloqueoGanaAUnPermiso() {
        List<Rule> rules = List.of(allow("Any", "Any"), new Rule(true, false, true, "Private", "UDP"));
        assertEquals(Set.of("Private"), FirewallCheck.blockedProfiles(List.of("Private"), rules));
    }

    @Test
    void seIgnoranReglasDesactivadasDeSalidaOSoloTcp() {
        List<Rule> rules = List.of(
                new Rule(true, true, false, "Private", "UDP"),
                new Rule(false, true, true, "Private", "UDP"),
                allow("Private", "TCP"));
        assertEquals(Set.of("Private"), FirewallCheck.blockedProfiles(List.of("Private"), rules));
    }

    @Test
    void leeLaSalidaDePowerShell() {
        String out = "CAT Private\r\nRULE|Inbound|Allow|True|Public|UDP\r\nRULE|Inbound|Allow|True|Private, Public|TCP\r\n"
                + "basura\r\n";
        List<String> categories = new ArrayList<>();
        List<Rule> rules = new ArrayList<>();
        FirewallCheck.parse(out, categories, rules);

        assertEquals(List.of("Private"), categories);
        assertEquals(List.of(allow("Public", "UDP"), allow("Private, Public", "TCP")), rules);
        assertEquals(Set.of("Private"), FirewallCheck.blockedProfiles(categories, rules));
    }

    @Test
    void elScriptDePermisoSoloAbreUdpParaEsePrograma() {
        String script = FirewallCheck.allowScript("C:\\Users\\o'neil\\RyuClick\\app\\runtime\\bin\\javaw.exe",
                List.of("Private", "Domain"));
        assertTrue(script.contains("$p = 'C:\\Users\\o''neil\\RyuClick\\app\\runtime\\bin\\javaw.exe'"),
                "comillas escapadas");
        assertTrue(script.contains("-Program $p -Protocol UDP -Profile Private,Domain"));
        assertTrue(script.contains("-Direction Inbound -Action Allow"));
    }
}
