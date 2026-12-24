package ch.lumen.launcher;

import android.appwidget.AppWidgetProviderInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/** Widget auswählen: zuerst die App, dann eines ihrer Widgets mit Vorschau. */
final class WidgetPicker extends LinearLayout {
    private final MainActivity act;
    private final Executor worker;
    private final Consumer<AppWidgetProviderInfo> chosen;
    private final TextView title;
    private final ListView list;
    private final TreeMap<String, List<AppWidgetProviderInfo>> byApp;
    private String app; // null = Liste der Apps

    WidgetPicker(MainActivity a, List<AppWidgetProviderInfo> widgets, Executor worker, Consumer<AppWidgetProviderInfo> chosen, Runnable close) {
        super(a);
        act = a;
        this.worker = worker;
        this.chosen = chosen;
        setOrientation(VERTICAL);
        setBackgroundColor(Ui.withAlpha(Ui.bg, 0xF7));
        setClickable(true);

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Ui.dp(24), Ui.dp(12), Ui.dp(12), Ui.dp(8));
        title = Ui.text(a, 22, Ui.text, Ui.flex(650, 108));
        head.addView(title, new LayoutParams(0, -2, 1));
        TextView x = Ui.text(a, 15, Ui.primary, Ui.flex(600, 100));
        x.setText("Schliessen");
        x.setGravity(Gravity.CENTER);
        x.setPadding(Ui.dp(12), 0, Ui.dp(12), 0);
        x.setBackground(Ui.pressable(0, 16));
        x.setOnClickListener(v -> close.run());
        head.addView(x, new LayoutParams(-2, Ui.dp(48)));
        addView(head);

        list = new ListView(a);
        list.setDivider(null);
        list.setSelector(new android.graphics.drawable.ColorDrawable(0));
        list.setVerticalScrollBarEnabled(false);
        list.setItemsCanFocus(true);
        list.setClipToPadding(false);
        list.setPadding(Ui.dp(14), 0, Ui.dp(14), Ui.dp(16));
        addView(list, new LayoutParams(-1, 0, 1));

        Collator col = Collator.getInstance();
        byApp = new TreeMap<>((p, q) -> {
            int c = col.compare(p, q);
            return c != 0 ? c : p.compareTo(q);
        });
        PackageManager pm = a.getPackageManager();
        for (AppWidgetProviderInfo i : widgets) {
            String name;
            try {
                ApplicationInfo ai = pm.getApplicationInfo(i.provider.getPackageName(), 0);
                name = String.valueOf(ai.loadLabel(pm));
            } catch (PackageManager.NameNotFoundException e) {
                name = i.provider.getPackageName();
            }
            byApp.computeIfAbsent(name, k -> new ArrayList<>()).add(i);
        }
        showApps();
    }

    /** true = eine Ebene zurück, false = nichts mehr offen. */
    boolean back() {
        if (app == null) return false;
        showApps();
        return true;
    }

    private void showApps() {
        app = null;
        title.setText(byApp.isEmpty() ? "Keine Widgets gefunden" : "Widget hinzufügen");
        List<Map.Entry<String, List<AppWidgetProviderInfo>>> all = new ArrayList<>(byApp.entrySet());
        list.setAdapter(new Rows(all.size()) {
            @Override
            void fill(Row r, int n) {
                List<AppWidgetProviderInfo> in = all.get(n).getValue();
                r.set(all.get(n).getKey(), in.size() == 1 ? "1 Widget" : in.size() + " Widgets", Ui.dp(40));
                r.load(in.get(0), false);
                r.setOnClickListener(v -> showWidgets(all.get(n).getKey()));
            }
        });
    }

    private void showWidgets(String name) {
        app = name;
        title.setText(name);
        List<AppWidgetProviderInfo> in = byApp.get(name);
        list.setAdapter(new Rows(in.size()) {
            @Override
            void fill(Row r, int n) {
                AppWidgetProviderInfo i = in.get(n);
                r.set(i.loadLabel(act.getPackageManager()), act.spanText(i), Ui.dp(112));
                r.load(i, true);
                r.setOnClickListener(v -> chosen.accept(i));
            }
        });
    }

    private abstract class Rows extends BaseAdapter {
        private final int count;

        Rows(int n) {
            count = n;
        }

        abstract void fill(Row r, int n);

        @Override
        public int getCount() {
            return count;
        }

        @Override
        public Object getItem(int i) {
            return i;
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public View getView(int n, View old, ViewGroup parent) {
            Row r = old instanceof Row ? (Row) old : new Row();
            fill(r, n);
            return r;
        }
    }

    private final class Row extends LinearLayout {
        private final ImageView image;
        private final TextView name, sub;
        private AppWidgetProviderInfo wanted;

        Row() {
            super(act);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
            setBackground(Ui.pressable(0, 20));
            image = new ImageView(act);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            addView(image);
            LinearLayout texts = new LinearLayout(act);
            texts.setOrientation(VERTICAL);
            texts.setPadding(Ui.dp(16), 0, 0, 0);
            name = Ui.text(act, 16, Ui.text, Ui.REGULAR);
            name.setSingleLine(false);
            name.setMaxLines(2);
            sub = Ui.text(act, 13, Ui.textDim, Ui.REGULAR);
            sub.setPadding(0, Ui.dp(4), 0, 0);
            texts.addView(name);
            texts.addView(sub);
            addView(texts, new LayoutParams(0, -2, 1));
        }

        void set(String n, String s, int size) {
            name.setText(n);
            sub.setText(s);
            image.setLayoutParams(new LayoutParams(size, size == Ui.dp(40) ? size : Ui.dp(84)));
        }

        /** Bilder im Hintergrund laden, damit das Scrollen flüssig bleibt. */
        void load(AppWidgetProviderInfo i, boolean preview) {
            wanted = i;
            image.setImageDrawable(null);
            worker.execute(() -> {
                Drawable d = null;
                try {
                    if (preview) d = i.loadPreviewImage(act, 0);
                    if (d == null) d = act.getPackageManager().getApplicationIcon(i.provider.getPackageName());
                } catch (PackageManager.NameNotFoundException | RuntimeException | OutOfMemoryError ignored) {
                    // ohne Vorschau weiter
                }
                Drawable got = d;
                post(() -> {
                    if (wanted == i) image.setImageDrawable(got);
                });
            });
        }
    }
}
