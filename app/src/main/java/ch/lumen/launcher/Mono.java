package ch.lumen.launcher;

/**
 * Macht aus einem bunten Symbol eine einfarbige Form (Deckkraft 0–255 je Pixel).
 * Reine Rechnung auf Pixelfeldern, ohne Android.
 */
final class Mono {
    private Mono() {
    }

    /**
     * @param full ganzes Symbol (ARGB)
     * @param back nur die Hintergrundebene bei adaptiven Symbolen, sonst null
     * @return Deckkraft je Pixel oder null, wenn keine brauchbare Form entsteht
     */
    static int[] shape(int[] full, int[] back, int size) {
        int n = full.length;
        int[] out = new int[n];
        // Durchsichtiger „Hintergrund“ (z. B. Samsung): Das Symbol ist schon fertig zusammengesetzt
        if (back != null && opaque(back) < n * 0.5) back = null;
        if (back == null) {
            int[] outline = new int[n];
            for (int i = 0; i < n; i++) outline[i] = full[i] >>> 24;
            if (!isPlate(full, size)) return usable(outline) ? outline : null; // freigestellt: Umriss ist die Form
            int[] inner = difference(full, null, out);
            return inner != null ? inner : usable(outline) ? outline : null;
        }
        return difference(full, back, out);
    }

    private static int opaque(int[] px) {
        int c = 0;
        for (int p : px) if ((p >>> 24) > 128) c++;
        return c;
    }

    /** Füllt das Symbol seinen Rahmen fast ganz, also Quadrat, Kreis oder abgerundete Platte? */
    private static boolean isPlate(int[] full, int size) {
        int l = size, t = size, r = -1, b = -1;
        for (int i = 0; i < full.length; i++) {
            if ((full[i] >>> 24) <= 128) continue;
            l = Math.min(l, i % size);
            r = Math.max(r, i % size);
            t = Math.min(t, i / size);
            b = Math.max(b, i / size);
        }
        return r >= 0 && opaque(full) > 0.72 * (r - l + 1) * (b - t + 1);
    }

    /** Was sich vom Hintergrund abhebt; ohne Hintergrundebene zählt die häufigste Farbe der Platte. */
    private static int[] difference(int[] full, int[] back, int[] out) {
        int n = full.length;
        int solid = back == null ? dominant(full) : 0;
        float max = 0;
        float[] d = new float[n];
        for (int i = 0; i < n; i++) {
            int a = full[i] >>> 24;
            if (a < (back == null ? 128 : 8)) continue; // bei Platten keine Schatten mitnehmen
            d[i] = distance(full[i], back != null ? back[i] : solid) * a / 255f;
            max = Math.max(max, d[i]);
        }
        if (max < 0.12f) return null; // Vorder- und Hintergrund praktisch gleich
        float full1 = max * 0.55f;
        for (int i = 0; i < n; i++) {
            float v = d[i] / full1;
            out[i] = v < 0.15f ? 0 : Math.round(255 * Math.min(1f, v));
        }
        return usable(out) ? out : null;
    }

    /** Weder fast leer noch fast voll. */
    static boolean usable(int[] alpha) {
        long sum = 0;
        for (int a : alpha) sum += a;
        double cover = sum / (255.0 * alpha.length);
        return cover > 0.012 && cover < 0.72;
    }

    /** {links, oben, rechts, unten} der sichtbaren Form (rechts/unten exklusiv) oder null. */
    static int[] bounds(int[] alpha, int size) {
        int l = size, t = size, r = -1, b = -1;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (alpha[y * size + x] < 40) continue;
                l = Math.min(l, x);
                r = Math.max(r, x);
                t = Math.min(t, y);
                b = Math.max(b, y);
            }
        }
        return r < 0 ? null : new int[]{l, t, r + 1, b + 1};
    }

    /** Häufigste Farbe der deckenden Pixel (auf 4 Bit je Kanal gerundet). */
    private static int dominant(int[] px) {
        int[] count = new int[4096];
        int best = 0;
        for (int p : px) {
            if ((p >>> 24) < 200) continue;
            int k = ((p >> 20) & 0xF) << 8 | ((p >> 12) & 0xF) << 4 | ((p >> 4) & 0xF);
            if (++count[k] > count[best]) best = k;
        }
        return 0xFF000000 | ((best >> 8) * 17) << 16 | (((best >> 4) & 0xF) * 17) << 8 | (best & 0xF) * 17;
    }

    private static float distance(int a, int b) {
        float dr = ((a >> 16) & 0xFF) - ((b >> 16) & 0xFF);
        float dg = ((a >> 8) & 0xFF) - ((b >> 8) & 0xFF);
        float db = (a & 0xFF) - (b & 0xFF);
        return (float) Math.sqrt(0.3f * dr * dr + 0.59f * dg * dg + 0.11f * db * db) / 255f;
    }
}
