package ch.lumen.launcher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Einstellungen; Änderungen am Aussehen gelten beim Zurückkehren sofort. */
public final class SettingsActivity extends Activity {
    private Prefs prefs;
    private ScrollView scroll;
    private LinearLayout card;
    private LinearLayout page;

    private static final int SAVE = 21, LOAD = 22, MAX_BYTES = 1_000_000;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private String toSave; // fertiger Inhalt, während der Speicherort gewählt wird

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
        toggle("Zuletzt geöffnete Apps", "Reihe zuoberst, nur auf diesem Gerät gemerkt. Aus: wird gelöscht",
                prefs.recents(), prefs::recents);
        toggle("Tastatur gleich öffnen", "Beim Hochwischen sofort lostippen", prefs.keyboard(), prefs::keyboard);

        section("System");
        action("Standard-Startbildschirm", "Lumen festlegen oder zurückwechseln",
                new Intent(Settings.ACTION_HOME_SETTINGS));

        section("Backup");
        action("Backup speichern", "Anordnung und Einstellungen, ohne versteckte und gesperrte Apps",
                () -> save(null));
        action("Vollständiges Backup mit Passwort", "Verschlüsselt, mit versteckten und gesperrten Apps",
                () -> {
                    if (Gate.available(this)) Gate.ask(this, "Vollständiges Backup", this::newPassword);
                });
        action("Backup einspielen", "Widgets sind nie im Backup, vorhandene bleiben", this::pickBackup);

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
        action(title, sub, () -> {
            try {
                startActivity(i);
            } catch (ActivityNotFoundException | SecurityException e) {
                toast("Auf diesem Gerät nicht verfügbar");
            }
        });
    }

    private void action(String title, String sub, Runnable run) {
        LinearLayout l = line(title, sub);
        l.setBackground(Ui.pressable(0, 20));
        l.setOnClickListener(v -> run.run());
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

    // ------------------------------------------------------------ Backup

    @Override
    protected void onDestroy() {
        worker.shutdown(); // ein laufendes Speichern noch zu Ende führen
        super.onDestroy();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private void onUi(Runnable r) {
        runOnUiThread(() -> {
            if (!isDestroyed()) r.run();
        });
    }

    /** Passwort null = lesbares Backup ohne versteckte und gesperrte Apps. */
    private void save(char[] password) {
        String text = Backup.write(prefs.export(password != null));
        worker.execute(() -> {
            try {
                String out = password == null ? text : Backup.lock(text, password);
                onUi(() -> {
                    toSave = out;
                    Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("text/plain")
                            .putExtra(Intent.EXTRA_TITLE, "Lumen-Launcher-Backup-" + LocalDate.now() + ".txt");
                    choose(i, SAVE);
                });
            } catch (GeneralSecurityException e) {
                onUi(() -> toast("Verschlüsseln nicht möglich"));
            }
        });
    }

    private void pickBackup() {
        choose(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), LOAD);
    }

    /** Dateiauswahl von Android: Lumen braucht dafür keine Speicher-Berechtigung. */
    private void choose(Intent i, int request) {
        try {
            startActivityForResult(i, request);
        } catch (ActivityNotFoundException e) {
            toast("Keine Dateiauswahl vorhanden");
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        String text = toSave;
        if (request == SAVE) toSave = null;
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (request == SAVE) {
            if (text == null) {
                toast("Bitte nochmals versuchen, es wurde nichts gespeichert");
                return;
            }
            worker.execute(() -> {
                boolean ok = false;
                try (OutputStream o = getContentResolver().openOutputStream(uri, "wt")) {
                    if (o != null) {
                        o.write(text.getBytes(StandardCharsets.UTF_8));
                        ok = true;
                    }
                } catch (IOException | RuntimeException ignored) {
                    // Meldung folgt unten
                }
                boolean done = ok;
                onUi(() -> toast(done ? "Backup gespeichert" : "Speichern fehlgeschlagen"));
            });
        } else if (request == LOAD) {
            worker.execute(() -> {
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new IOException();
                    ByteArrayOutputStream b = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    for (int n; (n = in.read(buf)) > 0; ) {
                        b.write(buf, 0, n);
                        if (b.size() > MAX_BYTES) throw new Backup.BadFile("Das ist kein Lumen-Backup");
                    }
                    String s = new String(b.toByteArray(), StandardCharsets.UTF_8);
                    onUi(() -> {
                        if (Backup.isLocked(s)) askPassword(s);
                        else confirm(s);
                    });
                } catch (Backup.BadFile e) {
                    onUi(() -> toast(e.getMessage()));
                } catch (IOException | RuntimeException e) {
                    onUi(() -> toast("Datei nicht lesbar"));
                }
            });
        }
    }

    private void confirm(String text) {
        Map<String, String> m;
        try {
            m = Backup.read(text);
        } catch (Backup.BadFile e) {
            toast(e.getMessage());
            return;
        }
        new Dialogs(this)
                .setTitle("Backup einspielen?")
                .setMessage("Deine jetzige Anordnung und die Einstellungen werden ersetzt. Widgets, versteckte und "
                        + "gesperrte Apps bleiben. Apps, die hier nicht installiert sind, fallen weg.")
                .setPositiveButton("Einspielen", (d, w) -> {
                    prefs.restore(m);
                    build();
                    toast("Backup eingespielt");
                })
                .setNegativeButton("Abbrechen", null)
                .show();
    }

    private EditText passwordField(LinearLayout into, String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        into.addView(e, new LinearLayout.LayoutParams(-1, -2));
        return e;
    }

    private LinearLayout passwordBox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(Ui.dp(22), Ui.dp(8), Ui.dp(22), 0);
        return l;
    }

    private static char[] chars(EditText e) {
        char[] c = new char[e.length()];
        e.getText().getChars(0, c.length, c, 0);
        return c;
    }

    private void newPassword() {
        LinearLayout box = passwordBox();
        EditText a = passwordField(box, "Passwort, mindestens " + Backup.MIN_PASSWORD + " Zeichen");
        EditText b = passwordField(box, "Passwort wiederholen");
        new Dialogs(this)
                .setTitle("Passwort für das Backup")
                .setMessage("Ohne dieses Passwort lässt sich das Backup nie mehr öffnen.")
                .setView(box)
                .setPositiveButton("Weiter", (d, w) -> {
                    if (a.length() < Backup.MIN_PASSWORD) toast("Das Passwort ist zu kurz");
                    else if (!a.getText().toString().equals(b.getText().toString())) toast("Die Passwörter sind verschieden");
                    else save(chars(a));
                })
                .setNegativeButton("Abbrechen", null)
                .show();
    }

    private void askPassword(String text) {
        LinearLayout box = passwordBox();
        EditText a = passwordField(box, "Passwort");
        new Dialogs(this)
                .setTitle("Backup ist verschlüsselt")
                .setView(box)
                .setPositiveButton("Öffnen", (d, w) -> {
                    char[] p = chars(a);
                    worker.execute(() -> {
                        try {
                            String plain = Backup.unlock(text, p);
                            onUi(() -> confirm(plain));
                        } catch (Backup.BadFile e) {
                            onUi(() -> toast(e.getMessage()));
                        }
                    });
                })
                .setNegativeButton("Abbrechen", null)
                .show();
    }
}
