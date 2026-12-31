package ch.lumen.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Alle Einstellungen, nur lokal auf dem Gerät. */
final class Prefs {
    static final int[] ACCENTS = {
            0xFF4CC3E0, 0xFF1E88E5, 0xFF3F51B5, 0xFF7E57C2, 0xFFAB47BC, 0xFFEC407A,
            0xFFE53935, 0xFFFF7043, 0xFFFB8C00, 0xFFF2A93B, 0xFFFDD835, 0xFFC0CA33,
            0xFF7CB342, 0xFF43A047, 0xFF26A69A, 0xFF00897B, 0xFF8D6E63, 0xFF90A4AE};
    static final String[] ACCENT_NAMES = {
            "Lumen-Türkis", "Blau", "Indigo", "Violett", "Lila", "Pink",
            "Rot", "Koralle", "Orange", "Bernstein", "Gelb", "Limette",
            "Hellgrün", "Grün", "Mint", "Petrol", "Braun", "Schiefer"};

    static final int ICON_MONO = 0, ICON_ACCENT = 1, ICON_COLOR = 2;
    static final String[] ICON_NAMES = {"Einfarbig", "Akzentfarbe", "Original"};

    final SharedPreferences sp;

    Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("launcher", Context.MODE_PRIVATE);
    }

    int accent() { return sp.getInt("accent", ACCENTS[0]); }
    void accent(int v) { sp.edit().putInt("accent", v).apply(); }

    int icons() { return sp.getInt("icons", ICON_MONO); }
    void icons(int v) { sp.edit().putInt("icons", v).apply(); }

    boolean labels() { return sp.getBoolean("labels", true); }
    void labels(boolean v) { sp.edit().putBoolean("labels", v).apply(); }

    /** Eigenes Hintergrundbild (abgedunkelt) oder ruhige dunkle Fläche. */
    boolean wallpaper() { return sp.getBoolean("wallpaper", true); }
    void wallpaper(boolean v) { sp.edit().putBoolean("wallpaper", v).apply(); }

    /** Abdunkelung in Prozent. */
    int dim() { return sp.getInt("dim", 60); }
    void dim(int v) { sp.edit().putInt("dim", v).apply(); }

    /** Spalten, Zeilen und Plätze in der Leiste; Auswahl in den Einstellungen. */
    static final int[] COLS = {3, 4, 5, 6}, ROWS = {4, 5, 6, 7, 8}, DOCK = {3, 4, 5, 6};

    int cols() { return sp.getInt("cols", 4); }
    void cols(int v) { sp.edit().putInt("cols", v).apply(); }

    int rows() { return sp.getInt("rows", 6); }
    void rows(int v) { sp.edit().putInt("rows", v).apply(); }

    int dock() { return sp.getInt("dock", 4); }
    void dock(int v) { sp.edit().putInt("dock", v).apply(); }

    boolean byCategory() { return sp.getBoolean("by_category", false); }
    void byCategory(boolean v) { sp.edit().putBoolean("by_category", v).apply(); }

    boolean keyboard() { return sp.getBoolean("keyboard", false); }
    void keyboard(boolean v) { sp.edit().putBoolean("keyboard", v).apply(); }

    /** Reihe der zuletzt geöffneten Apps in der App-Liste; ausgeschaltet wird auch nichts gemerkt. */
    boolean recents() { return sp.getBoolean("recents", true); }
    void recents(boolean v) {
        SharedPreferences.Editor e = sp.edit().putBoolean("recents", v);
        if (!v) e.remove("recent");
        e.apply();
    }

    List<String> recent() { return recents() ? Recent.parse(sp.getString("recent", "")) : new ArrayList<>(); }
    void opened(String key) {
        if (recents()) sp.edit().putString("recent", Recent.opened(sp.getString("recent", ""), key)).apply();
    }
    void forget(String key) { sp.edit().putString("recent", Recent.without(sp.getString("recent", ""), key)).apply(); }

    /** null = erster Start. */
    String grid() { return sp.getString("grid", null); }
    void grid(String v) { sp.edit().putString("grid", v).apply(); }

    /** Selbst gewählte Kategorie oder -1. */
    int category(String pkg) {
        int c = sp.getInt("cat_" + pkg, -1);
        return c < Categories.NAMES.length ? c : -1;
    }
    void category(String pkg, int c) {
        if (c < 0) sp.edit().remove("cat_" + pkg).apply();
        else sp.edit().putInt("cat_" + pkg, c).apply();
    }

    /** Versteckte und gesperrte Apps als „Paket#Profil“, damit Updates nichts wieder aufdecken. */
    Set<String> hidden() { return new HashSet<>(sp.getStringSet("hidden", Collections.emptySet())); }
    void hidden(Set<String> v) { sp.edit().putStringSet("hidden", v).apply(); }

    Set<String> locked() { return new HashSet<>(sp.getStringSet("locked", Collections.emptySet())); }
    void locked(Set<String> v) { sp.edit().putStringSet("locked", v).apply(); }

    /** Apps, die trotz einfarbigem Stil ihr buntes Symbol behalten. */
    Set<String> original() { return new HashSet<>(sp.getStringSet("original", Collections.emptySet())); }
    void original(Set<String> v) { sp.edit().putStringSet("original", v).apply(); }

    // ------------------------------------------------------------ Backup

    private static final String[] FLAGS = {"labels", "wallpaper", "by_category", "keyboard", "recents"};

    /** Ohne {@code secrets} verrät das Backup weder versteckte noch gesperrte Apps. */
    Map<String, String> export(boolean secrets) {
        Map<String, String> m = new HashMap<>();
        m.put("accent", String.valueOf(accent()));
        m.put("icons", String.valueOf(icons()));
        m.put("dim", String.valueOf(dim()));
        m.put("cols", String.valueOf(cols()));
        m.put("rows", String.valueOf(rows()));
        m.put("dock", String.valueOf(dock()));
        m.put("labels", String.valueOf(labels()));
        m.put("wallpaper", String.valueOf(wallpaper()));
        m.put("by_category", String.valueOf(byCategory()));
        m.put("keyboard", String.valueOf(keyboard()));
        m.put("recents", String.valueOf(recents())); // nur der Schalter, nie die Liste selbst
        Set<String> hidden = hidden(), original = original();
        Set<String> hiddenPkgs = new HashSet<>();
        for (String h : hidden) hiddenPkgs.add(h.substring(0, Math.max(0, h.lastIndexOf('#'))));
        for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
            if (!e.getKey().startsWith("cat_") || !(e.getValue() instanceof Integer)) continue;
            if (secrets || !hiddenPkgs.contains(e.getKey().substring(4))) m.put(e.getKey(), String.valueOf(e.getValue()));
        }
        if (!secrets) original.removeAll(hidden);
        m.put("original", String.join("\n", original));
        if (grid() != null) m.put("grid", Grid.parse(grid()).withoutWidgets().save());
        if (secrets) {
            m.put("hidden", String.join("\n", hidden));
            m.put("locked", String.join("\n", locked()));
        }
        return m;
    }

    /**
     * Übernimmt nur Bekanntes und Gültiges. Versteckte und gesperrte Apps kommen dazu, aber es wird
     * nie etwas aufgedeckt oder entsperrt. Vorhandene Widgets bleiben.
     */
    void restore(Map<String, String> m) {
        SharedPreferences.Editor e = sp.edit();
        Integer v = number(m, "accent");
        if (v != null) e.putInt("accent", v | 0xFF000000);
        v = number(m, "icons");
        if (v != null && v >= 0 && v < ICON_NAMES.length) e.putInt("icons", v);
        v = number(m, "dim");
        if (v != null && v >= 0 && v <= 90) e.putInt("dim", v);
        oneOf(e, m, "cols", COLS);
        oneOf(e, m, "rows", ROWS);
        oneOf(e, m, "dock", DOCK);
        for (String f : FLAGS) if (m.containsKey(f)) e.putBoolean(f, Boolean.parseBoolean(m.get(f)));
        for (String k : m.keySet()) {
            v = k.startsWith("cat_") ? number(m, k) : null;
            if (v != null && v >= 0 && v < Categories.NAMES.length) e.putInt(k, v);
        }
        if (m.containsKey("original")) e.putStringSet("original", set(m, "original"));
        for (String k : new String[]{"hidden", "locked"}) {
            Set<String> all = set(m, k);
            all.addAll(sp.getStringSet(k, Collections.emptySet()));
            e.putStringSet(k, all);
        }
        Grid g = Grid.parse(m.get("grid"));
        if (!g.items.isEmpty()) {
            g = g.withoutWidgets();
            g.keepWidgets(Grid.parse(grid()));
            e.putString("grid", g.save());
        }
        e.putInt("restored", sp.getInt("restored", 0) + 1);
        e.apply();
    }

    private static Integer number(Map<String, String> m, String k) {
        try {
            return m.containsKey(k) ? Integer.valueOf(m.get(k)) : null;
        } catch (NumberFormatException x) {
            return null;
        }
    }

    private static void oneOf(SharedPreferences.Editor e, Map<String, String> m, String k, int[] allowed) {
        Integer v = number(m, k);
        for (int a : allowed) if (v != null && v == a) e.putInt(k, v);
    }

    private static Set<String> set(Map<String, String> m, String k) {
        Set<String> s = new HashSet<>();
        for (String x : m.getOrDefault(k, "").split("\n")) if (!x.isEmpty()) s.add(x);
        return s;
    }

    /** Ändert sich, sobald etwas am Aussehen geändert wurde. */
    String look() {
        return accent() + "/" + icons() + "/" + labels() + "/" + wallpaper() + "/" + dim()
                + "/" + sp.getInt("restored", 0) + "/" + cols() + "/" + rows() + "/" + dock() + "/" + byCategory()
                + "/" + recents();
    }
}
