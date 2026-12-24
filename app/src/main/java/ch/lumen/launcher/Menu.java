package ch.lumen.launcher;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

/** Kleines Kontextmenü an einer Stelle des Bildschirms. */
final class Menu {
    private final Context ctx;
    private final LinearLayout box;
    private PopupWindow win;

    Menu(Context c, String title) {
        ctx = c;
        box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.round(Ui.cardHi, 24));
        int p = Ui.dp(8);
        box.setPadding(p, p, p, p);
        if (title != null) {
            TextView t = Ui.text(c, 13, Ui.primary, Ui.MEDIUM);
            t.setText(title);
            t.setPadding(Ui.dp(14), Ui.dp(8), Ui.dp(14), Ui.dp(8));
            box.addView(t);
        }
    }

    Menu add(String label, Runnable action) {
        TextView t = Ui.text(ctx, 16, Ui.text, Ui.flex(480, 100));
        t.setText(label);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(Ui.dp(48));
        t.setPadding(Ui.dp(14), 0, Ui.dp(14), 0);
        t.setBackground(Ui.pressable(0, 16));
        t.setOnClickListener(v -> {
            win.dismiss();
            action.run();
        });
        box.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return this;
    }

    /** x/y in Fensterkoordinaten; das Menü bleibt immer ganz im Bild. */
    PopupWindow show(View parent, int x, int y) {
        int width = Ui.dp(236), m = Ui.dp(12);
        box.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
        View root = parent.getRootView();
        int h = box.getMeasuredHeight();
        int left = Math.max(m, Math.min(x - width / 2, root.getWidth() - width - m));
        int top = y - h - Ui.dp(20);
        if (top < Ui.dp(40)) top = Math.max(m, Math.min(y + Ui.dp(20), root.getHeight() - h - Ui.dp(40)));
        win = new PopupWindow(box, width, h, true);
        win.setElevation(Ui.dp(10));
        win.setOutsideTouchable(true);
        win.setAnimationStyle(android.R.style.Animation_Dialog);
        win.showAtLocation(parent, Gravity.NO_GRAVITY, left, top);
        return win;
    }
}
