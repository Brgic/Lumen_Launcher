package ch.lumen.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.graphics.text.LineBreaker;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Eine Kachel: dunkle Fläche, einfarbiges Symbol, Name. In der Leiste ohne Fläche und Name. */
final class TileView extends View {
    static final int HOME = 0, DOCK = 1, LIST = 2;

    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final int style;
    private final boolean label;
    private Apps.App app;
    private String folder;
    private List<Apps.App> inside = Collections.emptyList();
    private final Paint back = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Layout name;
    private int nameWidth = -1, nameLines;
    private final float fullSize = Ui.dp(Ui.sp(12));
    private boolean lit;

    TileView(Context c, int style, boolean label) {
        super(c);
        this.style = style;
        this.label = label && style != DOCK;
        tp.setTypeface(Ui.REGULAR); // Systemschrift: Roboto Flex fehlen č, ć, đ, š, ž
        tp.setTextSize(fullSize);
        tp.setTextLocale(Locale.getDefault()); // für die Silbentrennung
        tp.setColor(Ui.textDim);
        int fill = style == HOME ? Ui.withAlpha(Ui.card, 0xD9) : 0;
        setBackground(Ui.pressable(fill, 22));
        setClickable(true);
    }

    void highlight(boolean on) {
        if (on == lit) return; // beim Scrollen nichts unnötig neu erzeugen
        lit = on;
        setBackground(Ui.pressable(on ? Ui.primaryC : 0, 22));
        tp.setColor(on ? Ui.onPrimaryC : Ui.textDim);
        invalidate();
    }

    void bind(Apps.App a) {
        app = a;
        nameWidth = -1;
        setContentDescription(a == null ? null : a.locked ? a.label + ", gesperrt" : a.label);
        invalidate();
    }

    void bindFolder(String name, List<Apps.App> apps) {
        folder = name;
        inside = apps;
        nameWidth = -1;
        setContentDescription("Ordner " + name + ", " + apps.size() + " Apps");
        invalidate();
    }

    /** false = App (noch) nicht vorhanden, Kachel bleibt unsichtbar. */
    boolean known() {
        return app != null || folder != null;
    }

    Apps.App app() {
        return app;
    }

    @Override
    public CharSequence getAccessibilityClassName() {
        return "android.widget.Button";
    }

    @Override
    protected void onDraw(Canvas c) {
        if (!known()) return;
        int w = getWidth(), h = getHeight();
        boolean isFolder = folder != null;
        Drawable icon = isFolder ? null : app.icon;
        boolean picture = isFolder || icon != null;
        boolean text = label || !picture;
        int is = Math.min(Ui.dp(style == DOCK ? 30 : 32), (int) (Math.min(w, h) * 0.6f));
        tp.setTextSize(fullSize);
        float line = tp.descent() - tp.ascent();
        int gap = Ui.dp(8);
        // Reicht die Höhe, bekommt jeder Name Platz für zwei Zeilen. Die Symbole sitzen dabei immer gleich
        // hoch, egal ob der Name eine oder zwei braucht, sonst wirkt die Reihe unruhig.
        boolean two = text && (picture ? is + gap : 0) + 2 * line + Ui.dp(6) <= h;
        float block = (picture ? is : 0) + (text ? line * (two ? 1.5f : 1) : 0) + (picture && text ? gap : 0);
        float y = (h - block) / 2f;
        if (icon != null) {
            icon.setBounds((w - is) / 2, (int) y, (w - is) / 2 + is, (int) y + is);
            icon.draw(c);
        } else if (isFolder) {
            drawFolder(c, w / 2f, y + is / 2f, is * 1.2f);
        }
        if (app != null && app.locked) drawLock(c, w / 2f + is * 0.62f, y + is * 0.06f);
        if (picture) y += is + gap;
        if (text) {
            int room = Math.max(1, w - Ui.dp(10)), lines = two ? 2 : 1;
            if (nameWidth != room || nameLines != lines) {
                name = layout(isFolder ? folder : app.label, room, lines);
                nameWidth = room;
                nameLines = lines;
            }
            tp.setTextSize(nameSize);
            c.save();
            c.translate((w - room) / 2f, y);
            name.draw(c);
            c.restore();
        }
    }

    private float nameSize;

    private Layout layout(String s, int room, int lines) {
        // Fehlt nur wenig, lieber etwas kleiner in einer Zeile als mitten im Wort getrennt
        float wide = tp.measureText(s);
        nameSize = wide > room && wide * 0.88f <= room ? fullSize * room / wide * 0.995f : fullSize;
        tp.setTextSize(nameSize);
        return StaticLayout.Builder.obtain(s, 0, s.length(), tp, room)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setIncludePad(false)
                .setMaxLines(lines)
                .setEllipsize(TextUtils.TruncateAt.END)
                .setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_FULL)
                .build();
    }

    /** Kleines Schloss oben rechts am Symbol gesperrter Apps. */
    private void drawLock(Canvas c, float x, float y) {
        float s = Ui.dp(4);
        back.setColor(Ui.primary);
        c.drawRoundRect(x - s, y, x + s, y + s * 1.6f, s * 0.4f, s * 0.4f, back);
        back.setStyle(Paint.Style.STROKE);
        back.setStrokeWidth(s * 0.4f);
        c.drawArc(x - s * 0.6f, y - s * 0.9f, x + s * 0.6f, y + s * 0.7f, 180, 180, false, back);
        back.setStyle(Paint.Style.FILL);
    }

    /** Vorschau der ersten vier Apps auf einer kleinen hellen Fläche. */
    private void drawFolder(Canvas c, float cx, float cy, float size) {
        float l = cx - size / 2, t = cy - size / 2;
        back.setColor(Ui.withAlpha(Ui.text, 0x24));
        c.drawRoundRect(l, t, l + size, t + size, size * 0.3f, size * 0.3f, back);
        float cell = size * 0.42f, pad = size * 0.08f;
        int mini = Math.round(cell * 0.72f);
        for (int i = 0; i < Math.min(4, inside.size()); i++) {
            Drawable d = inside.get(i).icon;
            if (d == null) continue;
            int x = Math.round(l + pad + (i % 2) * cell + (cell - mini) / 2);
            int y = Math.round(t + pad + (i / 2) * cell + (cell - mini) / 2);
            d.setBounds(x, y, x + mini, y + mini);
            d.draw(c);
        }
    }
}
