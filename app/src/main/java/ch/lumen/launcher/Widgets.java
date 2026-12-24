package ch.lumen.launcher;

import android.app.Activity;
import android.app.ActivityOptions;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Outline;
import android.os.Build;
import android.os.Bundle;
import android.os.UserHandle;
import android.os.UserManager;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Widgets anderer Apps: hinzufügen (mit Zustimmung über den Dialog von Android), anzeigen, entfernen. */
final class Widgets {
    interface Ready {
        void add(int id, AppWidgetProviderInfo info);
    }

    private static final int HOST_ID = 1024;
    private static final int BIND = 11, CONFIGURE = 12, RECONFIGURE = 13;

    private final Activity act;
    private final Ready ready;
    private final AppWidgetHost host;
    private final AppWidgetManager mgr;
    private final Map<Integer, View> views = new HashMap<>();
    private int pending = -1;
    private AppWidgetProviderInfo pendingInfo;

    Widgets(Activity a, Ready r) {
        act = a;
        ready = r;
        host = new AppWidgetHost(a.getApplicationContext(), HOST_ID);
        mgr = AppWidgetManager.getInstance(a);
    }

    void listen(boolean on) {
        try {
            if (on) host.startListening();
            else host.stopListening();
        } catch (RuntimeException ignored) {
            // Sehr grosse Widgets können die Übertragung sprengen; die Anzeige bleibt dann beim alten Stand
        }
    }

    List<AppWidgetProviderInfo> available(Apps apps, Prefs prefs) {
        List<AppWidgetProviderInfo> out = new ArrayList<>();
        for (UserHandle u : act.getSystemService(UserManager.class).getUserProfiles()) {
            for (AppWidgetProviderInfo i : mgr.getInstalledProvidersForProfile(u)) {
                boolean home = (i.widgetCategory & AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN) != 0;
                boolean hidden = (i.widgetFeatures & AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER) != 0;
                if (home && !hidden && !apps.isSecret(i.provider.getPackageName(), u, prefs)) out.add(i);
            }
        }
        return out;
    }

    /** Spalten und Zeilen, die das Widget mindestens braucht. */
    int[] span(AppWidgetProviderInfo i, float[] cell) {
        int w = (int) Math.ceil(i.minWidth / Math.max(1, cell[0]));
        int h = (int) Math.ceil(i.minHeight / Math.max(1, cell[1]));
        if (Build.VERSION.SDK_INT >= 31) {
            if (i.targetCellWidth > 0) w = i.targetCellWidth;
            if (i.targetCellHeight > 0) h = i.targetCellHeight;
        }
        return new int[]{Math.max(1, w), Math.max(1, h)};
    }

    // ------------------------------------------------------------ Hinzufügen

    void add(AppWidgetProviderInfo info) {
        cancel();
        pending = host.allocateAppWidgetId();
        pendingInfo = info;
        if (mgr.bindAppWidgetIdIfAllowed(pending, info.getProfile(), info.provider, null)) {
            bound();
            return;
        }
        Intent i = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pending)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.getProfile());
        try {
            act.startActivityForResult(i, BIND);
        } catch (ActivityNotFoundException | SecurityException e) {
            failed();
        }
    }

    private void bound() {
        AppWidgetProviderInfo i = pendingInfo;
        int optional = AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL
                | AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE;
        if (i.configure == null || (i.widgetFeatures & optional) == optional) done();
        else if (!openConfigure(pending, CONFIGURE)) failed();
    }

    private void done() {
        int id = pending;
        AppWidgetProviderInfo info = pendingInfo;
        pending = -1;
        pendingInfo = null;
        ready.add(id, info);
    }

    private void cancel() {
        if (pending >= 0) host.deleteAppWidgetId(pending);
        pending = -1;
        pendingInfo = null;
    }

    private void failed() {
        cancel();
        Toast.makeText(act, "Widget lässt sich nicht hinzufügen", Toast.LENGTH_SHORT).show();
    }

    void result(int request, int result) {
        if (request != BIND && request != CONFIGURE || pending < 0) return;
        if (result != Activity.RESULT_OK) cancel();
        else if (request == BIND) bound();
        else done();
    }

    private boolean openConfigure(int id, int request) {
        Bundle opts = null;
        if (Build.VERSION.SDK_INT >= 34) {
            // Ab Android 14 muss der Launcher den Start aus dem Widget heraus ausdrücklich erlauben
            opts = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                    .toBundle();
        }
        try {
            host.startAppWidgetConfigureActivityForResult(act, id, 0, request, opts);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    // ------------------------------------------------------------ Anzeigen

    private static int id(Grid.Item i) {
        return Integer.parseInt(i.ref);
    }

    View view(Grid.Item i) {
        int id = id(i);
        View v = views.get(id);
        if (v != null) return v;
        AppWidgetProviderInfo info = mgr.getAppWidgetInfo(id);
        if (info == null) { // App gerade im Update oder deinstalliert; nicht merken, nächstes Mal neu versuchen
            TextView t = Ui.text(act, 13, Ui.textDim, Ui.REGULAR);
            t.setSingleLine(false);
            t.setText("Widget nicht verfügbar");
            t.setGravity(Gravity.CENTER);
            t.setBackground(Ui.round(Ui.withAlpha(Ui.card, 0xD9), 22));
            return t;
        }
        AppWidgetHostView w = host.createView(act, id, info);
        w.setPadding(0, 0, 0, 0);
        w.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View x, Outline o) {
                o.setRoundRect(0, 0, x.getWidth(), x.getHeight(), Ui.dp(22));
            }
        });
        w.setClipToOutline(true);
        views.put(id, w);
        return w;
    }

    /** Meldet dem Widget seine Grösse, aber nur wenn sie sich geändert hat. */
    @SuppressWarnings("deprecation")
    void sized(View v, int w, int h) {
        if (!(v instanceof AppWidgetHostView)) return;
        String size = w + "x" + h;
        if (size.equals(v.getTag())) return;
        v.setTag(size);
        int dw = Math.round(w / Ui.density), dh = Math.round(h / Ui.density);
        ((AppWidgetHostView) v).updateAppWidgetSize(null, dw, dh, dw, dh);
    }

    String label(Grid.Item i) {
        AppWidgetProviderInfo info = mgr.getAppWidgetInfo(id(i));
        return info == null ? "Widget" : info.loadLabel(act.getPackageManager());
    }

    boolean canConfigure(Grid.Item i) {
        AppWidgetProviderInfo info = mgr.getAppWidgetInfo(id(i));
        return info != null && info.configure != null
                && (info.widgetFeatures & AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE) != 0;
    }

    void configure(Grid.Item i) {
        if (!openConfigure(id(i), RECONFIGURE)) {
            Toast.makeText(act, "Einrichten nicht möglich", Toast.LENGTH_SHORT).show();
        }
    }

    void delete(Grid.Item i) {
        views.remove(id(i));
        host.deleteAppWidgetId(id(i));
    }

    /** Nummern freigeben, die nach einem abgebrochenen Hinzufügen übrig geblieben sind. */
    void dropOrphans(Grid g) {
        Set<Integer> used = new HashSet<>();
        for (Grid.Item i : g.items) if (i.kind == Grid.WIDGET) used.add(id(i));
        for (int id : host.getAppWidgetIds()) if (id != pending && !used.contains(id)) host.deleteAppWidgetId(id);
    }
}
