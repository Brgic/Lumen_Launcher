package ch.lumen.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;

/**
 * Symbole im Lumen-Look. Bringt die App ein einfarbiges Symbol mit (ab Android 13), wird dieses genommen,
 * sonst wird die Form aus dem bunten Symbol berechnet. Alle Formen werden optisch gleich gross.
 */
final class Icons {
    private static final int SIZE = 168; // Rechengrösse des sichtbaren Ausschnitts
    private static final int OUT = 132;

    private final Context ctx;
    private final int style;

    Icons(Context ctx, int style) {
        this.ctx = ctx;
        this.style = style;
    }

    boolean isMono() {
        return style != Prefs.ICON_COLOR;
    }

    Drawable make(Drawable d, boolean original) {
        if (d == null) return null;
        if (original || style == Prefs.ICON_COLOR) {
            Bitmap b = render(d, false);
            return new BitmapDrawable(ctx.getResources(), b);
        }
        int color = style == Prefs.ICON_ACCENT ? Ui.primary : Ui.text;
        int[] alpha = null;
        if (d instanceof AdaptiveIconDrawable) {
            AdaptiveIconDrawable a = (AdaptiveIconDrawable) d;
            if (Build.VERSION.SDK_INT >= 33 && a.getMonochrome() != null) {
                alpha = pixels(render(a.getMonochrome(), true));
                for (int i = 0; i < alpha.length; i++) alpha[i] >>>= 24;
                if (!Mono.usable(alpha)) alpha = null;
            }
            if (alpha == null && a.getForeground() != null) {
                Bitmap b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(b);
                int[] back = new int[SIZE * SIZE];
                if (a.getBackground() != null) {
                    layer(a.getBackground(), c);
                    back = pixels(b);
                }
                layer(a.getForeground(), c);
                alpha = Mono.shape(pixels(b), back, SIZE);
            }
        } else {
            alpha = Mono.shape(pixels(render(d, false)), null, SIZE);
        }
        int[] box = alpha == null ? null : Mono.bounds(alpha, SIZE);
        if (box == null) return grey(d, color);

        for (int i = 0; i < alpha.length; i++) alpha[i] = alpha[i] << 24 | (color & 0xFFFFFF);
        int w = box[2] - box[0], h = box[3] - box[1];
        Bitmap cut = Bitmap.createBitmap(alpha, box[1] * SIZE + box[0], SIZE, w, h, Bitmap.Config.ARGB_8888);
        // Flächige Formen etwas kleiner, längliche etwas grösser: wirkt dann gleich gross
        double k = OUT * 0.88 / Math.sqrt((double) w * h);
        k = Math.min(k, (double) OUT / Math.max(w, h));
        k = Math.min(k, 2.2);
        Bitmap out = Bitmap.createBitmap(OUT, OUT, Bitmap.Config.ARGB_8888);
        BitmapDrawable bd = new BitmapDrawable(ctx.getResources(), cut);
        bd.setFilterBitmap(true);
        int iw = (int) Math.round(w * k), ih = (int) Math.round(h * k);
        bd.setBounds((OUT - iw) / 2, (OUT - ih) / 2, (OUT + iw) / 2, (OUT + ih) / 2);
        bd.draw(new Canvas(out));
        return new BitmapDrawable(ctx.getResources(), out);
    }

    /** Kalenderblatt mit ausgestanztem Tag. */
    Drawable calendar(int day) {
        Bitmap out = Bitmap.createBitmap(OUT, OUT, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(style == Prefs.ICON_ACCENT ? Ui.primary : Ui.text);
        float s = OUT, l = s * 0.07f, r = s * 0.93f;
        c.drawRoundRect(l, s * 0.12f, r, s * 0.98f, s * 0.15f, s * 0.15f, p);
        for (float x : new float[]{0.3f, 0.7f}) { // Ringe
            c.drawRoundRect(s * (x - 0.045f), s * 0.02f, s * (x + 0.045f), s * 0.2f, s * 0.045f, s * 0.045f, p);
        }
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        c.drawRect(l, s * 0.29f, r, s * 0.345f, p);
        p.setTypeface(Ui.flex(750, 100));
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(s * 0.54f);
        String t = String.valueOf(day);
        Rect b = new Rect();
        p.getTextBounds(t, 0, t.length(), b);
        c.drawText(t, s / 2f, s * 0.665f - b.exactCenterY(), p);
        return new BitmapDrawable(ctx.getResources(), out);
    }

    /** Notlösung ohne erkennbare Form: ganzes Symbol entsättigt und eingefärbt. */
    private Drawable grey(Drawable d, int color) {
        ColorMatrix m = new ColorMatrix();
        m.setSaturation(0);
        ColorMatrix tint = new ColorMatrix();
        tint.setScale(((color >> 16) & 0xFF) / 255f, ((color >> 8) & 0xFF) / 255f, (color & 0xFF) / 255f, 1);
        m.postConcat(tint);
        BitmapDrawable b = new BitmapDrawable(ctx.getResources(), render(d, false));
        b.setColorFilter(new ColorMatrixColorFilter(m));
        return b;
    }

    private static Bitmap render(Drawable d, boolean layer) {
        Bitmap b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        if (layer) {
            layer(d, c);
        } else {
            d.setBounds(0, 0, SIZE, SIZE);
            d.draw(c);
        }
        return b;
    }

    /** Ebenen adaptiver Symbole sind 108 dp gross, sichtbar sind die mittleren 72 dp. */
    private static void layer(Drawable d, Canvas c) {
        int over = SIZE / 4;
        d.setBounds(-over, -over, SIZE + over, SIZE + over);
        d.draw(c);
    }

    private static int[] pixels(Bitmap b) {
        int[] p = new int[SIZE * SIZE];
        b.getPixels(p, 0, SIZE, 0, 0, SIZE, SIZE);
        return p;
    }
}
