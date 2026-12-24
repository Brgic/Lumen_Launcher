package ch.lumen.launcher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.function.Consumer;

/** Einstellungen; Änderungen am Aussehen gelten beim Zurückkehren sofort. */
public final class SettingsActivity extends Activity {
    private Prefs prefs;
    private ScrollView scroll;
    private LinearLayout card;
    private LinearLayout page;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = new Prefs(this);
        scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        scroll.setOnApplyWindowInsetsListener((v, in) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets b = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(0, b.top, 0, b.bottom);
            }
            return in;
        });
        if (Build.VERSION.SDK_INT < 30) scroll.setFitsSystemWindows(true);
        setContentView(scroll);
        build();
    }

    private void build() {
        Ui.setup(this, prefs.accent());
        getWindow().getDecorView().setBackgroundColor(Ui.bg);
        int y = scroll.getScrollY();
        scroll.removeAllViews();
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(Ui.dp(16), Ui.dp(20), Ui.dp(16), Ui.dp(32));
        scroll.addView(page);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(new Logo(this), new LinearLayout.LayoutParams(Ui.dp(40), Ui.dp(40)));
        TextView title = Ui.text(this, 26, Ui.text, Ui.flex(650, 108));
        title.setText("Lumen Launcher");
        title.setPadding(Ui.dp(14), 0, 0, 0);
        title.setAccessibilityHeading(true);
        head.addView(title);
        page.addView(head);

        section("Aussehen");
        card.addView(line("Akzentfarbe", Prefs.ACCENTS.length + " Farben"));
        swatches();
        choice("Symbole", Prefs.ICON_NAMES, prefs.icons(), prefs::icons);
        toggle("App-Namen auf den Kacheln", null, prefs.labels(), prefs::labels);
        toggle("Eigenes Hintergrundbild", "Aus: ruhige dunkle Fläche", prefs.wallpaper(), v -> {
            prefs.wallpaper(v);
            build();
        });
        if (prefs.wallpaper()) {
            dim();
            action("Hintergrundbild wählen", null, Intent.createChooser(
                    new Intent(Intent.ACTION_SET_WALLPAPER), "Hintergrundbild"));
        }

        section("Startseite");
        number("Spalten", Prefs.COLS, prefs.cols(), prefs::cols);
        number("Zeilen", Prefs.ROWS, prefs.rows(), prefs::rows);
        number("Apps in der Leiste unten", Prefs.DOCK, prefs.dock(), prefs::dock);
        card.addView(line("Weniger Platz gewählt?", "Apps, die nicht mehr passen, rücken auf freie Plätze "
                + "oder die nächste Seite. Es geht keine verloren."));

        section("App-Liste");
        choice("Sortierung", new String[]{"A–Z", "Kategorien"}, prefs.byCategory() ? 1 : 0,
                v -> prefs.byCategory(v == 1));
        toggle("Tastatur gleich öffnen", "Beim Hochwischen sofort lostippen", prefs.keyboard(), prefs::keyboard);

        section("System");
        action("Standard-Startbildschirm", "Lumen festlegen oder zurückwechseln",
                new Intent(Settings.ACTION_HOME_SETTINGS));

        section("Privatsphäre");
        action("Berechtigungen deiner Apps", "Wer darf Kamera, Mikrofon, Standort und mehr nutzen?",
                new Intent(this, RightsActivity.class));
        card.addView(line("Apps sperren und verstecken", "In der App-Liste lange auf eine App drücken. Versteckte Apps "
                + "findest du wieder, wenn du dort lange auf das leere Suchfeld drückst."));
        card.addView(line("Gut zu wissen", "Beides gilt nur in Lumen. Über Benachrichtigungen, Widgets, die letzten Apps "
                + "oder die Android-Einstellungen sind diese Apps weiterhin erreichbar."));
        boolean net = checkSelfPermission(android.Manifest.permission.INTERNET) == PackageManager.PERMISSION_GRANTED;
        card.addView(line("Internet-Zugriff", net ? "Vorhanden – das sollte nicht sein" : "Nicht vorhanden"));
        card.addView(line("Berechtigungen dieser App", permissions()));
        card.addView(line("Deine Daten", "Anordnung und Einstellungen liegen nur auf diesem Gerät. "
                + "Suchbegriffe werden nicht gespeichert."));
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    /** Direkt von Android abgefragt, nicht fest hineingeschrieben. */
    private String permissions() {
        try {
            PackageInfo p = getPackageManager().getPackageInfo(getPackageName(), PackageManager.GET_PERMISSIONS);
            if (p.requestedPermissions == null) return "Keine";
            StringBuilder sb = new StringBuilder();
            for (String s : p.requestedPermissions) {
                if (sb.length() > 0) sb.append('\n');
                if (s.endsWith("REQUEST_DELETE_PACKAGES")) sb.append("Deinstallations-Dialog von Android öffnen");
                else if (s.endsWith("USE_BIOMETRIC")) sb.append("Fingerabdruck abfragen (Lumen erfährt nur Ja oder Nein)");
                else if (s.endsWith("ACCESS_HIDDEN_PROFILES")) sb.append("Vertrauliches Profil anzeigen");
                else sb.append(s.substring(s.lastIndexOf('.') + 1));
            }
            return sb.toString();
        } catch (PackageManager.NameNotFoundException e) {
            return "Nicht lesbar";
        }
    }

    // ------------------------------------------------------------ Bausteine

    private void section(String name) {
        TextView t = Ui.label(this, name);
        t.setTextColor(Ui.primary);
        t.setPadding(Ui.dp(8), Ui.dp(26), 0, Ui.dp(10));
        t.setAccessibilityHeading(true);
        page.addView(t);
        card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.round(Ui.card, 26));
        card.setPadding(Ui.dp(6), Ui.dp(6), Ui.dp(6), Ui.dp(6));
        page.addView(card, new LinearLayout.LayoutParams(-1, -2));
    }

    private LinearLayout line(String title, String sub) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setMinimumHeight(Ui.dp(56));
        l.setPadding(Ui.dp(14), Ui.dp(10), Ui.dp(14), Ui.dp(10));
        TextView t = Ui.text(this, 16, Ui.text, Ui.flex(480, 100));
        t.setSingleLine(false);
        t.setText(title);
        l.addView(t);
        if (sub != null) {
            TextView s = Ui.text(this, 13, Ui.textDim, Ui.flex(400, 100));
            s.setSingleLine(false);
            s.setLineSpacing(0, 1.15f);
            s.setText(sub);
            s.setPadding(0, Ui.dp(4), 0, 0);
            l.addView(s);
        }
        return l;
    }

    private void action(String title, String sub, Intent i) {
        LinearLayout l = line(title, sub);
        l.setBackground(Ui.pressable(0, 20));
        l.setOnClickListener(v -> {
            try {
                startActivity(i);
            } catch (ActivityNotFoundException | SecurityException e) {
                Toast.makeText(this, "Auf diesem Gerät nicht verfügbar", Toast.LENGTH_SHORT).show();
            }
        });
        card.addView(l);
    }

    private void toggle(String title, String sub, boolean on, Consumer<Boolean> set) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(Ui.pressable(0, 20));
        row.addView(line(title, sub), new LinearLayout.LayoutParams(0, -2, 1));
        Switch s = new Switch(this);
        s.setChecked(on);
        int[][] st = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(st, new int[]{Ui.primary, Ui.textDim}));
        s.setTrackTintList(new ColorStateList(st, new int[]{Ui.primaryC, Ui.cardHighest}));
        s.setContentDescription(title);
        s.setPadding(0, 0, Ui.dp(14), 0);
        s.setOnCheckedChangeListener((b, v) -> set.accept(v));
        row.addView(s);
        row.setOnClickListener(v -> s.toggle());
        row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        card.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void choice(String title, String[] names, int current, Consumer<Integer> set) {
        card.addView(line(title, null));
        LinearLayout row = new LinearLayout(this);
        row.setPadding(Ui.dp(10), 0, Ui.dp(10), Ui.dp(8));
        for (int i = 0; i < names.length; i++) {
            int n = i;
            TextView t = Ui.text(this, 14, i == current ? Ui.onPrimaryC : Ui.textDim, Ui.flex(560, 100));
            t.setText(names[i]);
            t.setGravity(Gravity.CENTER);
            t.setSelected(i == current);
            t.setBackground(Ui.pressable(i == current ? Ui.primaryC : Ui.cardHi, 18));
            t.setOnClickListener(v -> {
                set.accept(n);
                build();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(48), 1);
            lp.setMargins(Ui.dp(4), 0, Ui.dp(4), 0);
            row.addView(t, lp);
        }
        card.addView(row);
    }

    private void number(String title, int[] values, int current, Consumer<Integer> set) {
        String[] names = new String[values.length];
        int at = -1;
        for (int i = 0; i < values.length; i++) {
            names[i] = String.valueOf(values[i]);
            if (values[i] == current) at = i;
        }
        choice(title, names, at, i -> set.accept(values[i]));
    }

    private void swatches() {
        int cols = 6;
        LinearLayout row = null;
        for (int i = 0; i < Prefs.ACCENTS.length; i++) {
            if (i % cols == 0) {
                row = new LinearLayout(this);
                row.setPadding(Ui.dp(8), 0, Ui.dp(8), Ui.dp(4));
                card.addView(row);
            }
            int color = Prefs.ACCENTS[i];
            boolean on = prefs.accent() == color;
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(color);
            if (on) g.setStroke(Ui.dp(4), Ui.text);
            View v = new View(this);
            v.setBackground(new android.graphics.drawable.InsetDrawable(g, Ui.dp(5)));
            v.setContentDescription(Prefs.ACCENT_NAMES[i] + (on ? ", gewählt" : ""));
            v.setOnClickListener(x -> {
                prefs.accent(color);
                build();
            });
            LinearLayout cell = new LinearLayout(this);
            cell.setGravity(Gravity.CENTER);
            cell.addView(v, new LinearLayout.LayoutParams(Ui.dp(48), Ui.dp(48)));
            row.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
        }
    }

    private void dim() {
        LinearLayout l = line("Abdunkeln", prefs.dim() + " %");
        TextView sub = (TextView) l.getChildAt(1);
        SeekBar s = new SeekBar(this);
        s.setMax(18); // 0–90 % in 5er-Schritten
        s.setProgress(prefs.dim() / 5);
        s.setContentDescription("Abdunkeln");
        s.setProgressTintList(ColorStateList.valueOf(Ui.primary));
        s.setThumbTintList(ColorStateList.valueOf(Ui.primary));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar b, int p, boolean user) {
                if (!user) return;
                prefs.dim(p * 5);
                sub.setText(p * 5 + " %");
            }

            @Override
            public void onStartTrackingTouch(SeekBar b) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar b) {
            }
        });
        l.addView(s, new LinearLayout.LayoutParams(-1, Ui.dp(40)));
        card.addView(l);
    }
}
