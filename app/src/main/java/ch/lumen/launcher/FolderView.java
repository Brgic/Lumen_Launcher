package ch.lumen.launcher;

import android.content.Context;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Geöffneter Ordner: Karte in der Bildschirmmitte, Tippen daneben schliesst. */
final class FolderView extends FrameLayout {
    interface Host {
        void open(Apps.App a, View from);
        void closeFolder();
        void rename(Grid.Item i);
        void chooseApps(Grid.Item i);
        void folderAppMenu(Grid.Item i, Apps.App a, View v);
    }

    private static final int COLS = 4;
    private final LinearLayout grid;

    FolderView(Context c, Host host, Grid.Item item, List<Apps.App> apps) {
        super(c);
        setBackgroundColor(Ui.withAlpha(Ui.bg, 0xB3));
        setOnClickListener(v -> host.closeFolder());
        setContentDescription("Ordner schliessen");

        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.round(Ui.card, 32));
        card.setPadding(Ui.dp(12), Ui.dp(14), Ui.dp(12), Ui.dp(12));
        card.setClickable(true); // Tippen auf die Karte schliesst nicht

        TextView title = Ui.text(c, 20, Ui.text, Ui.flex(650, 108));
        title.setText(item.folderName());
        title.setGravity(Gravity.CENTER);
        title.setMinHeight(Ui.dp(48));
        title.setBackground(Ui.pressable(0, 16));
        title.setContentDescription(item.folderName() + ", umbenennen");
        title.setOnClickListener(v -> host.rename(item));
        card.addView(title, new LinearLayout.LayoutParams(-1, -2));

        grid = new LinearLayout(c);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = null;
        for (int i = 0; i < apps.size(); i++) {
            if (i % COLS == 0) {
                row = new LinearLayout(c);
                grid.addView(row);
            }
            Apps.App a = apps.get(i);
            TileView t = new TileView(c, TileView.LIST, true);
            t.bind(a);
            t.setOnClickListener(v -> host.open(a, t));
            t.setOnLongClickListener(v -> {
                t.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                host.folderAppMenu(item, a, t);
                return true;
            });
            row.addView(t, new LinearLayout.LayoutParams(0, Ui.dp(88), 1));
        }
        // Letzte Zeile auffüllen, damit die Spalten stimmen
        for (int i = apps.size(); row != null && i % COLS != 0; i++) {
            row.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1));
        }
        int rows = Math.min(4, (apps.size() + COLS - 1) / COLS); // mehr als 4 Zeilen: scrollen
        ScrollView scroll = new ScrollView(c);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(grid);
        card.addView(scroll, new LinearLayout.LayoutParams(-1, Ui.dp(88) * rows));

        TextView more = Ui.text(c, 14, Ui.primary, Ui.flex(600, 100));
        more.setText("Apps auswählen");
        more.setGravity(Gravity.CENTER);
        more.setBackground(Ui.pressable(0, 16));
        more.setOnClickListener(v -> host.chooseApps(item));
        card.addView(more, new LinearLayout.LayoutParams(-1, Ui.dp(48)));

        LayoutParams lp = new LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        lp.setMargins(Ui.dp(20), 0, Ui.dp(20), 0);
        addView(card, lp);
    }

    /** Symbole sind neu geladen. */
    void refresh() {
        for (int r = 0; r < grid.getChildCount(); r++) {
            LinearLayout row = (LinearLayout) grid.getChildAt(r);
            for (int i = 0; i < row.getChildCount(); i++) row.getChildAt(i).invalidate();
        }
    }
}
