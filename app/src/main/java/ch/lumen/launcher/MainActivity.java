package ch.lumen.launcher;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.ActivityOptions;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.LauncherApps;
import android.graphics.Insets;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.PopupWindow;
import android.widget.Toast;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Startbildschirm: Seiten, Leiste und App-Liste. */
public final class MainActivity extends Activity implements HomeView.Host, DrawerView.Host {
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

    private float progress;      // 0 = zu, 1 = App-Liste ganz offen
    private boolean open;
    private ValueAnimator anim;
    private int loadSeq;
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

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(null); // Zustand steht in den Einstellungen
        prefs = new Prefs(this);
        look = prefs.look();
        Ui.setup(this, prefs.accent());
        apps = new Apps(this);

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
            home.insets(top, bottom);
            drawer.setPadding(0, top, 0, Math.max(bottom, ime));
            return in;
        });
        setContentView(root);

        apps.service().registerCallback(changes, main);
        load();
    }

    @Override
    protected void onDestroy() {
        apps.service().unregisterCallback(changes);
        main.removeCallbacksAndMessages(null);
        worker.shutdownNow();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!look.equals(prefs.look())) {
            recreate();
            return;
        }
        home.refreshClock();
    }

    @Override
    protected void onStop() {
        super.onStop();
        dismissPopup();
        slide(false, false); // nach dem Öffnen einer App wieder auf der Startseite landen
    }

    /** Home-Taste, während der Launcher schon vorne ist. */
    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        dismissPopup();
        if (open || progress > 0) slide(false, true);
        else home.scrollTo(0);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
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
                apps.publish(l);
                fillGrid();
                drawer.setApps(l);
            });
            apps.loadIcons(l, prefs);
            main.post(() -> {
                if (seq != loadSeq || isDestroyed()) return;
                home.rebind();
                drawer.refresh();
            });
        });
    }

    private void fillGrid() {
        if (gridReady) {
            if (prune(home.grid())) {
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
        boolean changed = saved == null | prune(g);
        home.show(g, prefs.labels());
        if (changed) save();
        if (saved == null && !isDefault()) askDefault();
    }

    /** Kacheln deinstallierter Apps entfernen. */
    private boolean prune(Grid g) {
        boolean changed = false;
        for (Iterator<Grid.Item> it = g.items.iterator(); it.hasNext(); ) {
            Grid.Item i = it.next();
            if (i.kind == Grid.APP && apps.find(i.ref) == null && apps.gone(i.ref)) {
                it.remove();
                changed = true;
            }
        }
        if (changed) g.closeEmptyPages();
        return changed;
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

    @Override
    public void modeChanged(boolean byCategory) {
        prefs.byCategory(byCategory);
    }

    // ------------------------------------------------------------ Aktionen

    @Override
    public void open(Apps.App a, View from) {
        drawer.hideKeyboard();
        int[] at = new int[2];
        from.getLocationOnScreen(at);
        Rect r = new Rect(at[0], at[1], at[0] + from.getWidth(), at[1] + from.getHeight());
        Bundle opts = ActivityOptions.makeClipRevealAnimation(from, 0, 0, from.getWidth(), from.getHeight()).toBundle();
        apps.launch(a, r, opts);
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
        for (int p = home.page(); ; p++) {
            for (int r = 0; r <= Grid.ROWS - 2; r++) {
                if (!g.fits(null, p, 0, r, 4, 2)) continue;
                g.put(new Grid.Item(Grid.CLOCK, "-", p, 0, r, 4, 2));
                save();
                home.show(g, prefs.labels());
                home.post(() -> home.scrollTo(home.grid().pages() - 1));
                return;
            }
        }
    }

    @Override
    public void appMenu(Apps.App a, View v) {
        int[] at = new int[2];
        v.getLocationInWindow(at);
        Menu m = new Menu(this, a.label).add("Auf die Startseite", () -> {
            Grid.Item i = home.grid().addApp(a.key, home.page());
            save();
            home.show(home.grid(), prefs.labels());
            Toast.makeText(this, "Liegt auf Seite " + (i.page + 1), Toast.LENGTH_SHORT).show();
        });
        boolean room = false;
        for (int c = 0; c < Grid.DOCK_SLOTS; c++) room |= home.grid().at(Grid.DOCK, c, 0) == null;
        if (room) {
            m.add("In die Leiste", () -> {
                home.grid().addDock(a.key);
                save();
                home.show(home.grid(), prefs.labels());
            });
        }
        m.add("Kategorie ändern", () -> chooseCategory(a))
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
                    drawer.setApps(apps.all());
                    d.dismiss();
                })
                .setNegativeButton("Abbrechen", null)
                .show();
    }
}
