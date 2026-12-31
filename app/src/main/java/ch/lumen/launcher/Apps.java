package ch.lumen.launcher;

import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.LauncherUserInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.provider.Telephony;
import android.widget.Toast;

import java.text.Collator;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Installierte Apps laden und starten – über LauncherApps, also auch aus dem Arbeitsprofil. */
final class Apps {
    static final class App {
        final String key, id, pkg, label, norm;
        final ComponentName component;
        final UserHandle user;
        int category;
        boolean hidden, locked;
        final boolean priv; // aus dem Vertraulichen Profil von Android
        volatile Drawable icon;

        App(String key, String label, ComponentName component, UserHandle user, boolean priv) {
            this.priv = priv;
            this.key = key;
            this.label = label;
            this.component = component;
            this.user = user;
            pkg = component.getPackageName();
            id = pkg + key.substring(key.lastIndexOf('#'));
            norm = Search.norm(label);
        }
    }

    private final Context ctx;
    private final LauncherApps la;
    private final UserManager um;
    private final PackageManager pm;

    private List<App> list = new ArrayList<>();
    private HashMap<String, App> byKey = new HashMap<>();

    Apps(Context c) {
        ctx = c.getApplicationContext();
        la = ctx.getSystemService(LauncherApps.class);
        um = ctx.getSystemService(UserManager.class);
        pm = ctx.getPackageManager();
    }

    LauncherApps service() {
        return la;
    }

    /** Alphabetisch sortiert, samt versteckten Apps. Für Listen {@link #visible()} nehmen. */
    List<App> all() {
        return list;
    }

    /** Alles, was ohne Fingerabdruck gezeigt werden darf. */
    List<App> visible() {
        List<App> out = new ArrayList<>();
        for (App a : list) if (!a.hidden && !a.priv) out.add(a);
        return out;
    }

    /** Versteckte Apps, danach die aus dem geöffneten Vertraulichen Profil. */
    List<App> secret(boolean priv) {
        List<App> out = new ArrayList<>();
        for (App a : list) if (priv ? a.priv : a.hidden && !a.priv) out.add(a);
        return out;
    }

    void setHidden(App a, boolean on, Prefs prefs) {
        Set<String> s = prefs.hidden();
        if (on) s.add(a.id);
        else s.remove(a.id);
        prefs.hidden(s);
        for (App x : list) if (x.id.equals(a.id)) x.hidden = on;
    }

    void setLocked(App a, boolean on, Prefs prefs) {
        Set<String> s = prefs.locked();
        if (on) s.add(a.id);
        else s.remove(a.id);
        prefs.locked(s);
        for (App x : list) if (x.id.equals(a.id)) x.locked = on;
    }

    /** Darf dieses Paket in keiner offenen Auswahl auftauchen? */
    boolean isSecret(String pkg, UserHandle u, Prefs prefs) {
        return isPrivate(u) || prefs.hidden().contains(pkg + "#" + um.getSerialNumberForUser(u));
    }

    // ------------------------------------------------------------ Vertrauliches Profil (ab Android 15)

    static final int PRIVATE_UNSUPPORTED = 0, PRIVATE_NONE = 1, PRIVATE_LOCKED = 2, PRIVATE_OPEN = 3;

    private boolean isPrivate(UserHandle u) {
        if (Build.VERSION.SDK_INT < 35 || u.equals(Process.myUserHandle())) return false;
        try {
            LauncherUserInfo i = la.getLauncherUserInfo(u);
            return i == null || UserManager.USER_TYPE_PROFILE_PRIVATE.equals(i.getUserType());
        } catch (RuntimeException e) {
            return true; // im Zweifel nicht anzeigen
        }
    }

    private UserHandle privateUser() {
        for (UserHandle u : la.getProfiles()) if (isPrivate(u)) return u;
        return null;
    }

    int privateState() {
        if (Build.VERSION.SDK_INT < 35) return PRIVATE_UNSUPPORTED;
        UserHandle u = privateUser();
        if (u == null) return PRIVATE_NONE;
        return um.isQuietModeEnabled(u) ? PRIVATE_LOCKED : PRIVATE_OPEN;
    }

    /** Öffnen fragt über Android selbst nach Fingerabdruck oder PIN. */
    void lockPrivate(boolean lock) {
        UserHandle u = privateUser();
        if (u == null) return;
        try {
            um.requestQuietModeEnabled(lock, u);
        } catch (SecurityException e) {
            Toast.makeText(ctx, "Nur möglich, wenn Lumen dein Startbildschirm ist", Toast.LENGTH_LONG).show();
        }
    }

    /** Hintergrund-Thread. Ohne Symbole, damit die Liste sofort da ist. */
    List<App> load(Prefs prefs) {
        List<App> out = new ArrayList<>();
        for (UserHandle u : la.getProfiles()) {
            boolean priv = isPrivate(u);
            if (priv && um.isQuietModeEnabled(u)) continue; // gesperrt: nicht einmal Namen laden
            boolean own = u.equals(Process.myUserHandle());
            List<LauncherActivityInfo> infos;
            try {
                infos = la.getActivityList(null, u);
            } catch (RuntimeException e) { // Profil gerade gesperrt
                continue;
            }
            for (LauncherActivityInfo i : infos) {
                ComponentName cn = i.getComponentName();
                if (cn.getPackageName().equals(ctx.getPackageName())) continue;
                String label = String.valueOf(i.getLabel());
                App a = new App(key(cn, u), own || priv ? label : label + " (2)", cn, u, priv);
                int chosen = prefs.category(a.pkg);
                a.category = chosen >= 0 ? chosen : Categories.of(a.pkg, i.getApplicationInfo().category);
                out.add(a);
            }
        }
        final Collator col = Collator.getInstance();
        Collections.sort(out, (x, y) -> {
            int c = col.compare(x.label, y.label);
            return c != 0 ? c : x.key.compareTo(y.key);
        });
        return out;
    }

    /** Hintergrund-Thread. */
    void loadIcons(List<App> apps, Prefs prefs) {
        Set<String> original = prefs.original();
        Icons maker = new Icons(ctx, prefs.icons());
        int dpi = ctx.getResources().getDisplayMetrics().densityDpi;
        HashMap<String, LauncherActivityInfo> infos = new HashMap<>();
        for (UserHandle u : la.getProfiles()) {
            try {
                for (LauncherActivityInfo i : la.getActivityList(null, u)) infos.put(key(i.getComponentName(), u), i);
            } catch (RuntimeException ignored) {
            }
        }
        for (App a : apps) {
            LauncherActivityInfo i = infos.get(a.key);
            if (i == null) continue;
            try {
                a.icon = icon(maker, i, dpi, original.contains(a.id));
            } catch (RuntimeException | OutOfMemoryError ignored) {
                // Defektes Symbol: Kachel zeigt dann nur den Namen
            }
        }
    }

    /** Kalender-Apps, deren Symbol ein Datum zeigt; sie bekommen eines mit dem heutigen Tag. */
    private static final Set<String> CALENDARS = new HashSet<>(Arrays.asList("com.google.android.calendar", "com.samsung.android.calendar",
            "com.android.calendar", "ws.xsoh.etar", "org.fossify.calendar", "com.simplemobiletools.calendar",
            "com.simplemobiletools.calendar.pro"));

    private Drawable icon(Icons maker, LauncherActivityInfo i, int dpi, boolean original) {
        if (!original && maker.isMono()) {
            if (CALENDARS.contains(i.getComponentName().getPackageName())) {
                return maker.calendar(LocalDate.now().getDayOfMonth());
            }
            // Direkt aus der App lesen: Manche Hersteller liefern sonst ein fertig verziertes Bild ohne Ebenen
            try {
                ActivityInfo ai = Build.VERSION.SDK_INT >= 31 ? i.getActivityInfo()
                        : pm.getActivityInfo(i.getComponentName(), 0);
                int id = ai.getIconResource();
                if (id != 0) {
                    Drawable d = pm.getResourcesForApplication(i.getApplicationInfo()).getDrawableForDensity(id, dpi, null);
                    if (d != null) return maker.make(d, false);
                }
            } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
                // weiter mit dem Symbol vom System
            }
        }
        return maker.make(i.getIcon(dpi), original);
    }

    /** Übernimmt eine geladene Liste (Hauptthread). */
    void publish(List<App> apps, Prefs prefs) {
        // Neu lesen: Während des Ladens kann gerade eine App versteckt oder gesperrt worden sein
        Set<String> hidden = prefs.hidden(), locked = prefs.locked();
        for (App a : apps) {
            a.hidden = hidden.contains(a.id);
            a.locked = locked.contains(a.id);
        }
        list = apps;
        byKey = new HashMap<>();
        for (App a : apps) byKey.put(a.key, a);
    }

    private String key(ComponentName c, UserHandle u) {
        return c.flattenToShortString() + "#" + um.getSerialNumberForUser(u);
    }

    /** Findet die App auch dann, wenn ein Update ihre Start-Activity umbenannt hat. */
    App find(String key) {
        App a = byKey.get(key);
        if (a != null) return a;
        int slash = key.indexOf('/'), hash = key.lastIndexOf('#');
        if (slash < 0 || hash < 0) return null;
        String pkg = key.substring(0, slash), user = key.substring(hash);
        for (App x : list) if (x.pkg.equals(pkg) && x.key.endsWith(user)) return x;
        return null;
    }

    App first(String pkg) {
        if (pkg == null) return null;
        for (App x : list) if (x.pkg.equals(pkg) && x.user.equals(Process.myUserHandle())) return x;
        return null;
    }

    /** Wirklich deinstalliert (und nicht nur pausiert, gesperrt oder mitten im Update)? */
    boolean gone(String key) {
        int slash = key.indexOf('/'), hash = key.lastIndexOf('#');
        if (slash < 0 || hash < 0) return true;
        UserHandle u;
        try {
            u = um.getUserForSerialNumber(Long.parseLong(key.substring(hash + 1)));
        } catch (NumberFormatException e) {
            return true;
        }
        if (u == null) return true;
        try {
            if (um.isQuietModeEnabled(u) || !um.isUserUnlocked(u)) return false;
            return la.getApplicationInfo(key.substring(0, slash), PackageManager.MATCH_UNINSTALLED_PACKAGES, u) == null;
        } catch (PackageManager.NameNotFoundException e) {
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ------------------------------------------------------------ Starten

    void launch(App a, Rect from, Bundle opts) {
        try {
            la.startMainActivity(a.component, a.user, from, opts);
        } catch (ActivityNotFoundException | SecurityException | IllegalStateException e) {
            Toast.makeText(ctx, a.label + " lässt sich nicht starten", Toast.LENGTH_SHORT).show();
        }
    }

    void info(App a) {
        try {
            la.startAppDetailsActivity(a.component, a.user, null, null);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(ctx, "App-Info nicht verfügbar", Toast.LENGTH_SHORT).show();
        }
    }

    /** Öffnet nur den Dialog von Android; entschieden wird dort. */
    static Intent uninstall(App a) {
        return new Intent(Intent.ACTION_DELETE, Uri.fromParts("package", a.pkg, null))
                .putExtra(Intent.EXTRA_USER, a.user);
    }

    private App handling(Intent i) {
        ResolveInfo r = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
        return r == null || r.activityInfo == null ? null : first(r.activityInfo.packageName);
    }

    App clock() {
        App a = handling(new Intent(AlarmClock.ACTION_SHOW_ALARMS));
        return a != null ? a : first("com.google.android.deskclock");
    }

    /** Sinnvolle Belegung beim ersten Start. */
    Grid defaults() {
        Grid g = new Grid();
        g.addClock(0);
        App[] dock = {
                handling(new Intent(Intent.ACTION_DIAL)),
                first(Telephony.Sms.getDefaultSmsPackage(ctx)),
                handling(new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org"))
                        .addCategory(Intent.CATEGORY_BROWSABLE)),
                handling(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))};
        for (App a : dock) if (a != null && !g.contains(a.key)) g.addDock(a.key);
        App[] page = {
                first("io.homeassistant.companion.android"),
                handling(new Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon()
                        .appendPath("time").build())),
                handling(new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))),
                handling(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0"))),
                first("com.whatsapp"),
                first("com.google.android.apps.photos"),
                first("com.spotify.music"),
                handling(new Intent(Settings.ACTION_SETTINGS))};
        for (App a : page) if (a != null && !g.contains(a.key)) g.addApp(a.key, 0);
        return g;
    }
}
