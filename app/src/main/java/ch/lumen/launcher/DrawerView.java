package ch.lumen.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Alle Apps: A–Z oder nach Kategorien (Einstellungen), mit Suchfeld unten in Daumennähe. */
final class DrawerView extends LinearLayout {
    interface Host {
        void open(Apps.App a, View from);
        void appMenu(Apps.App a, View v);
        void askHidden();
        void drawerDrag(float dy);
        void drawerRelease(float velocity);
    }

    private static final int COLS = 4;

    private final Host host;
    private final TextView empty, title;
    private final ListView list;
    private final Letters letters;
    private final EditText search;
    private final Rows rows = new Rows();
    private final int slop;

    /** Zeile mit einem Knopf, für das Vertrauliche Profil. */
    static final class Action {
        final String title, button;
        final Runnable run;

        Action(String title, String button, Runnable run) {
            this.title = title;
            this.button = button;
            this.run = run;
        }
    }

    private List<Apps.App> apps = new ArrayList<>(), recent = new ArrayList<>();
    private boolean secret;       // versteckte Apps sind gerade offen
    private List<Apps.App> hidden = new ArrayList<>(), priv = new ArrayList<>();
    private Action action;
    private final boolean byCategory;

    private float downX, downY;
    private boolean claimed, decided;
    private VelocityTracker velocity;

    DrawerView(Context c, Host host, boolean byCategory) {
        super(c);
        this.host = host;
        this.byCategory = byCategory;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setOrientation(VERTICAL);
        setBackgroundColor(Ui.withAlpha(Ui.bg, 0xF2));

        title = Ui.text(c, 22, Ui.text, Ui.flex(650, 108));
        title.setText("Versteckte Apps");
        title.setPadding(Ui.dp(24), Ui.dp(16), 0, Ui.dp(4));
        title.setAccessibilityHeading(true);
        title.setVisibility(GONE);
        addView(title);

        FrameLayout middle = new FrameLayout(c);
        list = new ListView(c);
        list.setDivider(null);
        list.setSelector(new android.graphics.drawable.ColorDrawable(0));
        list.setVerticalScrollBarEnabled(false);
        list.setOverScrollMode(OVER_SCROLL_NEVER);
        list.setClipToPadding(false);
        list.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(24), Ui.dp(12));
        list.setAdapter(rows);
        list.setItemsCanFocus(true);
        middle.addView(list, new FrameLayout.LayoutParams(-1, -1));
        letters = new Letters(c);
        middle.addView(letters, new FrameLayout.LayoutParams(Ui.dp(24), -1, Gravity.END));
        empty = Ui.text(c, 16, Ui.textFaint, Ui.flex(450, 100));
        empty.setText("Keine App gefunden");
        empty.setVisibility(GONE);
        middle.addView(empty, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        addView(middle, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));

        search = new EditText(c);
        search.setHint("Apps suchen");
        search.setHintTextColor(Ui.textFaint);
        search.setTextColor(Ui.text);
        search.setTypeface(Ui.REGULAR);
        search.setTextSize(TypedValue.COMPLEX_UNIT_DIP, Ui.sp(17));
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        // Die Tastatur soll aus der Suche nichts lernen, Autofill sie nicht lesen
        search.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        search.setImportantForAutofill(IMPORTANT_FOR_AUTOFILL_NO);
        search.setBackground(Ui.round(Ui.cardHi, 26));
        search.setPadding(Ui.dp(22), 0, Ui.dp(22), 0);
        LayoutParams sl = new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(52));
        sl.setMargins(Ui.dp(18), Ui.dp(6), Ui.dp(18), Ui.dp(12));
        addView(search, sl);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int n) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int n) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                build();
                list.setSelection(0);
            }
        });
        // Bewusst ohne sichtbaren Hinweis: führt zu den versteckten Apps
        search.setOnLongClickListener(v -> {
            if (secret || search.length() > 0) return false; // mit Text: normales Einfügen/Markieren
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            hideKeyboard();
            host.askHidden();
            return true;
        });
        search.setOnEditorActionListener((v, id, e) -> {
            if (e != null && e.getAction() != android.view.KeyEvent.ACTION_DOWN) return true;
            Apps.App best = rows.best();
            if (best != null) host.open(best, search);
            return true;
        });
    }

    /** Beide Listen dürfen nur sichtbare Apps enthalten. */
    void setApps(List<Apps.App> a, List<Apps.App> recentApps) {
        apps = a;
        recent = recentApps.subList(0, Math.min(COLS, recentApps.size()));
        build();
    }

    /** Zeigt nach dem Fingerabdruck die versteckten Apps; endet beim Schliessen der App-Liste. */
    void showSecret(List<Apps.App> hiddenApps, List<Apps.App> privateApps, Action a) {
        secret = true;
        hidden = hiddenApps;
        priv = privateApps;
        action = a;
        title.setVisibility(VISIBLE);
        build();
    }

    boolean isSecret() {
        return secret;
    }

    void refresh() {
        rows.notifyDataSetChanged();
    }

    void reset() {
        if (secret) {
            secret = false;
            hidden = new ArrayList<>();
            priv = new ArrayList<>();
            action = null;
            title.setVisibility(GONE);
            build();
        }
        if (search.length() > 0) search.setText("");
        search.clearFocus();
        hideKeyboard();
        list.setSelection(0);
    }

    void focusSearch() {
        search.requestFocus();
        getContext().getSystemService(InputMethodManager.class).showSoftInput(search, 0);
    }

    void hideKeyboard() {
        getContext().getSystemService(InputMethodManager.class).hideSoftInputFromWindow(getWindowToken(), 0);
    }

    // ------------------------------------------------------------ Zeilen

    private static String letter(Apps.App a) {
        char c = a.norm.isEmpty() ? '#' : a.norm.charAt(0);
        return c >= 'a' && c <= 'z' ? String.valueOf((char) (c - 32)) : "#";
    }

    private void build() {
        List<Object> out = new ArrayList<>();
        String q = Search.norm(search.getText().toString());
        List<String> index = new ArrayList<>();
        List<Integer> at = new ArrayList<>();
        String none = "Keine App gefunden";
        if (!q.isEmpty()) {
            List<Apps.App> from = new ArrayList<>(secret ? hidden : apps);
            if (secret) from.addAll(priv);
            List<Apps.App> hits = new ArrayList<>();
            for (Apps.App a : from) if (Search.score(a.norm, q) != Search.NONE) hits.add(a);
            Collections.sort(hits, (x, y) -> Search.score(x.norm, q) - Search.score(y.norm, q)); // stabil: sonst A–Z
            section(out, hits);
        } else if (secret) {
            section(out, hidden);
            if (action != null) out.add(action);
            section(out, priv);
            none = "Noch keine App versteckt";
        } else if (byCategory) {
            recent(out);
            for (int k = 0; k < Categories.NAMES.length; k++) {
                List<Apps.App> in = new ArrayList<>();
                for (Apps.App a : apps) if (a.category == k) in.add(a);
                if (in.isEmpty()) continue;
                out.add(Categories.NAMES[k]);
                section(out, in);
            }
        } else {
            // Durchgehendes Raster; Zeichen und Zahlen zuoberst
            List<Apps.App> sorted = new ArrayList<>(apps);
            Collections.sort(sorted, (x, y) -> letter(x).compareTo(letter(y))); // stabil: „#“ vor „A“
            recent(out);
            if (!recent.isEmpty()) out.add("Alle Apps");
            int first = out.size();
            section(out, sorted);
            for (int i = 0; i < sorted.size(); i++) {
                String l = letter(sorted.get(i));
                if (index.isEmpty() || !index.get(index.size() - 1).equals(l)) {
                    index.add(l);
                    at.add(index.size() == 1 ? 0 : first + i / COLS); // erster Buchstabe: ganz nach oben
                }
            }
        }
        rows.set(out, !q.isEmpty());
        letters.set(index, at);
        empty.setText(none);
        empty.setVisibility(out.isEmpty() && (secret || !q.isEmpty()) ? VISIBLE : GONE);
    }

    private void recent(List<Object> out) {
        if (recent.isEmpty()) return;
        out.add("Zuletzt geöffnet");
        section(out, recent);
    }

    private static void section(List<Object> out, List<Apps.App> in) {
        for (int i = 0; i < in.size(); i += COLS) out.add(new ArrayList<>(in.subList(i, Math.min(in.size(), i + COLS))));
    }

    private final class Rows extends BaseAdapter {
        private List<Object> data = new ArrayList<>();
        private boolean searching;

        void set(List<Object> d, boolean s) {
            data = d;
            searching = s;
            notifyDataSetChanged();
        }

        @SuppressWarnings("unchecked")
        Apps.App best() {
            return searching && !data.isEmpty() ? ((List<Apps.App>) data.get(0)).get(0) : null;
        }

        @Override
        public int getCount() {
            return data.size();
        }

        @Override
        public Object getItem(int i) {
            return data.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public int getViewTypeCount() {
            return 3;
        }

        @Override
        public int getItemViewType(int i) {
            return data.get(i) instanceof String ? 0 : data.get(i) instanceof Action ? 2 : 1;
        }

        @Override
        public boolean areAllItemsEnabled() {
            return false;
        }

        @Override
        public boolean isEnabled(int i) {
            return false; // nur die Kacheln selbst sind antippbar
        }

        @Override
        @SuppressWarnings("unchecked")
        public View getView(int pos, View old, ViewGroup parent) {
            Object o = data.get(pos);
            if (o instanceof String) {
                TextView t = (TextView) old;
                if (t == null) {
                    t = Ui.text(getContext(), 14, Ui.primary, Ui.flex(650, 105));
                    t.setPadding(Ui.dp(10), Ui.dp(16), 0, Ui.dp(4));
                    t.setAccessibilityHeading(true);
                }
                t.setText((String) o);
                return t;
            }
            if (o instanceof Action) {
                Action a = (Action) o;
                LinearLayout l = (LinearLayout) old;
                if (l == null) {
                    l = new LinearLayout(getContext());
                    l.setGravity(Gravity.CENTER_VERTICAL);
                    l.setPadding(Ui.dp(10), Ui.dp(16), 0, Ui.dp(4));
                    l.addView(Ui.text(getContext(), 16, Ui.text, Ui.flex(600, 100)), new LayoutParams(0, -2, 1));
                    TextView b = Ui.text(getContext(), 14, Ui.onPrimaryC, Ui.flex(600, 100));
                    b.setGravity(Gravity.CENTER);
                    b.setPadding(Ui.dp(18), 0, Ui.dp(18), 0);
                    b.setBackground(Ui.pressable(Ui.primaryC, 22));
                    l.addView(b, new LayoutParams(-2, Ui.dp(48)));
                }
                ((TextView) l.getChildAt(0)).setText(a.title);
                TextView b = (TextView) l.getChildAt(1);
                b.setText(a.button);
                b.setOnClickListener(v -> a.run.run());
                return l;
            }
            LinearLayout row = (LinearLayout) old;
            if (row == null) {
                row = new LinearLayout(getContext());
                for (int i = 0; i < COLS; i++) {
                    TileView t = new TileView(getContext(), TileView.LIST, true);
                    t.setOnClickListener(v -> {
                        if (t.app() != null) host.open(t.app(), t);
                    });
                    t.setOnLongClickListener(v -> {
                        if (t.app() == null) return false;
                        t.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                        host.appMenu(t.app(), t);
                        return true;
                    });
                    row.addView(t, new LayoutParams(0, Ui.dp(84), 1));
                }
            }
            List<Apps.App> in = (List<Apps.App>) o;
            for (int i = 0; i < COLS; i++) {
                TileView t = (TileView) row.getChildAt(i);
                t.setVisibility(i < in.size() ? VISIBLE : INVISIBLE);
                t.bind(i < in.size() ? in.get(i) : null);
                t.highlight(searching && pos == 0 && i == 0); // startet mit der Eingabetaste
            }
            return row;
        }
    }

    // ------------------------------------------------------------ Runterziehen schliesst

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
            claimed = false;
            // Nur wenn die Liste ganz oben steht und nicht auf der Buchstabenleiste oder dem Suchfeld
            decided = list.canScrollVertically(-1) && downY > ((View) list.getParent()).getTop()
                    || letters.getVisibility() == VISIBLE && downX > getWidth() - letters.getWidth()
                    || downY > ((View) list.getParent()).getBottom();
            if (velocity != null) velocity.recycle();
            velocity = VelocityTracker.obtain();
        }
        if (velocity != null) velocity.addMovement(e);
        if (!decided && action == MotionEvent.ACTION_MOVE) {
            float dx = e.getX() - downX, dy = e.getY() - downY;
            if (Math.hypot(dx, dy) > slop) {
                decided = true;
                if (dy > Math.abs(dx)) {
                    claimed = true;
                    downY = e.getRawY();
                    hideKeyboard();
                    MotionEvent c = MotionEvent.obtain(e);
                    c.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(c);
                    c.recycle();
                }
            }
        }
        if (!claimed) return super.dispatchTouchEvent(e);
        // Rohkoordinaten: die Ansicht selbst bewegt sich unter dem Finger mit
        if (action == MotionEvent.ACTION_MOVE) {
            host.drawerDrag(e.getRawY() - downY);
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            velocity.computeCurrentVelocity(1000);
            float v = velocity.getYVelocity(), way = e.getRawY() - downY;
            // Tempo aus lokalen Koordinaten ist hier unbrauchbar, darum zählt vor allem der Weg
            host.drawerRelease(action == MotionEvent.ACTION_CANCEL ? 0
                    : way > Ui.dp(60) ? Math.max(Math.abs(v), Ui.dp(900)) : 0);
        }
        return true;
    }

    // ------------------------------------------------------------ Buchstabenleiste

    private final class Letters extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private List<String> index = new ArrayList<>();
        private List<Integer> at = new ArrayList<>();
        private int active = -1;

        Letters(Context c) {
            super(c);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Ui.flex(600, 100));
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void set(List<String> i, List<Integer> a) {
            index = i;
            at = a;
            active = -1;
            setVisibility(i.size() > 3 ? VISIBLE : GONE);
            invalidate();
        }

        private float step() {
            return Math.min(Ui.dp(22), getHeight() / (float) Math.max(1, index.size()));
        }

        private float top() {
            return (getHeight() - step() * index.size()) / 2f;
        }

        @Override
        protected void onDraw(Canvas c) {
            float s = step();
            p.setTextSize(Math.min(Ui.dp(11), s * 0.8f));
            float base = (s - p.ascent() - p.descent()) / 2f;
            for (int i = 0; i < index.size(); i++) {
                p.setColor(i == active ? Ui.primary : Ui.textFaint);
                c.drawText(index.get(i), getWidth() / 2f, top() + i * s + base, p);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (index.isEmpty()) return false;
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                active = -1;
            } else {
                int i = Math.max(0, Math.min(index.size() - 1, (int) ((e.getY() - top()) / step())));
                if (i != active) {
                    active = i;
                    list.setSelection(at.get(i));
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                }
            }
            invalidate();
            return true;
        }
    }
}
