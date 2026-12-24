package ch.lumen.launcher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Startseiten mit fester Leiste: seitlich blättern, hochwischen für die App-Liste,
 * lange drücken zum Verschieben oder für das Menü.
 */
final class HomeView extends ViewGroup {
    interface Host {
        void open(Apps.App a, View from);
        void openClock(View from);
        void openFolder(Grid.Item i);
        String folderName(Grid.Item a, Grid.Item b);
        View widget(Grid.Item i);
        void widgetSize(Grid.Item i, View v, int w, int h);
        void itemMenu(Grid.Item i, View v, int x, int y);
        void emptyMenu(int x, int y);
        void gridChanged();
        void drawerDrag(float dy);
        void drawerRelease(float velocity);
        void openDrawer();
    }

    private static final int IDLE = 0, PAGING = 1, DRAWER = 2, IGNORE = 3, LIFTED = 4, DRAGGING = 5, CHILD = 6;
    private static final long MERGE_DELAY = 450;

    private final Host host;
    private final Apps apps;
    private final Map<Grid.Item, View> views = new HashMap<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int slop, minFling, maxFling;
    private Grid grid = new Grid();
    private boolean labels = true;

    private int insetTop, insetBottom;
    private float offset;          // waagrechte Position in Pixeln
    private ValueAnimator anim;

    // Berührung
    private int mode = IDLE, pointer;
    private boolean claimed;
    private float downX, downY, lastX, lastY, startOffset;
    private VelocityTracker velocity;
    private final Runnable longPress = this::onLongPress;

    // Verschieben
    private Grid.Item lifted;
    private View liftedView;
    private float grabX, grabY;
    private int targetPage, targetCol = -1, targetRow;
    private int edge;
    private Grid.Item hover;       // App oder Ordner unter dem Finger
    private boolean merging;       // lange genug darüber: Loslassen legt in den Ordner
    private final Runnable mergeReady = this::onMergeReady;
    private final Runnable flip = this::flipPage;

    HomeView(Context c, Host host, Apps apps) {
        super(c);
        this.host = host;
        this.apps = apps;
        ViewConfiguration vc = ViewConfiguration.get(c);
        slop = vc.getScaledTouchSlop();
        minFling = vc.getScaledMinimumFlingVelocity() * 4;
        maxFling = vc.getScaledMaximumFlingVelocity();
        setWillNotDraw(false);
        setClipChildren(false);
    }

    void insets(int top, int bottom) {
        if (top == insetTop && bottom == insetBottom) return;
        insetTop = top;
        insetBottom = bottom;
        requestLayout();
    }

    Grid grid() {
        return grid;
    }

    int page() {
        return getWidth() == 0 ? 0 : Math.max(0, Math.min(grid.pages() - 1, Math.round(offset / getWidth())));
    }

    /** Baut die Kacheln neu auf. */
    void show(Grid g, boolean withLabels) {
        abortDrag();
        grid = g;
        labels = withLabels;
        removeAllViews();
        views.clear();
        for (Grid.Item i : grid.items) addViewFor(i);
        offset = Math.min(offset, (grid.pages() - 1) * (float) getWidth());
        requestLayout();
        invalidate();
    }

    /** Symbole sind fertig geladen oder Apps haben sich geändert. */
    void rebind() {
        for (Map.Entry<Grid.Item, View> e : views.entrySet()) {
            if (e.getValue() instanceof TileView) bind((TileView) e.getValue(), e.getKey());
        }
        scrolled();
    }

    void refreshClock() {
        for (View v : views.values()) if (v instanceof ClockView) ((ClockView) v).update();
    }

    private void bind(TileView t, Grid.Item i) {
        if (i.kind == Grid.FOLDER) {
            List<Apps.App> in = new ArrayList<>();
            for (String k : i.folderApps()) {
                Apps.App a = apps.find(k);
                if (a != null) in.add(a);
            }
            t.bindFolder(i.folderName(), in);
        } else {
            t.bind(apps.find(i.ref));
        }
        t.setVisibility(t.known() ? VISIBLE : INVISIBLE);
    }

    private void addViewFor(Grid.Item i) {
        View v;
        if (i.kind == Grid.CLOCK) {
            v = new ClockView(getContext());
            v.setOnClickListener(x -> host.openClock(x));
        } else if (i.kind == Grid.WIDGET) {
            v = host.widget(i); // wird wiederverwendet, darum Reste vom Verschieben zurücksetzen
            v.animate().setListener(null).cancel();
            v.setScaleX(1);
            v.setScaleY(1);
            v.setAlpha(1);
            v.setElevation(0);
        } else {
            TileView t = new TileView(getContext(), i.page == Grid.DOCK ? TileView.DOCK : TileView.HOME, labels);
            bind(t, i);
            t.setOnClickListener(x -> {
                if (i.kind == Grid.FOLDER) host.openFolder(i);
                else if (t.app() != null) host.open(t.app(), t);
            });
            v = t;
        }
        // Für TalkBack: Menü auch ohne Wischgesten erreichbar (Widgets bringen eigene Elemente mit)
        if (i.kind != Grid.WIDGET) v.setAccessibilityDelegate(new AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View h, AccessibilityNodeInfo n) {
                super.onInitializeAccessibilityNodeInfo(h, n);
                n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_LONG_CLICK);
            }

            @Override
            public boolean performAccessibilityAction(View h, int action, android.os.Bundle args) {
                if (action == AccessibilityNodeInfo.ACTION_LONG_CLICK) {
                    menuFor(i, h);
                    return true;
                }
                return super.performAccessibilityAction(h, action, args);
            }
        });
        views.put(i, v);
        addView(v);
    }

    private void menuFor(Grid.Item i, View v) {
        int[] at = new int[2];
        v.getLocationInWindow(at);
        host.itemMenu(i, v, at[0] + v.getWidth() / 2, at[1]);
    }

    // ------------------------------------------------------------ Masse

    /** Breite und Höhe eines Rasterfelds in Pixeln. */
    float[] cellSize() {
        return new float[]{(getWidth() - 2f * side()) / grid.cols, (gridBottom() - gridTop()) / (float) grid.rows};
    }

    private int side() {
        return Ui.dp(14);
    }

    private int dockHeight() {
        return Ui.dp(76);
    }

    private int dockTop() {
        return getHeight() - insetBottom - dockHeight() - Ui.dp(8);
    }

    private int gridTop() {
        return insetTop + Ui.dp(8);
    }

    private int gridBottom() {
        return dockTop() - Ui.dp(30); // Platz für die Seitenpunkte
    }

    /** Rechteck eines Elements, ohne Verschiebung durch das Blättern. */
    private void cell(int page, int col, int row, int w, int h, RectF out) {
        float width = getWidth() - 2f * side();
        if (page == Grid.DOCK) {
            float cw = width / grid.dockSlots;
            out.set(side() + col * cw, dockTop(), side() + (col + 1) * cw, dockTop() + dockHeight());
            out.inset(Ui.dp(6), Ui.dp(6));
        } else {
            float cw = width / grid.cols, ch = (gridBottom() - gridTop()) / (float) grid.rows;
            out.set(side() + col * cw, gridTop() + row * ch, side() + (col + w) * cw, gridTop() + (row + h) * ch);
            out.inset(Ui.dp(4), Ui.dp(4));
        }
    }

    @Override
    protected void onMeasure(int ws, int hs) {
        setMeasuredDimension(MeasureSpec.getSize(ws), MeasureSpec.getSize(hs));
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        if (ow > 0) offset = offset / ow * w;
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        for (Map.Entry<Grid.Item, View> e : views.entrySet()) place(e.getKey(), e.getValue());
        scrolled();
    }

    private void place(Grid.Item i, View v) {
        cell(i.page, i.col, i.row, i.w, i.h, rect);
        int w = Math.max(0, Math.round(rect.width())), h = Math.max(0, Math.round(rect.height()));
        v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        int x = Math.round(rect.left), y = Math.round(rect.top);
        v.layout(x, y, x + w, y + h);
        if (i.kind == Grid.WIDGET && w > 0 && h > 0) host.widgetSize(i, v, w, h);
    }

    /** Beim Blättern werden die Kacheln nur verschoben, nicht neu berechnet. */
    private void scrolled() {
        int w = getWidth();
        for (Map.Entry<Grid.Item, View> e : views.entrySet()) {
            Grid.Item i = e.getKey();
            View v = e.getValue();
            if (v == liftedView && mode == DRAGGING) continue;
            float x = i.page == Grid.DOCK ? 0 : i.page * (float) w - offset;
            v.setTranslationX(x);
            v.setTranslationY(0);
            // Nicht sichtbare Seiten aus Zeichnen und TalkBack heraushalten
            boolean near = Math.abs(x) < w || w == 0;
            boolean known = !(v instanceof TileView) || ((TileView) v).known();
            v.setVisibility(near && known ? VISIBLE : INVISIBLE);
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        // Leiste
        rect.set(side(), dockTop(), getWidth() - side(), dockTop() + dockHeight());
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Ui.withAlpha(Ui.cardHi, 0xD9));
        c.drawRoundRect(rect, Ui.dp(28), Ui.dp(28), paint);

        // Seitenpunkte: der aktive ist ein Lichtstreifen
        int n = Math.max(grid.pages(), mode == DRAGGING ? shownPages() : 1);
        if (n > 1 && getWidth() > 0) {
            float dot = Ui.dp(6), gap = Ui.dp(8), wide = Ui.dp(18), pos = offset / getWidth();
            float total = n * dot + (n - 1) * gap + (wide - dot);
            float x = (getWidth() - total) / 2f, y = gridBottom() + Ui.dp(12);
            for (int i = 0; i < n; i++) {
                float on = Math.max(0, 1 - Math.abs(pos - i));
                float w = dot + (wide - dot) * on;
                paint.setColor(on > 0.5f ? Ui.primary : Ui.withAlpha(Ui.text, 0x66));
                rect.set(x, y, x + w, y + dot);
                c.drawRoundRect(rect, dot / 2, dot / 2, paint);
                x += w + gap;
            }
        }

        // Ziel beim Verschieben
        if (mode == DRAGGING && targetCol >= 0) {
            cell(targetPage, targetCol, targetRow, lifted.w, lifted.h, rect);
            if (targetPage != Grid.DOCK) rect.offset(targetPage * (float) getWidth() - offset, 0);
            if (merging) rect.inset(-Ui.dp(4), -Ui.dp(4)); // Ordner: grösser und kräftiger
            paint.setColor(Ui.withAlpha(Ui.primary, merging ? 0x80 : 0x33));
            c.drawRoundRect(rect, Ui.dp(22), Ui.dp(22), paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(2));
            paint.setColor(Ui.primary);
            c.drawRoundRect(rect, Ui.dp(22), Ui.dp(22), paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    // ------------------------------------------------------------ Berührung

    /**
     * Gesten werden hier zentral erkannt. Sobald eine Geste feststeht, bekommen die Kacheln ein
     * „Abbruch“ und sehen den Rest nicht mehr; vorher funktionieren Tippen und Welleneffekt normal.
     */
    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        boolean before = claimed;
        track(e);
        if (claimed) {
            if (!before && e.getActionMasked() != MotionEvent.ACTION_DOWN) cancelChildren();
            return true;
        }
        super.dispatchTouchEvent(e);
        return true;
    }

    private void cancelChildren() {
        long t = SystemClock.uptimeMillis();
        MotionEvent c = MotionEvent.obtain(t, t, MotionEvent.ACTION_CANCEL, 0, 0, 0);
        super.dispatchTouchEvent(c);
        c.recycle();
    }

    private void track(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            abortDrag();
            removeCallbacks(longPress);
            pointer = e.getPointerId(0);
            downX = lastX = e.getX();
            downY = lastY = e.getY();
            if (velocity != null) velocity.recycle();
            velocity = VelocityTracker.obtain();
            velocity.addMovement(e);
            claimed = false;
            mode = IDLE;
            if (anim != null && anim.isRunning()) { // laufendes Blättern festhalten
                anim.cancel();
                startPaging();
                claimed = true;
            } else {
                postDelayed(longPress, ViewConfiguration.getLongPressTimeout());
            }
            return;
        }
        int at = e.findPointerIndex(pointer);
        boolean ends = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                || (action == MotionEvent.ACTION_POINTER_UP && e.getActionIndex() == at);
        if (velocity != null) velocity.addMovement(e);
        if (at >= 0) {
            lastX = e.getX(at);
            lastY = e.getY(at);
        }
        if (!ends) {
            move();
            return;
        }
        removeCallbacks(longPress);
        float vx = 0, vy = 0;
        if (velocity != null) {
            velocity.computeCurrentVelocity(1000, maxFling);
            vx = velocity.getXVelocity(pointer);
            vy = velocity.getYVelocity(pointer);
            velocity.recycle();
            velocity = null;
        }
        boolean cancel = action == MotionEvent.ACTION_CANCEL;
        int was = mode;
        mode = IDLE;
        switch (was) {
            case PAGING:
                settle(cancel ? 0 : vx);
                break;
            case DRAWER:
                host.drawerRelease(cancel ? 0 : vy);
                break;
            case LIFTED: {
                Grid.Item i = lifted;
                View v = liftedView;
                drop(false);
                if (!cancel) menuFor(i, v);
                break;
            }
            case DRAGGING:
                drop(!cancel);
                break;
        }
        if (action == MotionEvent.ACTION_POINTER_UP) { // Rest der Geste mit anderem Finger nicht mehr werten
            mode = IGNORE;
            claimed = true;
            pointer = -1;
        }
    }

    private void startPaging() {
        mode = PAGING;
        startOffset = offset;
        downX = lastX;
    }

    private void move() {
        float dx = lastX - downX, dy = lastY - downY;
        if (mode == IDLE && Math.hypot(dx, dy) > slop) {
            removeCallbacks(longPress);
            if (Math.abs(dy) >= Math.abs(dx) && widgetScrolls(dy < 0 ? 1 : -1)) {
                mode = CHILD; // Liste in einem Widget selbst scrollen lassen
                return;
            }
            claimed = true;
            if (Math.abs(dx) > Math.abs(dy)) startPaging();
            else if (dy < 0) {
                mode = DRAWER;
                downY = lastY;
            } else mode = IGNORE; // Runterwischen: wird mit den Gesten belegt
            return;
        }
        switch (mode) {
            case PAGING: {
                float o = startOffset - (lastX - downX), max = (grid.pages() - 1) * (float) getWidth();
                if (o < 0) o /= 3; // Gummiband am Rand
                else if (o > max) o = max + (o - max) / 3;
                offset = o;
                scrolled();
                break;
            }
            case DRAWER:
                host.drawerDrag(lastY - downY);
                break;
            case LIFTED:
                if (Math.hypot(dx, dy) > slop) {
                    mode = DRAGGING;
                    drag();
                }
                break;
            case DRAGGING:
                drag();
                break;
        }
    }

    /** Liegt unter dem Finger ein Widget, das in diese Richtung noch scrollen kann? */
    private boolean widgetScrolls(int direction) {
        for (Map.Entry<Grid.Item, View> e : views.entrySet()) {
            View v = e.getValue();
            if (e.getKey().kind != Grid.WIDGET || v.getVisibility() != VISIBLE) continue;
            float x = downX - v.getX(), y = downY - v.getY();
            if (x >= 0 && y >= 0 && x < v.getWidth() && y < v.getHeight()) return scrolls(v, x, y, direction);
        }
        return false;
    }

    private static boolean scrolls(View v, float x, float y, int direction) {
        if (v.canScrollVertically(direction)) return true;
        if (!(v instanceof ViewGroup)) return false;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            float cx = x + g.getScrollX() - c.getX(), cy = y + g.getScrollY() - c.getY();
            if (c.getVisibility() == VISIBLE && cx >= 0 && cy >= 0 && cx < c.getWidth() && cy < c.getHeight()
                    && scrolls(c, cx, cy, direction)) return true;
        }
        return false;
    }

    private void settle(float vx) {
        int w = Math.max(1, getWidth()), from = Math.round(startOffset / w);
        int to = Math.round(offset / w);
        if (Math.abs(vx) > minFling) {
            // Zurückzucken gegen die Zugrichtung bleibt auf der Seite
            to = vx < 0 ? (int) Math.floor(offset / w) + 1 : (int) Math.ceil(offset / w) - 1;
            to = Math.max(from - 1, Math.min(from + 1, to));
        }
        scrollTo(to);
    }

    void scrollTo(int page) {
        float to = Math.max(0, Math.min(Math.max(grid.pages(), mode == DRAGGING ? shownPages() : 1) - 1, page))
                * (float) getWidth();
        if (anim != null) anim.cancel();
        if (to == offset) return;
        anim = ValueAnimator.ofFloat(offset, to);
        anim.setDuration(280);
        anim.setInterpolator(new DecelerateInterpolator(2f));
        anim.addUpdateListener(a -> {
            offset = (float) a.getAnimatedValue();
            scrolled();
            if (mode == DRAGGING) target();
        });
        anim.start();
    }

    // ------------------------------------------------------------ Lange drücken und verschieben

    private void onLongPress() {
        if (mode != IDLE) return;
        claimed = true;
        cancelChildren();
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        lifted = null;
        for (Map.Entry<Grid.Item, View> e : views.entrySet()) {
            View v = e.getValue();
            if (v.getVisibility() != VISIBLE) continue;
            float x = lastX - v.getLeft() - v.getTranslationX(), y = lastY - v.getTop();
            if (x >= 0 && y >= 0 && x < v.getWidth() && y < v.getHeight()) {
                lifted = e.getKey();
                liftedView = v;
                grabX = x;
                grabY = y;
            }
        }
        if (lifted == null) {
            mode = IGNORE;
            int[] at = new int[2];
            getLocationInWindow(at);
            host.emptyMenu(at[0] + (int) lastX, at[1] + (int) lastY);
            return;
        }
        mode = LIFTED;
        downX = lastX;
        downY = lastY;
        liftedView.bringToFront();
        liftedView.setElevation(Ui.dp(8));
        liftedView.animate().scaleX(1.08f).scaleY(1.08f).setDuration(120).start();
    }

    /** Beim Verschieben ist hinten eine leere Seite zusätzlich erreichbar. */
    private int shownPages() {
        return grid.pages() + 1;
    }

    private void drag() {
        liftedView.setTranslationX(lastX - grabX - liftedView.getLeft());
        liftedView.setTranslationY(lastY - grabY - liftedView.getTop());
        target();
        int zone = Ui.dp(26);
        int side = lastY > dockTop() ? 0 : lastX < zone ? -1 : lastX > getWidth() - zone ? 1 : 0;
        if (side != edge) {
            edge = side;
            removeCallbacks(flip);
            if (side != 0) postDelayed(flip, 500);
        }
    }

    private void flipPage() {
        if (mode != DRAGGING || edge == 0) return;
        scrollTo(Math.round(offset / getWidth()) + edge);
        postDelayed(flip, 900);
    }

    private void target() {
        float cx = lastX - grabX + liftedView.getWidth() / 2f, cy = lastY - grabY + liftedView.getHeight() / 2f;
        float width = getWidth() - 2f * side();
        int page, col, row;
        if (cy > dockTop() - Ui.dp(12) && lifted.w == 1 && lifted.h == 1 && lifted.dockable()) {
            page = Grid.DOCK;
            col = (int) ((cx - side()) / (width / grid.dockSlots));
            col = Math.max(0, Math.min(grid.dockSlots - 1, col));
            row = 0;
        } else {
            page = Math.max(0, Math.min(shownPages() - 1, Math.round(offset / getWidth())));
            float cw = width / grid.cols, ch = (gridBottom() - gridTop()) / (float) grid.rows;
            col = Math.round((cx - side()) / cw - lifted.w / 2f);
            row = Math.round((cy - gridTop()) / ch - lifted.h / 2f);
            col = Math.max(0, Math.min(grid.cols - lifted.w, col));
            row = Math.max(0, Math.min(grid.rows - lifted.h, row));
        }
        boolean ok = grid.canMove(lifted, page, col, row);
        Grid.Item under = grid.at(page, col, row);
        if (!Grid.canMerge(lifted, under)) under = null;
        if (under != hover) {
            removeCallbacks(mergeReady);
            hover = under;
            merging = false;
            if (under != null) postDelayed(mergeReady, MERGE_DELAY);
        }
        targetPage = page;
        targetCol = ok ? col : -1;
        targetRow = row;
        invalidate();
    }

    private void onMergeReady() {
        if (mode != DRAGGING || hover == null) return;
        merging = true;
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        invalidate();
    }

    private void drop(boolean apply) {
        removeCallbacks(flip);
        removeCallbacks(mergeReady);
        Grid.Item into = merging ? hover : null;
        hover = null;
        merging = false;
        edge = 0;
        Grid.Item i = lifted;
        View v = liftedView;
        if (i == null) return;
        lifted = null;
        liftedView = null;
        float x = v.getX(), y = v.getY();
        boolean changed;
        if (apply && into != null) {
            changed = grid.merge(i, into, host.folderName(into, i));
            if (changed) i = into; // ab hier zählt der Ordner
        } else {
            changed = apply && targetCol >= 0 && grid.move(i, targetPage, targetCol, targetRow);
        }
        targetCol = -1;
        if (changed) {
            int page = page(), before = grid.pages();
            grid.closeEmptyPages();
            host.gridChanged();
            show(grid, labels); // Leiste und Seite haben verschiedene Kacheln
            if (grid.pages() != before) page = i.page == Grid.DOCK ? Math.min(page, grid.pages() - 1) : i.page;
            if (anim != null) anim.cancel();
            offset = page * (float) getWidth();
            View now = views.get(i);
            if (now == null) return;
            now.addOnLayoutChangeListener(new OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View n, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                    n.removeOnLayoutChangeListener(this);
                    n.setAlpha(0.4f);
                    n.animate().alpha(1).setDuration(160).start();
                }
            });
            return;
        }
        // zurück an den alten Platz
        if (anim != null && anim.isRunning()) anim.end();
        scrollTo(page());
        v.setElevation(0);
        float back = i.page == Grid.DOCK ? 0 : i.page * (float) getWidth() - offset;
        v.setTranslationX(x - v.getLeft());
        v.setTranslationY(y - v.getTop());
        v.animate().translationX(back).translationY(0).scaleX(1).scaleY(1).setDuration(180)
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator a) {
                        v.animate().setListener(null);
                        scrolled();
                    }
                }).start();
    }

    private void abortDrag() {
        removeCallbacks(flip);
        removeCallbacks(longPress);
        if (lifted != null) {
            mode = IDLE;
            drop(false);
        }
    }

    // ------------------------------------------------------------ TalkBack: Seiten und App-Liste

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo n) {
        super.onInitializeAccessibilityNodeInfo(n);
        n.setScrollable(true);
        if (page() < grid.pages() - 1) n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        if (page() > 0) n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
        n.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_EXPAND, "Alle Apps öffnen"));
    }

    @Override
    public boolean performAccessibilityAction(int action, android.os.Bundle args) {
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) {
            scrollTo(page() + 1);
            return true;
        }
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            scrollTo(page() - 1);
            return true;
        }
        if (action == AccessibilityNodeInfo.ACTION_EXPAND) {
            host.openDrawer();
            return true;
        }
        return super.performAccessibilityAction(action, args);
    }
}
