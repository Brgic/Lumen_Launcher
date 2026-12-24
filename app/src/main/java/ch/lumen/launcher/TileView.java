package ch.lumen.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

/** Eine Kachel: dunkle Fläche, einfarbiges Symbol, Name. In der Leiste ohne Fläche und Name. */
final class TileView extends View {
    static final int HOME = 0, DOCK = 1, LIST = 2;

    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final int style;
    private final boolean label;
    private Apps.App app;
    private CharSequence cut = "";
    private int cutWidth = -1;
    private boolean lit;

    TileView(Context c, int style, boolean label) {
        super(c);
        this.style = style;
        this.label = label && style != DOCK;
        tp.setTypeface(Ui.REGULAR); // Systemschrift: Roboto Flex fehlen č, ć, đ, š, ž
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(Ui.dp(Ui.sp(12)));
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
        cutWidth = -1;
        setContentDescription(a == null ? null : a.label);
        invalidate();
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
        if (app == null) return;
        int w = getWidth(), h = getHeight();
        Drawable icon = app.icon;
        boolean text = label || icon == null;
        int is = Math.min(Ui.dp(style == DOCK ? 30 : 32), (int) (Math.min(w, h) * 0.6f));
        float line = tp.descent() - tp.ascent();
        int gap = Ui.dp(8);
        float block = (icon != null ? is : 0) + (text ? line : 0) + (icon != null && text ? gap : 0);
        float y = (h - block) / 2f;
        if (icon != null) {
            icon.setBounds((w - is) / 2, (int) y, (w - is) / 2 + is, (int) y + is);
            icon.draw(c);
            y += is + gap;
        }
        if (text) {
            int room = w - Ui.dp(10);
            if (cutWidth != room) {
                cut = TextUtils.ellipsize(app.label, tp, room, TextUtils.TruncateAt.END);
                cutWidth = room;
            }
            c.drawText(cut, 0, cut.length(), w / 2f, y - tp.ascent(), tp);
        }
    }
}
