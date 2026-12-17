package io.azhal.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * The home screen's own status row, drawn in place of the system one:
 * clock and the silent bell on the right, battery pill with the percentage
 * inside, Wi-Fi and signal on the left, all kept clear of the screen corners.
 */
final class StatusRow extends View {
    private static final Locale ARABIC = Locale.forLanguageTag("ar-SA-u-nu-arab");

    private final float dp;
    private final Paint clock = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint white = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint number = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Path path = new Path();
    private int level = 100;
    private boolean wifi, cellular = true, silent;

    private final BroadcastReceiver watcher = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())) {
                int scale = Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
                level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) * 100 / scale;
            }
            readRinger();
            invalidate();
        }
    };

    private final ConnectivityManager.NetworkCallback network = new ConnectivityManager.NetworkCallback() {
        @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities caps) {
            wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
            cellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
            postInvalidate();
        }

        @Override public void onLost(Network n) {
            wifi = false;
            postInvalidate();
        }
    };

    StatusRow(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        float sp = c.getResources().getDisplayMetrics().scaledDensity;
        clock.setColor(0xFFFFFFFF);
        clock.setTextSize(16.5f * sp);
        clock.setTypeface(Typeface.create(Typeface.DEFAULT, 600, false));
        clock.setTextAlign(Paint.Align.RIGHT);
        white.setColor(0xFFFFFFFF);
        dim.setColor(0x61FFFFFF);
        line.setColor(0xFFFFFFFF);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        number.setColor(0xE6000000);
        number.setTextSize(11.5f * sp);
        number.setTypeface(Typeface.DEFAULT_BOLD);
        number.setTextAlign(Paint.Align.CENTER);
    }

    private void readRinger() {
        AudioManager am = (AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
        silent = am != null && am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        IntentFilter f = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        f.addAction(AudioManager.RINGER_MODE_CHANGED_ACTION);
        getContext().registerReceiver(watcher, f);
        readRinger();
        try {
            ConnectivityManager cm = (ConnectivityManager) getContext().getSystemService(Context.CONNECTIVITY_SERVICE);
            cm.registerDefaultNetworkCallback(network);
        } catch (RuntimeException ignored) {
            // the signal bars stay on
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        getContext().unregisterReceiver(watcher);
        try {
            ConnectivityManager cm = (ConnectivityManager) getContext().getSystemService(Context.CONNECTIVITY_SERVICE);
            cm.unregisterNetworkCallback(network);
        } catch (RuntimeException ignored) {
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), cy = getHeight() / 2f;
        float margin = 36 * dp;

        // right: clock, then the bell when the phone is silenced
        String time = new SimpleDateFormat("h:mm", ARABIC).format(new Date());
        float right = w - margin;
        c.drawText(time, right, cy - (clock.ascent() + clock.descent()) / 2f, clock);
        if (silent) {
            float b = 7 * dp, cx = right - clock.measureText(time) - 9 * dp - b;
            path.rewind();
            path.moveTo(cx - 0.8f * b, cy + 0.5f * b);
            path.lineTo(cx - 0.55f * b, cy + 0.15f * b);
            path.arcTo(cx - 0.55f * b, cy - 0.8f * b, cx + 0.55f * b, cy + 0.3f * b, 180, 180, false);
            path.lineTo(cx + 0.8f * b, cy + 0.5f * b);
            path.close();
            c.drawPath(path, white);
            c.drawCircle(cx, cy + 0.78f * b, 0.17f * b, white);
            line.setStrokeWidth(1.6f * dp);
            c.drawLine(cx - 0.9f * b, cy - 0.9f * b, cx + 0.9f * b, cy + 0.9f * b, line);
        }

        // left: battery pill with the number inside, Wi-Fi, signal
        float bw = 31 * dp, bh = 15.5f * dp, x = margin + 3 * dp;
        c.drawRoundRect(x - 3 * dp, cy - 2.2f * dp, x, cy + 2.2f * dp, dp, dp, dim);
        box.set(x, cy - bh / 2, x + bw, cy + bh / 2);
        c.drawRoundRect(box, bh / 2, bh / 2, dim);
        c.save();
        c.clipRect(x + bw * (1 - level / 100f), box.top, x + bw, box.bottom);
        c.drawRoundRect(box, bh / 2, bh / 2, white);
        c.restore();
        c.drawText(String.format(ARABIC, "%d", level), box.centerX(),
                cy - (number.ascent() + number.descent()) / 2f, number);
        x += bw + 8 * dp;

        if (wifi) {
            float base = cy + 5 * dp, mid = x + 8 * dp;
            line.setStrokeWidth(2.2f * dp);
            for (int i = 1; i <= 3; i++) {
                float r = i * 4.2f * dp;
                c.drawArc(mid - r, base - r, mid + r, base + r, 228, 84, false, line);
            }
            c.drawCircle(mid, base, 1.4f * dp, white);
            x += 23 * dp;
        }
        if (cellular || !wifi) {
            float bottom = cy + 5.5f * dp;
            for (int i = 0; i < 4; i++) {
                float h = (4 + i * 2.5f) * dp, left = x + i * 5 * dp;
                c.drawRoundRect(left, bottom - h, left + 3 * dp, bottom, dp, dp, white);
            }
        }
    }
}
