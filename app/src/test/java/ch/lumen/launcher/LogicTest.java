package ch.lumen.launcher;

import static org.junit.Assert.*;

import org.junit.Test;

public class LogicTest {
    private static int s(String label, String q) {
        return Search.score(Search.norm(label), Search.norm(q));
    }

    @Test
    public void searchIgnoresAccentsAndCase() {
        assertEquals(0, s("Čokolada", "cok"));
        assertEquals(0, s("Đuro", "duro"));
        assertEquals(0, s("Übersetzer", "uber"));
        assertEquals(1, s("Home Assistant", "assi"));
        assertEquals(1, s("CoMaps", "co maps"));
        assertEquals(2, s("Home Assistant", "ha"));
        assertEquals(3, s("WhatsApp", "app"));
    }

    @Test
    public void searchForgivesOneTypo() {
        assertEquals(4, s("WhatsApp", "whatap"));   // fehlt
        assertEquals(4, s("WhatsApp", "whhats"));   // zu viel
        assertEquals(4, s("WhatsApp", "wahtsa"));   // vertauscht
        assertEquals(4, s("Kalender", "kalemder")); // falsch
        assertEquals(Search.NONE, s("Kalender", "kamera"));
        assertEquals(Search.NONE, s("Kalender", "xyz"));
    }

    @Test
    public void symbolsOnlyLabelsAndQueriesDoNotCrash() {
        assertEquals(Search.NONE, s("...", "abc"));
        assertEquals(0, s("Uhr", "!!"));
        assertEquals(Search.NONE, s("", "abcd"));
    }

    @Test
    public void addFillsGapsAndOpensNewPage() {
        Grid g = new Grid();
        g.put(new Grid.Item(Grid.CLOCK, "-", 0, 0, 0, 4, 2));
        Grid.Item first = g.addApp("a", 0);
        assertEquals(2, first.row);
        for (int i = 0; i < 15; i++) g.addApp("x" + i, 0);
        assertEquals(1, g.pages());
        assertEquals(1, g.addApp("neu", 0).page);
        assertEquals(2, g.pages());
    }

    @Test
    public void moveSwapsAppsButNeverOverlaps() {
        Grid g = new Grid();
        Grid.Item clock = g.put(new Grid.Item(Grid.CLOCK, "-", 0, 0, 0, 4, 2));
        Grid.Item a = g.addApp("a", 0), b = g.addApp("b", 0), d = g.addDock("d");
        assertTrue(g.move(a, 0, b.col, b.row));
        assertEquals(1, a.col);
        assertEquals(0, b.col);
        assertTrue(g.move(a, Grid.DOCK, 0, 0));
        assertEquals(Grid.DOCK, a.page);
        assertEquals(0, d.page);
        assertFalse(g.move(a, 0, 0, 0));            // auf die Uhr
        assertFalse(g.move(clock, 0, 0, 1));        // Uhr auf Apps
        assertFalse(g.move(clock, Grid.DOCK, 0, 0));
        assertTrue(g.move(clock, 0, 0, 4));
        assertFalse(g.move(clock, 0, 0, 5));        // ragt hinaus
    }

    @Test
    public void dockIsLimited() {
        Grid g = new Grid();
        for (int i = 0; i < g.dockSlots; i++) assertNotNull(g.addDock("d" + i));
        assertNull(g.addDock("zu viel"));
    }

    @Test
    public void emptyPagesClose() {
        Grid g = new Grid();
        Grid.Item a = g.put(new Grid.Item(Grid.APP, "a", 3, 0, 0, 1, 1));
        g.addDock("d");
        g.closeEmptyPages();
        assertEquals(0, a.page);
        assertEquals(Grid.DOCK, g.items.get(1).page);
    }

    @Test
    public void saveAndLoadRoundTrip() {
        Grid g = new Grid();
        g.put(new Grid.Item(Grid.CLOCK, "-", 0, 0, 0, 4, 2));
        g.addApp("com.x/com.x.Main#0", 0);
        g.addDock("com.y/.Main#10");
        assertEquals(g.save(), Grid.parse(g.save()).save());
    }

    @Test
    public void resizeLosesNothingAndNeverOverlaps() {
        for (int c : Prefs.COLS) for (int r : Prefs.ROWS) for (int d : Prefs.DOCK) {
            Grid g = new Grid();
            g.addClock(0);
            for (int i = 0; i < 40; i++) g.addApp("a" + i, 0);
            for (int i = 0; i < 4; i++) g.addDock("d" + i);
            g.resize(c, r, d);
            assertEquals(45, g.items.size());
            assertEquals(c, g.items.get(0).w);
            for (Grid.Item i : g.items) assertTrue(g.fits(i, i.page, i.col, i.row, i.w, i.h));
            // Laden prüft jede Zeile erneut auf Überlappung
            assertEquals(g.save(), Grid.parse(g.save()).save());
            g.resize(4, 6, 4);
            assertEquals(45, g.items.size());
        }
    }

    @Test
    public void biggerGridKeepsPlaces() {
        Grid g = new Grid();
        Grid.Item clock = g.addClock(0), a = g.addApp("a", 0);
        g.move(a, 0, 3, 5);
        g.resize(5, 7, 5);
        assertEquals(5, clock.w);
        assertEquals(3, a.col);
        assertEquals(5, a.row);
    }

    @Test
    public void versionOneStillLoads() {
        Grid g = Grid.parse("1\n1 0 0 0 4 2 -\n0 0 3 5 1 1 a\n0 -1 3 0 1 1 d\n");
        assertEquals(3, g.items.size());
        assertEquals(4, g.cols);
        assertEquals(6, g.rows);
    }

    @Test
    public void foldersMergeSaveAndDissolve() {
        Grid g = new Grid();
        Grid.Item a = g.addApp("a/x#0", 0), b = g.addApp("b/x#0", 0), c = g.addApp("c/x#0", 0);
        assertFalse(g.merge(a, a, "Nein"));
        assertTrue(g.merge(a, b, "Smart  Home\t\n1"));
        assertEquals(Grid.FOLDER, b.kind);
        assertEquals("Smart Home 1", b.folderName());
        assertEquals(java.util.Arrays.asList("b/x#0", "a/x#0"), b.folderApps());
        assertEquals(2, g.items.size());
        assertTrue(g.merge(c, b, "egal"));
        assertEquals("Smart Home 1", b.folderName());
        assertFalse(Grid.canMerge(b, c));              // Ordner nicht in Ordner
        assertTrue(g.move(b, Grid.DOCK, 0, 0));
        assertEquals(g.save(), Grid.parse(g.save()).save());
        assertEquals(3, Grid.parse(g.save()).items.get(0).folderApps().size());
        g.takeOut(b, "a/x#0", 0);
        assertEquals(2, b.folderApps().size());
        g.takeOut(b, "b/x#0", 0);
        assertEquals(Grid.APP, b.kind);                // einzelne App: kein Ordner mehr
        assertEquals("c/x#0", b.ref);
        assertEquals(3, g.items.size());
    }

    @Test
    public void dissolveKeepsAllApps() {
        Grid g = new Grid();
        g.addApp("a", 0);
        Grid.Item b = g.addApp("b", 0);
        g.merge(g.items.get(0), b, "O");
        g.dissolve(b, 0);
        assertTrue(g.contains("a") && g.contains("b"));
        assertEquals(2, g.items.size());
    }

    @Test
    public void widgetsStayInsideAndOutOfDock() {
        Grid g = new Grid();
        Grid.Item w = g.addWidget(7, 9, 1, 0);         // zu breit gemeldet
        assertEquals(4, w.w);
        assertTrue(g.setSize(w, 1, 1));
        assertFalse(g.move(w, Grid.DOCK, 0, 0));
        Grid.Item d = g.addDock("d");
        assertFalse(g.move(d, w.page, w.col, w.row));  // Tausch würde Widget in die Leiste legen
        assertEquals(Grid.DOCK, d.page);
        assertTrue(g.move(w, 0, 3, 5));
        assertTrue(g.setSize(w, 3, 2));                // rückt nach links oben
        assertEquals(1, w.col);
        assertEquals(4, w.row);
        assertFalse(g.setSize(w, 5, 2));
        assertFalse(g.setSize(w, 0, 2));
        g.addApp("a", 0);
        g.resize(3, 4, 3);
        for (Grid.Item i : g.items) assertTrue(g.fits(i, i.page, i.col, i.row, i.w, i.h));
        assertEquals(g.save(), Grid.parse(g.save()).save());
        assertEquals(0, Grid.parse("2 4 6 4\n3 0 0 0 1 1 kaputt\n3 -1 0 0 1 1 5\n2 0 0 0 1 1 leer\n").items.size());
    }

    @Test
    public void hidingRemovesFromFoldersToo() {
        Grid g = new Grid();
        Grid.Item a = g.addApp("a", 0), b = g.addApp("b", 0);
        g.addApp("c", 0);
        g.addDock("a");
        g.merge(a, b, "O");
        assertTrue(g.removeApps("a"::equals));
        assertFalse(g.save().contains("a"));
        assertEquals(Grid.APP, b.kind);
        assertEquals(2, g.items.size());
        assertFalse(g.removeApps("a"::equals));
    }

    @Test
    public void rights() {
        String p = "android.permission.";
        assertEquals(Rights.CAMERA, Rights.group(p + "CAMERA"));
        assertEquals(-1, Rights.group(p + "INTERNET"));
        assertEquals(-1, Rights.group("com.fremd.CAMERA"));
        assertEquals("Nur bei Nutzung, ungefähr", Rights.detail(Rights.LOCATION,
                java.util.Arrays.asList(p + "ACCESS_COARSE_LOCATION")));
        assertEquals("Immer, auch im Hintergrund, genau", Rights.detail(Rights.LOCATION,
                java.util.Arrays.asList(p + "ACCESS_FINE_LOCATION", p + "ACCESS_BACKGROUND_LOCATION")));
        assertEquals("Nur ausgewählte", Rights.detail(Rights.MEDIA,
                java.util.Arrays.asList(p + "READ_MEDIA_VISUAL_USER_SELECTED")));
        assertTrue(Rights.listed("a.b/.X:c.d/c.d.Y", "c.d"));
        assertFalse(Rights.listed("a.b.c/.X", "a.b"));
        assertFalse(Rights.listed(null, "a.b"));
        assertEquals(Rights.NAMES.length, Rights.ACCESSIBILITY + 1);
    }

    @Test
    public void backupRoundTrip() throws Exception {
        java.util.Map<String, String> m = new java.util.HashMap<>();
        Grid g = new Grid();
        Grid.Item a = g.addApp("a/x#0", 0), b = g.addApp("b/x#0", 0);
        g.merge(a, b, "Büro = \\n Čaj");
        m.put("grid", g.save());
        m.put("leer", "");
        m.put("schräg", "a\\b\\\nc\t=d\r");
        String text = Backup.write(m);
        assertEquals(m, Backup.read(text));
        assertEquals(m, Backup.read(text.replace("\n", "\r\n")));
        assertEquals(g.save(), Grid.parse(Backup.read(text).get("grid")).save());

        String locked = Backup.lock(text, "geheim-geheim".toCharArray());
        assertTrue(Backup.isLocked(locked));
        assertFalse(Backup.isLocked(text));
        assertFalse(locked.contains("grid"));
        assertEquals(text, Backup.unlock(locked, "geheim-geheim".toCharArray()));
        assertNotEquals(locked, Backup.lock(text, "geheim-geheim".toCharArray()));
        for (String bad : new String[]{locked.substring(0, locked.length() - 8), locked.substring(0, 45)}) {
            try {
                Backup.unlock(bad, "geheim-geheim".toCharArray());
                fail();
            } catch (Backup.BadFile expected) {
            }
        }
        try {
            Backup.unlock(locked, "falsch-falsch".toCharArray());
            fail();
        } catch (Backup.BadFile expected) {
        }
        for (String bad : new String[]{"", "irgendwas\nx=1", "{}"}) {
            try {
                Backup.read(bad);
                fail();
            } catch (Backup.BadFile expected) {
            }
        }
    }

    @Test
    public void restoreKeepsWidgets() {
        Grid now = new Grid();
        now.addApp("x", 0);
        now.addWidget(5, 2, 2, 0);
        assertFalse(now.withoutWidgets().save().contains("\n3 "));
        assertEquals(2, now.items.size());
        Grid back = new Grid();
        for (int i = 0; i < 24; i++) back.addApp("a" + i, 0);  // Seite voll
        back.keepWidgets(now);
        assertEquals(25, back.items.size());
        assertEquals(1, back.items.get(24).page);
        assertEquals(back.save(), Grid.parse(back.save()).save());
    }

    /** Wie auf Samsung: durchsichtiger Hintergrund, vorne eine fertige Platte mit Schatten und Zeichen. */
    @Test
    public void monoLooksInsideBakedPlates() {
        int[][] colors = {{0xFFFFFFFF, 0xFF4285F4}, {0xFF25D366, 0xFFFFFFFF}, {0xFF202020, 0xFFFFFFFF}};
        for (int[] c : colors) for (int half : new int[]{31, 22}) for (boolean layered : new boolean[]{true, false}) {
            int[] px = new int[64 * 64];
            for (int i = 0; i < px.length; i++) {
                double x = Math.abs(i % 64 - 31.5) / half, y = Math.abs(i / 64 - 31.5) / half;
                double r = Math.pow(x, 5) + Math.pow(y, 5);
                if (r <= 1) px[i] = c[0];
                else if (x <= 1 && y <= 1) px[i] = 0x40000000;
                if (x < 0.4 && y < 0.4) px[i] = c[1];
            }
            int[] m = Mono.shape(px, layered ? new int[64 * 64] : null, 64);
            assertNotNull(m);
            assertEquals(255, m[32 * 64 + 32]);          // Zeichen
            assertEquals(0, m[32 * 64 + 32 - half + 3]); // Platte
            int[] b = Mono.bounds(m, 64);
            assertTrue(b[2] - b[0] < half);              // Schatten und Ecken zählen nicht
        }
    }

    @Test
    public void recentApps() {
        String s = "";
        for (int i = 0; i < 30; i++) s = Recent.opened(s, "app" + i);
        assertEquals(Recent.KEEP, Recent.parse(s).size());
        assertEquals("app29", Recent.parse(s).get(0));
        s = Recent.opened(s, "app20");
        assertEquals("app20", Recent.parse(s).get(0));
        assertEquals(Recent.KEEP, Recent.parse(s).size());
        s = Recent.without(s, "app20");
        assertFalse(Recent.parse(s).contains("app20"));
        assertEquals(0, Recent.parse(Recent.without("a", "a")).size());
    }

    @Test
    public void damagedDataIsSkipped() {
        Grid g = Grid.parse("1\nMüll\n0 0 0 0 1 1 a\n0 0 0 0 1 1 doppelt\n0 0 9 0 1 1 daneben\n0 -5 0 0 1 1 x\n0 0 a b c d e\n7 0 1 1 1 1 z\n");
        assertEquals(1, g.items.size());
        assertEquals(0, Grid.parse(null).items.size());
        assertEquals(0, Grid.parse("").items.size());
    }

    @Test
    public void categories() {
        assertEquals(Categories.SMART_HOME, Categories.of("io.homeassistant.companion.android", -1));
        assertEquals(Categories.CHAT, Categories.of("com.whatsapp", 4));
        assertEquals(Categories.TRAVEL, Categories.of("app.comaps.fdroid", -1));
        assertEquals(Categories.GAMES, Categories.of("com.music.game", 0));
        assertEquals(Categories.MEDIA, Categories.of("org.unbekannt", 1));
        assertEquals(Categories.OTHER, Categories.of("org.unbekannt", -1));
        assertEquals(Categories.NAMES.length, Categories.OTHER + 1);
    }

    private static int[] square(int bg, int fg, int from, int to) {
        int[] p = new int[64 * 64];
        for (int i = 0; i < p.length; i++) {
            int x = i % 64, y = i / 64;
            p[i] = x >= from && x < to && y >= from && y < to ? fg : bg;
        }
        return p;
    }

    @Test
    public void monoFindsGlyph() {
        int green = 0xFF25D366, white = 0xFFFFFFFF;
        int[] full = square(green, white, 20, 44);
        for (int[] back : new int[][]{square(green, green, 0, 0), null}) {
            int[] m = Mono.shape(full, back, 64);
            assertNotNull(m);
            assertEquals(0, m[0]);
            assertEquals(255, m[32 * 64 + 32]);
            assertArrayEquals(new int[]{20, 20, 44, 44}, Mono.bounds(m, 64));
        }
        // freigestellt
        assertArrayEquals(new int[]{20, 20, 44, 44}, Mono.bounds(Mono.shape(square(0, green, 20, 44), null, 64), 64));
        // einfarbige Fläche hat keine Form
        assertNull(Mono.shape(square(green, green, 0, 0), null, 64));
        assertNull(Mono.bounds(new int[64 * 64], 64));
    }
}
