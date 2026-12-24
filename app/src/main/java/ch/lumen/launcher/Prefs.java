package ch.lumen.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collections;
import java.util.HashSet;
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

    /** Ändert sich, sobald etwas am Aussehen geändert wurde. */
    String look() {
        return accent() + "/" + icons() + "/" + labels() + "/" + wallpaper() + "/" + dim()
                + "/" + cols() + "/" + rows() + "/" + dock() + "/" + byCategory();
    }
}
