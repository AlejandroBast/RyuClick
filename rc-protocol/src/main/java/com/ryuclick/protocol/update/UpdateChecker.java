package com.ryuclick.protocol.update;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Consulta la última Release publicada del repositorio oficial en GitHub.
 *
 * <ul>
 *   <li>Solo hace un GET de lectura; no envía datos del usuario ni del uso (RNF-005).
 *   <li>Solo cuentan las Releases con etiqueta vX.Y.Z; GitHub ya excluye borradores y preversiones
 *       en {@code /releases/latest}.
 *   <li>Solo se aceptan enlaces del propio repositorio, para no abrir páginas de terceros aunque la
 *       respuesta estuviera manipulada.
 *   <li>Sin Internet lanza {@link IOException}: quien llama lo ignora; RyuClick sigue funcionando por la
 *       red local (RNF-001).
 * </ul>
 *
 * <p>Usa {@link HttpURLConnection} para funcionar igual en Windows y en Android.
 */
public final class UpdateChecker {

    public static final String REPOSITORY = "AlejandroBast/RyuClick";
    public static final String DEFAULT_API = "https://api.github.com/repos/" + REPOSITORY + "/releases/latest";
    /** Prefijo obligatorio de cualquier enlace que se muestre al usuario. */
    public static final String TRUSTED_PAGE_PREFIX = "https://github.com/" + REPOSITORY + "/";

    private static final int TIMEOUT_MS = 10_000;
    private static final int MAX_BODY_BYTES = 512 * 1024;

    private final String apiUrl;
    private final String userAgent;

    /** @param appName nombre genérico para el User-Agent, por ejemplo "RyuClick-Desktop" */
    public UpdateChecker(String appName, AppVersion current) {
        this(DEFAULT_API, appName, current);
    }

    UpdateChecker(String apiUrl, String appName, AppVersion current) {
        this.apiUrl = apiUrl;
        this.userAgent = appName + "/" + current;
    }

    /**
     * Última Release publicada, o vacío si el repositorio aún no tiene ninguna.
     *
     * @throws IOException si no hay red, GitHub no responde o la respuesta no es válida
     */
    public Optional<ReleaseInfo> latestRelease() throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(apiUrl).openConnection();
        try {
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent", userAgent);
            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return Optional.empty();
            }
            if (code != HttpURLConnection.HTTP_OK) {
                throw new IOException("GitHub respondió " + code);
            }
            try (InputStream in = conn.getInputStream()) {
                return Optional.of(parse(readLimited(in)));
            }
        } finally {
            conn.disconnect();
        }
    }

    /** La release si es más nueva que la versión instalada. */
    public Optional<ReleaseInfo> newerThan(AppVersion current) throws IOException {
        return latestRelease().filter(r -> r.version().isNewerThan(current));
    }

    /** Extrae los campos necesarios del JSON de GitHub sin librerías externas. */
    static ReleaseInfo parse(String json) throws IOException {
        String tag = stringField(json, "tag_name");
        String url = stringField(json, "html_url");
        String name = stringFieldOrNull(json, "name");
        AppVersion version;
        try {
            version = AppVersion.parse(tag);
        } catch (IllegalArgumentException e) {
            throw new IOException("la etiqueta " + tag + " no es una versión vX.Y.Z");
        }
        if (!url.startsWith(TRUSTED_PAGE_PREFIX)) {
            throw new IOException("enlace de release fuera del repositorio oficial");
        }
        return new ReleaseInfo(version, name == null || name.isBlank() ? tag : name, url);
    }

    private static String stringField(String json, String field) throws IOException {
        String value = stringFieldOrNull(json, field);
        if (value == null) {
            throw new IOException("falta el campo " + field);
        }
        return value;
    }

    private static String stringFieldOrNull(String json, String field) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(json);
        return m.find() ? unescape(m.group(1)) : null;
    }

    private static String unescape(String s) {
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\' || i + 1 >= s.length()) {
                out.append(c);
                continue;
            }
            char n = s.charAt(++i);
            switch (n) {
                case 'n':
                    out.append('\n');
                    break;
                case 't':
                    out.append('\t');
                    break;
                case 'u':
                    if (i + 4 < s.length()) {
                        out.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16));
                        i += 4;
                    }
                    break;
                default:
                    out.append(n);
            }
        }
        return out.toString();
    }

    private static String readLimited(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            if (out.size() > MAX_BODY_BYTES) {
                throw new IOException("respuesta demasiado grande");
            }
        }
        return out.toString(StandardCharsets.UTF_8.name());
    }
}
