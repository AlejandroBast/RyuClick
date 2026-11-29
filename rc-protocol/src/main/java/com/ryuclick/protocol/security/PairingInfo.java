package com.ryuclick.protocol.security;

import com.ryuclick.protocol.ProtocolVersion;
import com.ryuclick.protocol.validation.IncompatibleVersionException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * Datos de vinculación que el receptor muestra en el QR y el teléfono lee (RF-001, RF-002).
 *
 * <p>Formato: {@code ryuclick://pair?v=1&h=<ip>&p=<puerto>&s=<sessionId hex>&k=<clave base64url>}
 *
 * <p>{@link #toString()} no muestra la clave para que no termine en logs.
 */
public final class PairingInfo {

    public static final String SCHEME = "ryuclick";
    private static final String PATH_HOST = "pair";

    private final String host;
    private final int port;
    private final int sessionId;
    private final byte[] key;

    public PairingInfo(String host, int port, int sessionId, byte[] key) {
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("host obligatorio");
        }
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("puerto fuera de rango: " + port);
        }
        if (key == null || key.length != PairingKey.LENGTH) {
            throw new IllegalArgumentException("la clave debe tener " + PairingKey.LENGTH + " bytes");
        }
        this.host = host;
        this.port = port;
        this.sessionId = sessionId;
        this.key = key.clone();
    }

    public String host() {
        return host;
    }

    public int port() {
        return port;
    }

    public int sessionId() {
        return sessionId;
    }

    /** Copia de la clave. Quien la reciba debe borrarla cuando termine. */
    public byte[] key() {
        return key.clone();
    }

    /** Texto que se codifica en el QR. */
    public String toUri() {
        return SCHEME + "://" + PATH_HOST
                + "?v=" + ProtocolVersion.CURRENT
                + "&h=" + host
                + "&p=" + port
                + "&s=" + Integer.toHexString(sessionId)
                + "&k=" + Base64.getUrlEncoder().withoutPadding().encodeToString(key);
    }

    /**
     * Lee el texto de un QR. Lanza {@link IllegalArgumentException} con un mensaje comprensible si no
     * es un QR de RyuClick o le falta algún dato.
     *
     * @throws IncompatibleVersionException si el QR es de otra versión
     */
    public static PairingInfo parse(String text)
            throws IncompatibleVersionException {
        URI uri;
        try {
            uri = new URI(text);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("el código no es un QR de RyuClick");
        }
        if (!SCHEME.equals(uri.getScheme()) || !PATH_HOST.equals(uri.getHost()) || uri.getRawQuery() == null) {
            throw new IllegalArgumentException("el código no es un QR de RyuClick");
        }
        Map<String, String> params = new HashMap<>();
        for (String pair : uri.getRawQuery().split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                params.put(pair.substring(0, eq), pair.substring(eq + 1));
            }
        }
        int version = parseInt(params, "v", 10);
        if (!ProtocolVersion.isCompatible(version)) {
            throw new IncompatibleVersionException(version, ProtocolVersion.CURRENT);
        }
        String host = require(params, "h");
        int port = parseInt(params, "p", 10);
        int sessionId = Integer.parseUnsignedInt(require(params, "s"), 16);
        byte[] key;
        try {
            key = Base64.getUrlDecoder().decode(require(params, "k"));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("clave del QR inválida");
        }
        try {
            return new PairingInfo(host, port, sessionId, key);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    private static String require(Map<String, String> params, String name) {
        String value = params.get(name);
        if (value == null || value.isEmpty()) {
            throw new IllegalArgumentException("al QR le falta el dato '" + name + "'");
        }
        return value;
    }

    private static int parseInt(Map<String, String> params, String name, int radix) {
        try {
            return Integer.parseInt(require(params, name), radix);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("dato '" + name + "' del QR inválido");
        }
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof PairingInfo)) {
            return false;
        }
        PairingInfo other = (PairingInfo) o;
        return port == other.port && sessionId == other.sessionId
                && host.equals(other.host) && Arrays.equals(key, other.key);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * host.hashCode() + port) + sessionId;
    }

    @Override
    public String toString() {
        return "PairingInfo[host=" + host + ", port=" + port + ", sessionId=" + Integer.toHexString(sessionId) + "]";
    }
}
