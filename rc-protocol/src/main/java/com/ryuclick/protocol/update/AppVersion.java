package com.ryuclick.protocol.update;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Versión semántica X.Y.Z de RyuClick. Acepta el prefijo "v" de las etiquetas de GitHub
 * (v0.2.0) y descarta sufijos de compilación o preversión (0.2.0-beta cuenta como 0.2.0).
 */
public final class AppVersion implements Comparable<AppVersion> {

    private static final Pattern FORMAT = Pattern.compile("^[vV]?(\\d{1,6})\\.(\\d{1,6})(?:\\.(\\d{1,6}))?(?:[-+].*)?$");

    private final int major;
    private final int minor;
    private final int patch;

    public AppVersion(int major, int minor, int patch) {
        if (major < 0 || minor < 0 || patch < 0) {
            throw new IllegalArgumentException("versión negativa");
        }
        this.major = major;
        this.minor = minor;
        this.patch = patch;
    }

    /** @throws IllegalArgumentException si el texto no es una versión X.Y[.Z] */
    public static AppVersion parse(String text) {
        Matcher m = text == null ? null : FORMAT.matcher(text.trim());
        if (m == null || !m.matches()) {
            throw new IllegalArgumentException("versión inválida: " + text);
        }
        return new AppVersion(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)),
                m.group(3) == null ? 0 : Integer.parseInt(m.group(3)));
    }

    public boolean isNewerThan(AppVersion other) {
        return compareTo(other) > 0;
    }

    @Override
    public int compareTo(AppVersion o) {
        if (major != o.major) {
            return Integer.compare(major, o.major);
        }
        if (minor != o.minor) {
            return Integer.compare(minor, o.minor);
        }
        return Integer.compare(patch, o.patch);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof AppVersion v && compareTo(v) == 0;
    }

    @Override
    public int hashCode() {
        return (major * 1000 + minor) * 1000 + patch;
    }

    @Override
    public String toString() {
        return major + "." + minor + "." + patch;
    }
}
