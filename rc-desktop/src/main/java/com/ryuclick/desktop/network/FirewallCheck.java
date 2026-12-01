package com.ryuclick.desktop.network;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Comprueba si el firewall de Windows deja llegar al teléfono y, si no, crea el permiso con una
 * confirmación de administrador (UAC).
 *
 * <p>Windows guarda los permisos por programa y por tipo de red (privada, pública, dominio). Un caso
 * típico: el usuario aceptó el aviso del firewall estando en una red pública y luego su red pasó a
 * ser privada; las conexiones se descartan en silencio y la app parece rota. Aquí se leen las reglas
 * del propio programa y los tipos de red activos, y se avisa si falta permiso en alguno.
 *
 * <p>No se salta nada: abrir el firewall siempre requiere que el usuario confirme en Windows.
 */
public final class FirewallCheck {

    /** Nombre de la regla que crea RyuClick (el lanzador usa el mismo). */
    public static final String RULE_NAME = "RyuClick";

    /** Regla de firewall relevante para el programa. */
    public record Rule(boolean inbound, boolean allow, boolean enabled, String profile, String protocol) {
    }

    private FirewallCheck() {
    }

    // ---- Evaluación (pura) ----

    /**
     * Tipos de red activos (Private, Public o Domain) en los que el teléfono no podría conectar.
     * Una regla de bloqueo gana a una de permiso, como en Windows.
     */
    public static Set<String> blockedProfiles(Collection<String> activeCategories, List<Rule> rules) {
        Set<String> blocked = new LinkedHashSet<>();
        for (String raw : activeCategories) {
            String category = normalizeCategory(raw);
            if (category == null) {
                continue;
            }
            boolean allowed = false;
            boolean denied = false;
            for (Rule r : rules) {
                if (!r.inbound() || !r.enabled() || !coversUdp(r.protocol()) || !coversProfile(r.profile(), category)) {
                    continue;
                }
                if (r.allow()) {
                    allowed = true;
                } else {
                    denied = true;
                }
            }
            if (denied || !allowed) {
                blocked.add(category);
            }
        }
        return blocked;
    }

    static String normalizeCategory(String raw) {
        String c = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (c.startsWith("domain")) {
            return "Domain";
        }
        if (c.equals("private")) {
            return "Private";
        }
        if (c.equals("public")) {
            return "Public";
        }
        return null;
    }

    private static boolean coversUdp(String protocol) {
        String p = protocol == null ? "" : protocol.trim().toLowerCase(Locale.ROOT);
        return p.equals("udp") || p.equals("any") || p.equals("17");
    }

    private static boolean coversProfile(String profile, String category) {
        String p = profile == null ? "" : profile.toLowerCase(Locale.ROOT);
        return p.contains("any") || p.contains(category.toLowerCase(Locale.ROOT));
    }

    /** Lee la salida de {@link #queryScript}: líneas {@code CAT <tipo>} y {@code RULE|dir|acción|activa|perfil|protocolo}. */
    static void parse(String output, List<String> categories, List<Rule> rules) {
        for (String line : output.split("\\R")) {
            String l = line.trim();
            if (l.startsWith("CAT ")) {
                categories.add(l.substring(4).trim());
            } else if (l.startsWith("RULE|")) {
                String[] f = l.split("\\|", -1);
                if (f.length >= 6) {
                    rules.add(new Rule(f[1].equalsIgnoreCase("Inbound"), f[2].equalsIgnoreCase("Allow"),
                            f[3].equalsIgnoreCase("True"), f[4], f[5]));
                }
            }
        }
    }

    // ---- Windows ----

    /** Ruta del ejecutable de Java de este proceso: es lo que el firewall identifica. */
    public static Optional<String> currentProgram() {
        return ProcessHandle.current().info().command();
    }

    public static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    /**
     * Tipos de red activos sin permiso para {@code program}. Tarda unos segundos (lanza PowerShell):
     * llamar fuera del hilo de la interfaz.
     */
    public static Set<String> check(String program) throws IOException {
        String out = runPowerShell(queryScript(program), 30);
        List<String> categories = new ArrayList<>();
        List<Rule> rules = new ArrayList<>();
        parse(out, categories, rules);
        return blockedProfiles(categories, rules);
    }

    /**
     * Crea la regla {@value #RULE_NAME} (solo UDP de entrada para {@code program}) en los tipos de red
     * indicados y quita los bloqueos que Windows creó para este programa. Windows muestra su ventana
     * de confirmación; devuelve {@code false} si el usuario la rechaza o algo falla.
     */
    public static boolean allow(String program, Collection<String> profiles) {
        Set<String> wanted = new LinkedHashSet<>(profiles);
        wanted.add("Private");
        String inner = allowScript(program, wanted);
        String elevated = "$p = Start-Process powershell.exe -Verb RunAs -WindowStyle Hidden -Wait -PassThru "
                + "-ArgumentList '-NoProfile -NonInteractive -ExecutionPolicy Bypass -EncodedCommand "
                + encode(inner) + "'; exit $p.ExitCode";
        try {
            runPowerShell(elevated, 120);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    static String queryScript(String program) {
        // Si se abrió desde una app empaquetada (MSIX), Windows redirige %LOCALAPPDATA% a
        // Packages\<app>\LocalCache\Local y las reglas guardan esa ruta real: se comparan sin ella.
        return "$ErrorActionPreference = 'SilentlyContinue'\n"
                + "function N($s) { ($s -replace '(?i)\\\\appdata\\\\local\\\\packages\\\\[^\\\\]+\\\\localcache\\\\local\\\\',"
                + " '\\appdata\\local\\').ToLowerInvariant() }\n"
                + "$p = N '" + quote(program) + "'\n"
                + "Get-NetConnectionProfile | ForEach-Object { 'CAT ' + $_.NetworkCategory }\n"
                + "Get-NetFirewallApplicationFilter | Where-Object { (N $_.Program) -eq $p } | ForEach-Object {\n"
                + "  $r = $_ | Get-NetFirewallRule; $f = $r | Get-NetFirewallPortFilter\n"
                + "  'RULE|' + $r.Direction + '|' + $r.Action + '|' + $r.Enabled + '|' + $r.Profile + '|' + $f.Protocol\n"
                + "}\n";
    }

    static String allowScript(String program, Collection<String> profiles) {
        return "$ErrorActionPreference = 'Stop'\n"
                + "$p = '" + quote(program) + "'\n"
                + "Get-NetFirewallRule -DisplayName '" + RULE_NAME + "' -ErrorAction SilentlyContinue | Remove-NetFirewallRule\n"
                + "Get-NetFirewallApplicationFilter | Where-Object { $_.Program -ieq $p } | Get-NetFirewallRule |"
                + " Where-Object { $_.Action -eq 'Block' } | Remove-NetFirewallRule\n"
                + "New-NetFirewallRule -DisplayName '" + RULE_NAME + "' -Description 'Permite que el telefono controle"
                + " este PC con RyuClick por la red local' -Direction Inbound -Action Allow -Program $p"
                + " -Protocol UDP -Profile " + String.join(",", profiles) + " | Out-Null\n";
    }

    private static String quote(String s) {
        return s.replace("'", "''");
    }

    private static String encode(String script) {
        return Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
    }

    private static String runPowerShell(String script, int timeoutSeconds) throws IOException {
        Process p = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy",
                "Bypass", "-EncodedCommand", encode(script))
                .redirectErrorStream(true)
                .start();
        p.getOutputStream().close();
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (InputStream in = p.getInputStream()) {
            in.transferTo(buffer);
            if (!p.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                throw new IOException("PowerShell no respondió");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            p.destroyForcibly();
            throw new IOException("interrumpido", e);
        }
        if (p.exitValue() != 0) {
            throw new IOException("PowerShell terminó con código " + p.exitValue());
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }
}
