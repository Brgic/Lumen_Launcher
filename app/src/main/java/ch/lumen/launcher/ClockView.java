package ch.lumen.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Date;
import java.util.Locale;

/** Uhr und Datum. Aktualisiert sich nur einmal pro Minute und nur, wenn sie sichtbar ist. */
final class ClockView extends LinearLayout {
    private final TextView time, date;
    private final BroadcastReceiver tick = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            update();
        }
    };

    ClockView(Context c) {
        super(c);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        setClickable(true);
        setBackground(Ui.pressable(0, 28));
        time = Ui.text(c, 72, Ui.text, Ui.flex(300, 110));
        date = Ui.text(c, 16, Ui.primary, Ui.flex(520, 100));
        addView(time, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(6);
        addView(date, lp);
        update();
    }

    void update() {
        Date now = new Date();
        boolean h24 = DateFormat.is24HourFormat(getContext());
        time.setText(DateFormat.format(h24 ? "HH:mm" : "h:mm", now));
        date.setText(DateFormat.format(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM"), now));
        setContentDescription(time.getText() + ", " + date.getText());
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        getContext().registerReceiver(tick, f); // nur geschützte System-Meldungen
        update();
    }

    @Override
    protected void onDetachedFromWindow() {
        getContext().unregisterReceiver(tick);
        super.onDetachedFromWindow();
    }
}
