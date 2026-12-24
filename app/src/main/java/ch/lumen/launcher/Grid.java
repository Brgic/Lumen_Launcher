package ch.lumen.launcher;

import java.util.ArrayList;
import java.util.List;

/**
 * Aufteilung der Startseiten und der Leiste. Reine Logik ohne Android, darum direkt testbar.
 * Elemente haben Spalte, Zeile und Grösse; so passen später auch Widgets und Ordner hinein.
 */
final class Grid {
    static final int COLS = 4, ROWS = 6, DOCK_SLOTS = 4;
    static final int DOCK = -1;
    static final int APP = 0, CLOCK = 1;

    static final class Item {
        final int kind;
        String ref;
        int page, col, row, w, h;

        Item(int kind, String ref, int page, int col, int row, int w, int h) {
            this.kind = kind;
            this.ref = ref;
            this.page = page;
            this.col = col;
            this.row = row;
            this.w = w;
            this.h = h;
        }
    }

    final List<Item> items = new ArrayList<>();

    /** Mindestens eine Seite. */
    int pages() {
        int n = 1;
        for (Item i : items) n = Math.max(n, i.page + 1);
        return n;
    }

    Item at(int page, int col, int row) {
        for (Item i : items) {
            if (i.page == page && col >= i.col && col < i.col + i.w && row >= i.row && row < i.row + i.h) return i;
        }
        return null;
    }

    /** Passt etwas der Grösse w×h dorthin? {@code self} zählt nicht als Hindernis. */
    boolean fits(Item self, int page, int col, int row, int w, int h) {
        if (col < 0 || row < 0) return false;
        if (page == DOCK) {
            if (w != 1 || h != 1 || row != 0 || col >= DOCK_SLOTS) return false;
        } else if (page < 0 || col + w > COLS || row + h > ROWS) {
            return false;
        }
        for (int c = col; c < col + w; c++) {
            for (int r = row; r < row + h; r++) {
                Item o = at(page, c, r);
                if (o != null && o != self) return false;
            }
        }
        return true;
    }

    /** Fügt eine App auf dem ersten freien Platz ab {@code fromPage} hinzu, nötigenfalls auf einer neuen Seite. */
    Item addApp(String ref, int fromPage) {
        for (int p = Math.max(0, fromPage); ; p++) {
            for (int r = 0; r < ROWS; r++) {
                for (int c = 0; c < COLS; c++) {
                    if (fits(null, p, c, r, 1, 1)) return put(new Item(APP, ref, p, c, r, 1, 1));
                }
            }
        }
    }

    /** null, wenn die Leiste voll ist. */
    Item addDock(String ref) {
        for (int c = 0; c < DOCK_SLOTS; c++) {
            if (fits(null, DOCK, c, 0, 1, 1)) return put(new Item(APP, ref, DOCK, c, 0, 1, 1));
        }
        return null;
    }

    Item put(Item i) {
        items.add(i);
        return i;
    }

    boolean contains(String ref) {
        for (Item i : items) if (i.kind == APP && i.ref.equals(ref)) return true;
        return false;
    }

    /** Verschiebt; liegt dort eine einzelne App, tauschen beide den Platz. false = geht nicht. */
    boolean move(Item i, int page, int col, int row) {
        if (fits(i, page, col, row, i.w, i.h)) {
            i.page = page;
            i.col = col;
            i.row = row;
            return true;
        }
        Item o = at(page, col, row);
        if (o == null || o == i || i.w != 1 || i.h != 1 || o.w != 1 || o.h != 1) return false;
        if (o.kind != APP && i.page == DOCK) return false;
        int p = i.page, c = i.col, r = i.row;
        i.page = o.page;
        i.col = o.col;
        i.row = o.row;
        o.page = p;
        o.col = c;
        o.row = r;
        return true;
    }

    /** Leere Seiten schliessen, damit beim Wischen keine Lücken bleiben. */
    void closeEmptyPages() {
        for (int p = pages() - 1; p >= 0; p--) {
            boolean used = false;
            for (Item i : items) if (i.page == p) used = true;
            if (used) continue;
            for (Item i : items) if (i.page > p) i.page--;
        }
    }

    String save() {
        StringBuilder sb = new StringBuilder("1\n");
        for (Item i : items) {
            sb.append(i.kind).append(' ').append(i.page).append(' ').append(i.col).append(' ').append(i.row)
                    .append(' ').append(i.w).append(' ').append(i.h).append(' ').append(i.ref).append('\n');
        }
        return sb.toString();
    }

    /** Beschädigte oder überlappende Zeilen werden übersprungen, statt den Start zu verhindern. */
    static Grid parse(String s) {
        Grid g = new Grid();
        if (s == null) return g;
        String[] lines = s.split("\n");
        for (int n = 1; n < lines.length; n++) {
            String[] f = lines[n].split(" ", 7);
            if (f.length < 7) continue;
            try {
                Item i = new Item(Integer.parseInt(f[0]), f[6], Integer.parseInt(f[1]), Integer.parseInt(f[2]),
                        Integer.parseInt(f[3]), Integer.parseInt(f[4]), Integer.parseInt(f[5]));
                if (i.kind != APP && i.kind != CLOCK) continue;
                if (i.w < 1 || i.h < 1 || i.page > 50) continue;
                if (g.fits(null, i.page, i.col, i.row, i.w, i.h)) g.items.add(i);
            } catch (NumberFormatException ignored) {
            }
        }
        return g;
    }
}
