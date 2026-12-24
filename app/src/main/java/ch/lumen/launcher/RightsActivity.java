package ch.lumen.launcher;

import android.app.Activity;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Welche App darf was? Zeigt nur an; ändern lässt es sich in den Android-Einstellungen der App. */
public final class RightsActivity extends Activity {
    private static final class Entry {
        final Apps.App app;
        final String detail;

        Entry(Apps.App app, String detail) {
            this.app = app;
            this.detail = detail;
        }
    }

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private Prefs prefs;
    private Apps apps;
    private ScrollView scroll;
    private List<List<Entry>> groups;
    private int shown = -1; // -1 = Übersicht

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = new Prefs(this);
        apps = new Apps(this);
        Ui.setup(this, prefs.accent());
        getWindow().getDecorView().setBackgroundColor(Ui.bg);
        scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            scroll.setOnApplyWindowInsetsListener((v, in) -> {
                Insets b = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(0, b.top, 0, b.bottom);
                return in;
            });
        } else {
            scroll.setFitsSystemWindows(true);
        }
        setContentView(scroll);
        show();
    }

    /** Beim Zurückkommen aus den Android-Einstellungen neu lesen. */
    @Override
    protected void onResume() {
        super.onResume();
        worker.execute(() -> {
            List<List<Entry>> g = read();
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                groups = g;
                show();
            });
            Set<Apps.App> used = new HashSet<>();
            for (List<Entry> l : g) for (Entry e : l) used.add(e.app);
            apps.loadIcons(new ArrayList<>(used), prefs);
            runOnUiThread(() -> {
                if (!isDestroyed()) show();
            });
        });
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (shown < 0) {
            super.onBackPressed();
            return;
        }
        shown = -1;
        show();
        scroll.scrollTo(0, 0);
    }

    private List<List<Entry>> read() {
        List<List<Entry>> out = new ArrayList<>();
        for (String ignored : Rights.NAMES) out.add(new ArrayList<>());
        String listeners = secure("enabled_notification_listeners");
        String services = secure(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        Set<String> seen = new HashSet<>();
        apps.publish(apps.load(prefs), prefs);
        for (Apps.App a : apps.visible()) {
            if (!a.user.equals(Process.myUserHandle()) || !seen.add(a.pkg)) continue;
            Set<String> granted = new HashSet<>();
            Set<Integer> in = new HashSet<>();
            try {
                PackageInfo p = getPackageManager().getPackageInfo(a.pkg, PackageManager.GET_PERMISSIONS);
                for (int i = 0; p.requestedPermissions != null && i < p.requestedPermissions.length; i++) {
                    if ((p.requestedPermissionsFlags[i] & PackageInfo.REQUESTED_PERMISSION_GRANTED) == 0) continue;
                    granted.add(p.requestedPermissions[i]);
                    int g = Rights.group(p.requestedPermissions[i]);
                    if (g >= 0) in.add(g);
                }
            } catch (PackageManager.NameNotFoundException e) {
                continue;
            }
            if (Rights.listed(listeners, a.pkg)) in.add(Rights.NOTIFICATIONS);
            if (Rights.listed(services, a.pkg)) in.add(Rights.ACCESSIBILITY);
            for (int g : in) out.get(g).add(new Entry(a, Rights.detail(g, granted)));
        }
        return out;
    }

    private String secure(String name) {
        try {
            return Settings.Secure.getString(getContentResolver(), name);
        } catch (SecurityException e) {
            return null;
        }
    }

    // ------------------------------------------------------------ Anzeige

    private void show() {
        int y = scroll.getScrollY();
        scroll.removeAllViews();
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(Ui.dp(16), Ui.dp(20), Ui.dp(16), Ui.dp(32));
        scroll.addView(page);

        TextView title = Ui.text(this, 26, Ui.text, Ui.flex(650, 108));
        title.setText(shown < 0 ? "Berechtigungen" : Rights.NAMES[shown]);
        title.setSingleLine(false);
        title.setPadding(Ui.dp(8), 0, 0, Ui.dp(8));
        title.setAccessibilityHeading(true);
        page.addView(title);
        TextView hint = Ui.text(this, 14, Ui.textDim, Ui.REGULAR);
        hint.setSingleLine(false);
        hint.setLineSpacing(0, 1.15f);
        hint.setPadding(Ui.dp(8), 0, Ui.dp(8), Ui.dp(18));
        hint.setText(groups == null ? "Wird gelesen …" : shown < 0
                ? "Erfasst sind Apps mit Startsymbol. Versteckte Apps und andere Profile erscheinen hier nicht."
                : "Tippe auf eine App und dann auf „Berechtigungen“, um etwas zu entziehen.");
        page.addView(hint);
        if (groups == null) return;

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.round(Ui.card, 26));
        card.setPadding(Ui.dp(6), Ui.dp(6), Ui.dp(6), Ui.dp(6));
        page.addView(card, new LinearLayout.LayoutParams(-1, -2));
        if (shown < 0) {
            for (int g = 0; g < Rights.NAMES.length; g++) {
                int n = g, count = groups.get(g).size();
                LinearLayout r = row(null, Rights.NAMES[g], "", String.valueOf(count));
                if (count > 0) {
                    r.setOnClickListener(v -> {
                        shown = n;
                        show();
                        scroll.scrollTo(0, 0);
                    });
                }
                card.addView(r);
            }
        } else if (groups.get(shown).isEmpty()) {
            card.addView(row(null, "Keine App mehr", "", ""));
        } else {
            for (Entry e : groups.get(shown)) {
                LinearLayout r = row(e.app, e.app.label, e.detail, "");
                r.setOnClickListener(v -> apps.info(e.app));
                card.addView(r);
            }
        }
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    private LinearLayout row(Apps.App a, String name, String sub, String end) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(Ui.dp(60));
        r.setPadding(Ui.dp(14), Ui.dp(8), Ui.dp(16), Ui.dp(8));
        r.setBackground(Ui.pressable(0, 20));
        if (a != null) {
            ImageView i = new ImageView(this);
            i.setImageDrawable(a.icon);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(28), Ui.dp(28));
            lp.rightMargin = Ui.dp(16);
            r.addView(i, lp);
        }
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(this, 16, Ui.text, Ui.REGULAR);
        t.setText(name);
        texts.addView(t);
        if (!sub.isEmpty()) {
            TextView s = Ui.text(this, 13, Ui.textDim, Ui.REGULAR);
            s.setText(sub);
            s.setPadding(0, Ui.dp(4), 0, 0);
            texts.addView(s);
        }
        r.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        TextView e = Ui.text(this, 16, Ui.primary, Ui.flex(650, 100));
        e.setText(end);
        e.setVisibility(end.isEmpty() ? View.GONE : View.VISIBLE);
        r.addView(e);
        return r;
    }
}
