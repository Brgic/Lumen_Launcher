package ch.lumen.launcher;

import java.util.ArrayList;
import java.util.List;

/**
 * Aufteilung der Startseiten und der Leiste. Reine Logik ohne Android, darum direkt testbar.
 * Elemente haben Spalte, Zeile und Grösse; so passen später auch Widgets und Ordner hinein.
 */
final class Grid {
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

    int cols = 4, rows = 6, dockSlots = 4;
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
            if (w != 1 || h != 1 || row != 0 || col >= dockSlots) return false;
        } else if (page < 0 || col + w > cols || row + h > rows) {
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
        return place(new Item(APP, ref, 0, 0, 0, 1, 1), fromPage);
    }

    /** Uhr über die ganze Breite. */
    Item addClock(int fromPage) {
        return place(new Item(CLOCK, "-", 0, 0, 0, cols, 2), fromPage);
    }

    private Item place(Item i, int fromPage) {
        for (int p = Math.max(0, fromPage); ; p++) {
            for (int r = 0; r + i.h <= rows; r++) {
                for (int c = 0; c + i.w <= cols; c++) {
                    if (!fits(null, p, c, r, i.w, i.h)) continue;
                    i.page = p;
                    i.col = c;
                    i.row = r;
                    return put(i);
                }
            }
        }
    }

    /**
     * Neues Raster. Was passt, bleibt an seinem Platz; der Rest rückt auf freie Plätze ab derselben Seite,
     * überzählige Apps aus der Leiste kommen auf die Startseiten. Es geht nichts verloren.
     */
    void resize(int newCols, int newRows, int newDock) {
        if (newCols == cols && newRows == rows && newDock == dockSlots) return;
        int oldCols = cols;
        cols = newCols;
        rows = newRows;
        dockSlots = newDock;
        List<Item> old = new ArrayList<>(items), homeless = new ArrayList<>();
        items.clear();
        for (Item i : old) { // Grosses zuerst, sonst verbauen einzelne Apps den Platz
            if (i.w == 1 && i.h == 1) continue;
            i.w = i.w == oldCols ? cols : Math.min(i.w, cols);
            i.h = Math.min(i.h, rows);
            i.col = Math.min(i.col, cols - i.w);
            if (fits(null, i.page, i.col, i.row, i.w, i.h)) items.add(i);
            else place(i, i.page);
        }
        for (Item i : old) {
            if (items.contains(i)) continue;
            if (fits(null, i.page, i.col, i.row, 1, 1)) items.add(i);
            else homeless.add(i);
        }
        homeless.sort((a, b) -> a.page != b.page ? a.page - b.page : a.row != b.row ? a.row - b.row : a.col - b.col);
        for (Item i : homeless) place(i, i.page);
        closeEmptyPages();
    }

    /** null, wenn die Leiste voll ist. */
    Item addDock(String ref) {
        for (int c = 0; c < dockSlots; c++) {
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
        StringBuilder sb = new StringBuilder("2 " + cols + " " + rows + " " + dockSlots + "\n");
        for (Item i : items) {
            sb.append(i.kind).append(' ').append(i.page).append(' ').append(i.col).append(' ').append(i.row)
                    .append(' ').append(i.w).append(' ').append(i.h).append(' ').append(i.ref).append('\n');
        }
        return sb.toString();
    }

    private static int limit(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    /** Beschädigte oder überlappende Zeilen werden übersprungen, statt den Start zu verhindern. */
    static Grid parse(String s) {
        Grid g = new Grid();
        if (s == null) return g;
        String[] lines = s.split("\n");
        String[] head = lines[0].split(" ");
        if (head.length == 4) { // Version 1 hatte immer 4 × 6 und 4 Plätze in der Leiste
            try {
                g.cols = limit(Integer.parseInt(head[1]), 1, 12);
                g.rows = limit(Integer.parseInt(head[2]), 2, 16);
                g.dockSlots = limit(Integer.parseInt(head[3]), 1, 12);
            } catch (NumberFormatException ignored) {
            }
        }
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
