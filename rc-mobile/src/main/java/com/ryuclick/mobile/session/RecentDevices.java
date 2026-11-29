package com.ryuclick.mobile.session;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

/**
 * Historial de PC vinculados: solo nombre, IP, fecha y favorito. Nunca guarda claves: para volver
 * a conectar hace falta un QR nuevo (RF-020; reconectar sin QR queda fuera del MVP).
 */
public final class RecentDevices {

    /** Un PC del historial. */
    public static final class Entry {
        public final String name;
        public final String host;
        public final long lastConnectedMs;
        public final boolean favorite;

        Entry(String name, String host, long lastConnectedMs, boolean favorite) {
            this.name = name;
            this.host = host;
            this.lastConnectedMs = lastConnectedMs;
            this.favorite = favorite;
        }
    }

    private static final String PREFS = "recent_devices";
    private static final String KEY = "entries";
    private static final int MAX = 5;
    private static final String SEP = "\u001F";

    private final SharedPreferences prefs;

    public RecentDevices(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Favoritos primero y después los más recientes. */
    public List<Entry> list() {
        List<Entry> out = new ArrayList<>();
        String raw = prefs.getString(KEY, "");
        for (String line : raw.split("\n")) {
            String[] f = line.split(SEP, -1);
            if (f.length == 4) {
                try {
                    out.add(new Entry(f[0], f[1], Long.parseLong(f[2]), Boolean.parseBoolean(f[3])));
                } catch (NumberFormatException ignored) {
                    // Línea dañada: se ignora.
                }
            }
        }
        out.sort((a, b) -> a.favorite != b.favorite
                ? (a.favorite ? -1 : 1)
                : Long.compare(b.lastConnectedMs, a.lastConnectedMs));
        return out;
    }

    public void recordConnection(String name, String host, long nowMs) {
        List<Entry> entries = list();
        boolean favorite = false;
        for (int i = entries.size() - 1; i >= 0; i--) {
            if (entries.get(i).name.equals(name)) {
                favorite = entries.get(i).favorite;
                entries.remove(i);
            }
        }
        entries.add(0, new Entry(name, host, nowMs, favorite));
        save(entries);
    }

    public void toggleFavorite(String name) {
        List<Entry> entries = list();
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            if (e.name.equals(name)) {
                entries.set(i, new Entry(e.name, e.host, e.lastConnectedMs, !e.favorite));
            }
        }
        save(entries);
    }

    public void clear() {
        prefs.edit().remove(KEY).apply();
    }

    private void save(List<Entry> entries) {
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (Entry e : entries) {
            if (count++ == MAX) {
                break;
            }
            sb.append(clean(e.name)).append(SEP).append(clean(e.host)).append(SEP)
                    .append(e.lastConnectedMs).append(SEP).append(e.favorite).append('\n');
        }
        prefs.edit().putString(KEY, sb.toString()).apply();
    }

    private static String clean(String s) {
        return s.replace("\n", " ").replace(SEP, " ");
    }
}
