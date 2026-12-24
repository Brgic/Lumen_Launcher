package ch.lumen.launcher;

import java.text.Normalizer;
import java.util.Locale;

/** App-Suche, rein lokal. Akzente (č, ć, š, ž, đ, ä, é …) spielen beim Tippen keine Rolle. */
final class Search {
    static final int NONE = 99;

    private Search() {
    }

    static String norm(String s) {
        String n = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        StringBuilder sb = new StringBuilder(n.length());
        for (int i = 0; i < n.length(); i++) {
            char c = n.charAt(i);
            if (Character.getType(c) == Character.NON_SPACING_MARK) continue;
            if (c == 'đ') sb.append('d');
            else if (c == 'ß') sb.append("ss");
            else if (c == 'ø') sb.append('o');
            else if (c == 'ł') sb.append('l');
            else sb.append(Character.isLetterOrDigit(c) ? c : ' ');
        }
        return sb.toString().trim();
    }

    /** Kleiner ist besser; NONE = kein Treffer. Beide Texte schon mit {@link #norm} vorbereitet. */
    static int score(String label, String q) {
        if (q.isEmpty()) return 0;
        if (label.startsWith(q)) return 0;
        String[] words = label.split(" +");
        for (String w : words) if (w.startsWith(q)) return 1;
        String flat = label.replace(" ", ""), fq = q.replace(" ", "");
        if (flat.startsWith(fq)) return 1;
        StringBuilder ini = new StringBuilder();
        for (String w : words) if (!w.isEmpty()) ini.append(w.charAt(0));
        if (fq.length() >= 2 && ini.toString().startsWith(fq)) return 2;
        if (flat.contains(fq)) return 3;
        if (fq.length() >= 4) {
            for (String w : words) if (nearPrefix(w, fq)) return 4;
            if (nearPrefix(flat, fq)) return 4;
        }
        return NONE;
    }

    /** Beginnt {@code w} bis auf einen Tippfehler (falsch, zu viel, zu wenig, vertauscht) mit {@code q}? */
    private static boolean nearPrefix(String w, String q) {
        int i = 0;
        while (i < q.length() && i < w.length() && q.charAt(i) == w.charAt(i)) i++;
        if (i == 0) return false; // erster Buchstabe muss stimmen, sonst zu viele Zufallstreffer
        if (i == q.length()) return true;
        String rest = q.substring(i + 1);
        if (i < w.length() && w.startsWith(rest, i + 1)) return true;
        if (w.startsWith(rest, i)) return true;
        if (w.startsWith(q.substring(i), i + 1)) return true;
        return i + 1 < q.length() && i + 1 < w.length() && q.charAt(i) == w.charAt(i + 1)
                && q.charAt(i + 1) == w.charAt(i) && w.startsWith(q.substring(i + 2), i + 2);
    }
}
