package ch.lumen.launcher;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.ActivityOptions;
import android.app.role.RoleManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.LauncherApps;
import android.graphics.Insets;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.UserHandle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.PopupWindow;
import android.widget.Toast;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Startbildschirm: Seiten, Leiste und App-Liste. */
public final class MainActivity extends Activity implements HomeView.Host, DrawerView.Host, FolderView.Host {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Runnable reload = this::load;

    private Prefs prefs;
    private Apps apps;
    private String look;
    private FrameLayout root;
    private HomeView home;
    private DrawerView drawer;
    private PopupWindow popup;
    private Widgets widgets;
    private FolderView folder;
    private WidgetPicker picker;
    private int insetTop, insetBottom;
    private long privateAsked = -1; // Öffnen des Vertraulichen Profils angefordert

    private float progress;      // 0 = zu, 1 = App-Liste ganz offen
    private boolean open;
    private ValueAnimator anim;
    private int loadSeq, iconDay;
    private boolean gridReady;

    private final LauncherApps.Callback changes = new LauncherApps.Callback() {
        @Override
        public void onPackageRemoved(String p, UserHandle u) {
            soon();
        }

        @Override
        public void onPackageAdded(String p, UserHandle u) {
            soon();
        }

        @Override
        public void onPackageChanged(String p, UserHandle u) {
            soon();
        }

        @Override
        public void onPackagesAvailable(String[] p, UserHandle u, boolean replacing) {
            soon();
        }

        @Override
        public void onPackagesUnavailable(String[] p, UserHandle u, boolean replacing) {
            soon();
        }

        @Override
        public void onPackagesSuspended(String[] p, UserHandle u) {
            soon();
        }

        @Override
        public void onPackagesUnsuspended(String[] p, UserHandle u) {
            soon();
        }
    };

    private final BroadcastReceiver profiles = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            soon();
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(null); // Zustand steht in den Einstellungen
        prefs = new Prefs(this);
        look = prefs.look();
        Ui.setup(this, prefs.accent());
        apps = new Apps(this);
        widgets = new Widgets(this, this::placeWidget);

        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        getWindow().setNavigationBarContrastEnforced(false);
        if (!prefs.wallpaper()) getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);

        root = new FrameLayout(this);
        root.setBackgroundColor(prefs.wallpaper() ? Ui.withAlpha(Ui.bg, prefs.dim() * 255 / 100) : Ui.bg);
        home = new HomeView(this, this, apps);
        drawer = new DrawerView(this, this, prefs.byCategory());
        drawer.setVisibility(View.GONE);
        root.addView(home, new FrameLayout.LayoutParams(-1, -1));
        root.addView(drawer, new FrameLayout.LayoutParams(-1, -1));
        root.setOnApplyWindowInsetsListener((v, in) -> {
            int top, bottom, ime;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                top = bars.top;
                bottom = bars.bottom;
                ime = in.getInsets(WindowInsets.Type.ime()).bottom;
            } else {
                top = in.getSystemWindowInsetTop();
                bottom = in.getStableInsetBottom();
                ime = in.getSystemWindowInsetBottom();
            }
            insetTop = top;
            insetBottom = bottom;
            home.insets(top, bottom);
            if (picker != null) picker.setPadding(0, top, 0, bottom);
            drawer.setPadding(0, top, 0, Math.max(bottom, ime));
            return in;
        });
        setContentView(root);

        apps.service().registerCallback(changes, main);
        IntentFilter f = new IntentFilter(Intent.ACTION_MANAGED_PROFILE_AVAILABLE);
        f.addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE);
        f.addAction(Intent.ACTION_DATE_CHANGED); // Kalender-Symbol mit dem neuen Tag
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        if (Build.VERSION.SDK_INT >= 35) {
            f.addAction(Intent.ACTION_PROFILE_AVAILABLE);
            f.addAction(Intent.ACTION_PROFILE_UNAVAILABLE);
        }
        registerReceiver(profiles, f); // nur geschützte System-Meldungen
        load();
    }

    @Override
    protected void onDestroy() {
        apps.service().unregisterCallback(changes);
        unregisterReceiver(profiles);
        main.removeCallbacksAndMessages(null);
        worker.shutdownNow();
        super.onDestroy();
    }

    @Override
    protected void onStart() {
        super.onStart();
        widgets.listen(true);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        widgets.result(request, result);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!look.equals(prefs.look())) {
            recreate();
            return;
        }
        home.refreshClock();
        if (iconDay != LocalDate.now().getDayOfMonth()) load(); // falls der Datumswechsel verpasst wurde
    }

    @Override
    protected void onStop() {
        super.onStop();
        widgets.listen(false);
        dismissPopup();
        closeFolder();
        slide(false, false); // nach dem Öffnen einer App wieder auf der Startseite landen
        drawerApps(); // Reihe der zuletzt geöffneten erst jetzt umsortieren, nicht unter dem Finger
    }

    /** Home-Taste, während der Launcher schon vorne ist. */
    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        dismissPopup();
        if (closeOverlay()) return;
        if (open || progress > 0) slide(false, true);
        else home.scrollTo(0);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (picker != null && picker.back()) return;
        if (closeOverlay()) return;
        if (open) slide(false, true);
        else if (!isDefault()) super.onBackPressed();
        else home.scrollTo(0);
    }

    // ------------------------------------------------------------ Apps laden

    private void soon() {
        main.removeCallbacks(reload);
        main.postDelayed(reload, 300);
    }

    private void load() {
        int seq = ++loadSeq;
        iconDay = LocalDate.now().getDayOfMonth();
        worker.execute(() -> {
            List<Apps.App> l = apps.load(prefs);
            main.post(() -> {
                if (seq != loadSeq || isDestroyed()) return;
                HashMap<String, Apps.App> old = new HashMap<>();
                for (Apps.App a : apps.all()) old.put(a.key, a);
                for (Apps.App a : l) {
                    Apps.App o = old.get(a.key);
                    if (o != null) a.icon = o.icon; // bis das neue Symbol da ist
                }
                apps.publish(l, prefs);
                fillGrid();
                drawerApps();
                secretChanged();
            });
            apps.loadIcons(l, prefs);
            main.post(() -> {
                if (seq != loadSeq || isDestroyed()) return;
                home.rebind();
                drawer.refresh();
                if (folder != null) folder.refresh();
            });
        });
    }

    private void drawerApps() {
        List<Apps.App> recent = new ArrayList<>();
        for (String k : prefs.recent()) {
            Apps.App a = apps.find(k);
            if (a != null && !a.hidden && !a.priv && !recent.contains(a)) recent.add(a);
        }
        drawer.setApps(apps.visible(), recent);
    }

    private void fillGrid() {
        if (gridReady) {
            // Einstellungen oder Backup haben etwas geändert: onResume baut neu auf, hier nichts überschreiben
            if (!look.equals(prefs.look())) return;
            if (prune(home.grid())) {
                closeFolder();
                save();
                home.show(home.grid(), prefs.labels());
            } else {
                home.rebind();
            }
            return;
        }
        if (apps.all().isEmpty()) return;
        gridReady = true;
        String saved = prefs.grid();
        Grid g = saved == null ? apps.defaults() : Grid.parse(saved);
        String before = g.save();
        g.resize(prefs.cols(), prefs.rows(), prefs.dock());
        boolean changed = saved == null | prune(g) | !before.equals(g.save());
        home.show(g, prefs.labels());
        if (changed) save();
        widgets.dropOrphans(g);
        if (saved == null && !isDefault()) askDefault();
    }

    /** Kacheln deinstallierter Apps entfernen. */
    private boolean prune(Grid g) {
        return g.removeApps(k -> {
            Apps.App a = apps.find(k);
            return a == null ? apps.gone(k) : a.hidden || a.priv; // z. B. aus einem älteren Backup
        });
    }

    private void save() {
        prefs.grid(home.grid().save());
    }

    // ------------------------------------------------------------ Standard-Launcher

    private boolean isDefault() {
        RoleManager r = getSystemService(RoleManager.class);
        return r != null && r.isRoleHeld(RoleManager.ROLE_HOME);
    }

    private void askDefault() {
        new Dialogs(this)
                .setTitle("Lumen als Startbildschirm?")
                .setMessage("Wähle im nächsten Bild „Lumen Launcher“. Zurück geht es jederzeit am selben Ort.")
                .setPositiveButton("Auswählen", (d, w) -> start(new Intent(Settings.ACTION_HOME_SETTINGS)))
                .setNegativeButton("Später", null)
                .show();
    }

    private void start(Intent i) {
        try {
            startActivity(i);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "Auf diesem Gerät nicht verfügbar", Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------ App-Liste auf und zu

    private void progress(float p) {
        progress = Math.max(0, Math.min(1, p));
        drawer.setVisibility(progress > 0 ? View.VISIBLE : View.GONE);
        drawer.setTranslationY((1 - progress) * root.getHeight());
        home.setAlpha(1 - progress);
        home.setVisibility(progress < 1 ? View.VISIBLE : View.INVISIBLE);
    }

    private void slide(boolean show, boolean animate) {
        boolean was = open;
        open = show;
        if (anim != null) anim.cancel();
        if (!show) drawer.hideKeyboard();
        float to = show ? 1 : 0;
        if (!animate || progress == to) {
            progress(to);
            if (!show && was) drawer.reset();
            return;
        }
        anim = ValueAnimator.ofFloat(progress, to);
        anim.setDuration(260);
        anim.setInterpolator(new DecelerateInterpolator(2f));
        anim.addUpdateListener(a -> {
            float v = (float) a.getAnimatedValue();
            progress(v);
            if (v != to) return;
            if (!show && was) drawer.reset();
            if (show && !was && prefs.keyboard()) drawer.focusSearch();
        });
        anim.start();
    }

    @Override
    public void openDrawer() {
        slide(true, true);
    }

    @Override
    public void drawerDrag(float dy) {
        if (anim != null) anim.cancel();
        float h = Math.max(1, root.getHeight());
        // Beim Öffnen reicht gut die halbe Bildschirmhöhe als Weg
        progress(open ? 1 - dy / h : -dy / (h * 0.6f));
    }

    @Override
    public void drawerRelease(float v) {
        float quick = Ui.dp(400);
        slide(v < -quick || v <= quick && progress > 0.5f, true);
    }

    // ------------------------------------------------------------ Aktionen

    @Override
    public void open(Apps.App a, View from) {
        if (a.locked && !Gate.isOpen()) {
            Gate.ask(this, a.label + " öffnen", () -> launch(a, from));
            return;
        }
        launch(a, from);
    }

    private void launch(Apps.App a, View from) {
        drawer.hideKeyboard();
        int[] at = new int[2];
        from.getLocationOnScreen(at);
        Rect r = new Rect(at[0], at[1], at[0] + from.getWidth(), at[1] + from.getHeight());
        Bundle opts = ActivityOptions.makeClipRevealAnimation(from, 0, 0, from.getWidth(), from.getHeight()).toBundle();
        apps.launch(a, r, opts);
        if (!a.hidden && !a.priv) prefs.opened(a.key);
    }

    @Override
    public void openClock(View from) {
        Apps.App c = apps.clock();
        if (c != null) open(c, from);
    }

    @Override
    public void gridChanged() {
        save();
    }

    private void popup(Menu m, View at, int x, int y) {
        dismissPopup();
        if (!isFinishing() && at.isAttachedToWindow()) popup = m.show(root, x, y);
    }

    private void dismissPopup() {
        if (popup != null) popup.dismiss();
        popup = null;
    }

    private void remove(Grid.Item i) {
        Grid g = home.grid();
        g.items.remove(i);
        g.closeEmptyPages();
        save();
        home.show(g, prefs.labels());
    }

    @Override
    public void itemMenu(Grid.Item i, View v, int x, int y) {
        if (i.kind == Grid.CLOCK) {
            popup(new Menu(this, "Uhr").add("Uhr entfernen", () -> remove(i)), v, x, y);
            return;
        }
        if (i.kind == Grid.FOLDER) {
            popup(new Menu(this, i.folderName())
                    .add("Umbenennen", () -> rename(i))
                    .add("Apps auswählen", () -> chooseApps(i))
                    .add("Ordner auflösen", () -> {
                        home.grid().dissolve(i, home.page());
                        rebuild();
                    }), v, x, y);
            return;
        }
        if (i.kind == Grid.WIDGET) {
            Menu m = new Menu(this, widgets.label(i));
            m.stepper("Breite", d -> {
                resize(i, i.w + d, i.h);
                return i.w;
            }).stepper("Höhe", d -> {
                resize(i, i.w, i.h + d);
                return i.h;
            });
            if (widgets.canConfigure(i)) m.add("Einrichten", () -> widgets.configure(i));
            m.add("Widget entfernen", () -> {
                widgets.delete(i);
                remove(i);
            });
            popup(m, v, x, y);
            return;
        }
        Apps.App a = apps.find(i.ref);
        if (a == null) return;
        popup(new Menu(this, a.label)
                .add(i.page == Grid.DOCK ? "Aus der Leiste nehmen" : "Von Startseite nehmen", () -> remove(i))
                .add("App-Info", () -> apps.info(a))
                .add("Deinstallieren …", () -> start(Apps.uninstall(a))), v, x, y);
    }

    @Override
    public void emptyMenu(int x, int y) {
        Menu m = new Menu(this, null)
                .add("Widget hinzufügen", this::pickWidget)
                .add("Hintergrundbild", () -> start(Intent.createChooser(
                        new Intent(Intent.ACTION_SET_WALLPAPER), "Hintergrundbild")));
        boolean clock = false;
        for (Grid.Item i : home.grid().items) clock |= i.kind == Grid.CLOCK;
        if (!clock) m.add("Uhr hinzufügen", this::addClock);
        m.add("Alle Apps", this::openDrawer);
        m.add("Lumen-Einstellungen", () -> startActivity(new Intent(this, SettingsActivity.class)));
        popup(m, home, x, y);
    }

    private void addClock() {
        Grid g = home.grid();
        Grid.Item i = g.addClock(home.page());
        save();
        home.show(g, prefs.labels());
        home.post(() -> home.scrollTo(i.page));
    }

    @Override
    public void appMenu(Apps.App a, View v) {
        int[] at = new int[2];
        v.getLocationInWindow(at);
        if (a.priv || a.hidden) {
            secretMenu(a, v, at);
            return;
        }
        Menu m = new Menu(this, a.label).add("Auf die Startseite", () -> {
            Grid.Item i = home.grid().addApp(a.key, home.page());
            save();
            home.show(home.grid(), prefs.labels());
            Toast.makeText(this, "Liegt auf Seite " + (i.page + 1), Toast.LENGTH_SHORT).show();
        });
        boolean room = false;
        for (int c = 0; c < home.grid().dockSlots; c++) room |= home.grid().at(Grid.DOCK, c, 0) == null;
        if (room) {
            m.add("In die Leiste", () -> {
                home.grid().addDock(a.key);
                save();
                home.show(home.grid(), prefs.labels());
            });
        }
        m.add("Kategorie ändern", () -> chooseCategory(a));
        if (prefs.icons() != Prefs.ICON_COLOR) {
            boolean now = prefs.original().contains(a.id);
            m.add(now ? "Einfarbiges Symbol" : "Original-Symbol", () -> {
                Set<String> s = prefs.original();
                if (now) s.remove(a.id);
                else s.add(a.id);
                prefs.original(s);
                load();
            });
        }
        addLock(m, a);
        m.add("Verstecken", () -> hide(a))
                .add("App-Info", () -> apps.info(a))
                .add("Deinstallieren …", () -> start(Apps.uninstall(a)));
        popup(m, v, at[0] + v.getWidth() / 2, at[1]);
    }

    private void chooseCategory(Apps.App a) {
        new Dialogs(this)
                .setTitle(a.label)
                .setSingleChoiceItems(Categories.NAMES, a.category, (d, which) -> {
                    prefs.category(a.pkg, which);
                    for (Apps.App x : apps.all()) if (x.pkg.equals(a.pkg)) x.category = which;
                    drawerApps();
                    d.dismiss();
                })
                .setNegativeButton("Abbrechen", null)
                .show();
    }

    // ------------------------------------------------------------ Ordner

    private void rebuild() {
        home.grid().closeEmptyPages();
        save();
        home.show(home.grid(), prefs.labels());
    }

    /** Name nach der gemeinsamen Kategorie, sonst schlicht „Ordner“. */
    @Override
    public String folderName(Grid.Item a, Grid.Item b) {
        Apps.App x = apps.find(a.ref), y = apps.find(b.ref);
        boolean same = x != null && y != null && x.category == y.category && x.category != Categories.OTHER;
        return same ? Categories.NAMES[x.category] : "Ordner";
    }

    @Override
    public void openFolder(Grid.Item i) {
        closeFolder();
        List<Apps.App> in = new ArrayList<>();
        for (String k : i.folderApps()) {
            Apps.App a = apps.find(k);
            if (a != null) in.add(a);
        }
        folder = new FolderView(this, this, i, in);
        root.addView(folder, new FrameLayout.LayoutParams(-1, -1));
        home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        folder.setAlpha(0);
        folder.animate().alpha(1).setDuration(140).start();
    }

    @Override
    public void closeFolder() {
        if (folder == null) return;
        root.removeView(folder);
        folder = null;
        home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
    }

    private boolean closeOverlay() {
        boolean any = folder != null || picker != null;
        closeFolder();
        closePicker();
        return any;
    }

    @Override
    public void folderAppMenu(Grid.Item i, Apps.App a, View v) {
        int[] at = new int[2];
        v.getLocationInWindow(at);
        popup(new Menu(this, a.label)
                .add("Aus dem Ordner nehmen", () -> {
                    closeFolder();
                    String key = a.key; // gespeicherter Schlüssel kann nach einem Update älter sein
                    for (String k : i.folderApps()) if (apps.find(k) == a) key = k;
                    Grid.Item now = home.grid().takeOut(i, key, home.page());
                    rebuild();
                    home.post(() -> home.scrollTo(now.page));
                })
                .add("App-Info", () -> apps.info(a))
                .add("Deinstallieren …", () -> start(Apps.uninstall(a))), v, at[0] + v.getWidth() / 2, at[1]);
    }

    @Override
    public void rename(Grid.Item i) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setText(i.folderName());
        e.setSelectAllOnFocus(true);
        e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        FrameLayout pad = new FrameLayout(this);
        pad.setPadding(Ui.dp(22), Ui.dp(8), Ui.dp(22), 0);
        pad.addView(e);
        new Dialogs(this)
                .setTitle("Ordner umbenennen")
                .setView(pad)
                .setPositiveButton("Speichern", (d, w) -> {
                    String name = e.getText().toString().trim();
                    if (name.isEmpty()) return;
                    i.folder(name, i.folderApps());
                    closeFolder();
                    rebuild();
                })
                .setNegativeButton("Abbrechen", null)
                .show();
    }

    @Override
    public void chooseApps(Grid.Item i) {
        List<Apps.App> all = apps.visible();
        List<String> now = i.folderApps();
        List<Apps.App> inside = new ArrayList<>();
        for (String k : now) inside.add(apps.find(k));
        all.sort((x, y) -> Boolean.compare(inside.contains(y), inside.contains(x))); // gewählte zuoberst, sonst A–Z
        String[] names = new String[all.size()];
        boolean[] on = new boolean[all.size()];
        for (int n = 0; n < names.length; n++) {
            names[n] = all.get(n).label;
            on[n] = inside.contains(all.get(n));
        }
        new Dialogs(this)
                .setTitle(i.folderName())
                .setMultiChoiceItems(names, on, (d, n, v) -> on[n] = v)
                .setPositiveButton("Fertig", (d, w) -> {
                    List<String> out = new ArrayList<>();
                    for (int k = 0; k < now.size(); k++) { // Reihenfolge behalten, gerade nicht ladbare Apps auch
                        int at = all.indexOf(inside.get(k));
                        if (at < 0 || on[at]) out.add(now.get(k));
                    }
                    for (int n = 0; n < names.length; n++) {
                        if (on[n] && !inside.contains(all.get(n))) out.add(all.get(n).key);
                    }
                    if (out.isEmpty()) {
                        Toast.makeText(this, "Keine App gewählt, Ordner bleibt unverändert", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    closeFolder();
                    home.grid().setFolder(i, out);
                    rebuild();
                })
                .setNegativeButton("Abbrechen", null)
                .show();
    }

    // ------------------------------------------------------------ Widgets

    private void pickWidget() {
        closeOverlay();
        picker = new WidgetPicker(this, widgets.available(apps, prefs), worker, info -> {
            closePicker();
            widgets.add(info);
        }, this::closePicker);
        picker.setPadding(0, insetTop, 0, insetBottom);
        root.addView(picker, new FrameLayout.LayoutParams(-1, -1));
        home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }

    private void closePicker() {
        if (picker == null) return;
        root.removeView(picker);
        picker = null;
        home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
    }

    private void placeWidget(int id, AppWidgetProviderInfo info) {
        int[] span = widgets.span(info, home.cellSize());
        Grid.Item i = home.grid().addWidget(id, span[0], span[1], home.page());
        rebuild();
        home.post(() -> home.scrollTo(i.page));
    }

    private void resize(Grid.Item i, int w, int h) {
        if (w == i.w && h == i.h) return;
        if (w < 1 || h < 1) return;
        if (!home.grid().setSize(i, w, h)) {
            Toast.makeText(this, "Kein Platz, zuerst Kacheln daneben verschieben", Toast.LENGTH_SHORT).show();
            return;
        }
        save();
        home.requestLayout();
    }

    @Override
    public View widget(Grid.Item i) {
        return widgets.view(i);
    }

    @Override
    public void widgetSize(Grid.Item i, View v, int w, int h) {
        widgets.sized(v, w, h);
    }

    /** Grösse einer Widget-Vorgabe im aktuellen Raster, für die Auswahl. */
    String spanText(AppWidgetProviderInfo info) {
        int[] s = widgets.span(info, home.cellSize());
        return String.format(Locale.ROOT, "%d × %d", Math.min(s[0], home.grid().cols), Math.min(s[1], home.grid().rows));
    }

    // ------------------------------------------------------------ Sperren und Verstecken

    private void addLock(Menu m, Apps.App a) {
        if (a.locked) {
            // Aufheben nur mit Fingerabdruck, sonst wäre die Sperre wertlos
            m.add("Sperre aufheben", () -> Gate.unlessOpen(this, "Sperre aufheben", () -> setLocked(a, false)));
        } else {
            m.add("Mit Fingerabdruck sperren", () -> {
                if (Gate.available(this)) setLocked(a, true);
            });
        }
    }

    private void setLocked(Apps.App a, boolean on) {
        apps.setLocked(a, on, prefs);
        home.rebind();
        drawer.refresh();
    }

    private void hide(Apps.App a) {
        if (!Gate.available(this)) return;
        new Dialogs(this)
                .setTitle(a.label + " verstecken?")
                .setMessage("Die App verschwindet aus App-Liste, Suche, Startseite und Ordnern. Installiert bleibt sie.\n\n"
                        + "So findest du sie wieder: in der App-Liste lange auf das Suchfeld drücken.")
                .setPositiveButton("Verstecken", (d, w) -> {
                    apps.setHidden(a, true, prefs);
                    for (Apps.App x : apps.all()) if (x.hidden) prefs.forget(x.key);
                    closeFolder();
                    home.grid().removeApps(k -> {
                        Apps.App x = apps.find(k);
                        return x != null && x.hidden;
                    });
                    rebuild();
                    drawerApps();
                })
                .setNegativeButton("Abbrechen", null)
                .show();
    }

    private void secretMenu(Apps.App a, View v, int[] at) {
        Menu m = new Menu(this, a.label);
        if (!a.priv) {
            m.add("Nicht mehr verstecken", () -> {
                apps.setHidden(a, false, prefs);
                drawerApps();
                reveal();
            });
            addLock(m, a);
        }
        m.add("App-Info", () -> apps.info(a)).add("Deinstallieren …", () -> start(Apps.uninstall(a)));
        popup(m, v, at[0] + v.getWidth() / 2, at[1]);
    }

    /** Fragt immer, auch wenn gesperrte Apps gerade offen sind. */
    @Override
    public void askHidden() {
        if (Gate.available(this)) Gate.ask(this, "Entsperren", this::reveal);
    }

    private void reveal() {
        DrawerView.Action a = null;
        switch (apps.privateState()) {
            case Apps.PRIVATE_NONE:
                if (isDefault()) a = new DrawerView.Action("Vertrauliches Profil", "Einrichten",
                        () -> start(new Intent(Settings.ACTION_SECURITY_SETTINGS)));
                break;
            case Apps.PRIVATE_LOCKED:
                a = new DrawerView.Action("Vertrauliches Profil", "Öffnen", () -> {
                    privateAsked = SystemClock.elapsedRealtime();
                    apps.lockPrivate(false);
                });
                break;
            case Apps.PRIVATE_OPEN:
                a = new DrawerView.Action("Vertrauliches Profil", "Sperren", () -> apps.lockPrivate(true));
                break;
        }
        drawer.showSecret(apps.secret(false), apps.secret(true), a);
        slide(true, true);
    }

    /** App-Liste neu geladen: offene Ansicht der versteckten Apps nachführen. */
    private void secretChanged() {
        boolean asked = privateAsked >= 0 && SystemClock.elapsedRealtime() - privateAsked < 60_000
                && apps.privateState() == Apps.PRIVATE_OPEN;
        if (asked) privateAsked = -1;
        // Die PIN-Abfrage von Android kann die Liste geschlossen haben: danach dorthin zurück
        if (drawer.isSecret() || asked) reveal();
    }
}
