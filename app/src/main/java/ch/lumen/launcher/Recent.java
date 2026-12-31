package ch.lumen.launcher;

import java.util.ArrayList;
import java.util.List;

/** Zuletzt über Lumen geöffnete Apps, neueste zuerst. Reine Logik, ohne Android testbar. */
final class Recent {
    /** Etwas mehr als eine Reihe, falls eine davon inzwischen versteckt oder deinstalliert ist. */
    static final int KEEP = 12;

    private Recent() {
    }

    static List<String> parse(String stored) {
        List<String> out = new ArrayList<>();
        for (String s : stored.split("\n")) if (!s.isEmpty()) out.add(s);
        return out;
    }

    static String opened(String stored, String key) {
        List<String> l = parse(stored);
        l.remove(key);
        l.add(0, key);
        return String.join("\n", l.subList(0, Math.min(KEEP, l.size())));
    }

    static String without(String stored, String key) {
        List<String> l = parse(stored);
        l.remove(key);
        return String.join("\n", l);
    }
}
