package io.azhal.launcher;

import android.animation.TimeInterpolator;
import android.app.Activity;
import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.app.WallpaperManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Insets;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.UserHandle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.Menu;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.InputStream;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * OS azhal home screen: a right-to-left 4 x 6 grid of glass icons, folders,
 * a battery widget, a search pill and a glass dock.
 */
public class Home extends Activity {
    private static final int COLS = 4;
    private static final int ROWS = 6;
    private static final int WALLPAPER_VERSION = 8;
    private static final String AZHAL_APP = "io.azhal.app";
    private static final Locale ARABIC = Locale.forLanguageTag("ar-SA-u-nu-arab");
    private static final int RING_GREEN = 0xFF30D158, RING_EMPTY = 0xFF2C2C2E;
    /** The darker glass of the dock, the widget and the search pill: black 55%. */
    private static final int DARK_FILL = 0x8C000000, DARK_LIFT = 0x0DFFFFFF;
    private static final int BADGE_RED = 0xFFFF3B30;
    /** Long shapes use a softer exponent than the device (5), or they look boxy next to the reference. */
    private static final double DOCK_EXPONENT = 3.2, PILL_EXPONENT = 2.0;
    /** Folder made on first run so the screen is not one flat list. */
    private static final String[] SEED_FOLDER = {
            "com.google.android.apps.docs", "com.google.android.googlequicksearchbox",
            "com.google.android.apps.photos", "com.google.android.apps.youtube.music",
            "com.google.android.apps.safetyhub",
    };

    /** Settles like a spring: overshoots once, then rests. */
    private static final TimeInterpolator SPRING = t -> (float) (1 - Math.exp(-7 * t) * Math.cos(11 * t));

    private static final class Folder {
        String name;
        final List<String> keys = new ArrayList<>();
    }

    private static final class Badge {
        TextView view;
        final List<String> packages = new ArrayList<>();
    }

    private LauncherApps launcherApps;
    private FrameLayout root, content, overlay;
    private Pager pager;
    private View pill;
    private BatteryView battery;
    private StatusRow statusRow;
    private boolean ownStatus;
    private float downX, downY;
    private long downAt;
    private float dp;
    private int insetTop = -1, insetBottom = -1;
    private int W, H, icon, pad, pitch, rowPitch, gridLeft, gridTop, pageCount = 1;
    private final Map<String, Bitmap> iconCache = new HashMap<>();
    private final Map<String, LauncherActivityInfo> byKey = new HashMap<>();
    private final List<LauncherActivityInfo> allApps = new ArrayList<>();
    private final List<Folder> folders = new ArrayList<>();
    private final List<Badge> badges = new ArrayList<>();
    private Bitmap wallpaperCopy;
    private Runnable dismiss;
    private final Handler main = new Handler(Looper.getMainLooper());

    private final Runnable reload = this::build;
    private Runnable badgePing;

    private final LauncherApps.Callback packageWatcher = new LauncherApps.Callback() {
        @Override public void onPackageRemoved(String p, UserHandle u) { changed(p); }
        @Override public void onPackageAdded(String p, UserHandle u) { changed(p); }
        @Override public void onPackageChanged(String p, UserHandle u) { changed(p); }
        @Override public void onPackagesAvailable(String[] p, UserHandle u, boolean r) { changed(null); }
        @Override public void onPackagesUnavailable(String[] p, UserHandle u, boolean r) { changed(null); }
    };

    private final BroadcastReceiver batteryWatcher = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0);
            int scale = Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
            batteryLevel = level * 100 / scale;
            if (battery != null) battery.invalidate();
        }
    };
    private int batteryLevel = 100;

    private void changed(String pkg) {
        if (pkg == null) iconCache.clear();
        else {
            List<String> drop = new ArrayList<>();
            for (String k : iconCache.keySet()) if (k.contains(":" + pkg + "/")) drop.add(k);
            for (String k : drop) iconCache.remove(k);
        }
        main.removeCallbacks(reload);
        main.postDelayed(reload, 250);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        dp = getResources().getDisplayMetrics().density;
        launcherApps = (LauncherApps) getSystemService(LAUNCHER_APPS_SERVICE);
        readSwitches(getIntent());

        Window w = getWindow();
        w.setDecorFitsSystemWindows(false);
        w.setNavigationBarContrastEnforced(false);
        w.setStatusBarContrastEnforced(false);
        WindowManager.LayoutParams lp = w.getAttributes();
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        w.setAttributes(lp);

        // Cells are placed by hand, right to left, so the containers stay LTR.
        root = new FrameLayout(this);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        content = new FrameLayout(this);
        overlay = new FrameLayout(this);
        overlay.setVisibility(View.GONE);
        root.addView(content, match());
        ownStatus = prefs().getBoolean("statusbar", true);
        if (ownStatus) {
            statusRow = new StatusRow(this);
            root.addView(statusRow, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0));
        }
        root.addView(overlay, match());
        setContentView(root);
        hideSystemStatus();
        root.setOnApplyWindowInsetsListener((v, in) -> {
            Insets s = in.getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            if (s.top != insetTop || s.bottom != insetBottom) {
                insetTop = s.top;
                insetBottom = s.bottom;
                build();
            }
            return in;
        });

        launcherApps.registerCallback(packageWatcher, main);
        registerReceiver(batteryWatcher, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        badgePing = () -> main.post(this::updateBadges);
        Notes.listener = badgePing;
        applyWallpaper(getIntent() != null && getIntent().getBooleanExtra("wallpaper", false));
    }

    @Override
    protected void onDestroy() {
        if (Notes.listener == badgePing) Notes.listener = null;
        unregisterReceiver(batteryWatcher);
        launcherApps.unregisterCallback(packageWatcher);
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Notes.listener = badgePing;
        updateBadges();
        hideSystemStatus();
    }

    @Override
    public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) hideSystemStatus();
    }

    /** The home screen draws its own status row, so the system one is tucked away here. */
    private void hideSystemStatus() {
        WindowInsetsController ic = getWindow().getInsetsController();
        if (!ownStatus || ic == null) return;
        ic.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        ic.hide(WindowInsets.Type.statusBars());
    }

    /** A swipe down anywhere on the home screen opens the notification shade. */
    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
            downAt = e.getEventTime();
        } else if (a == MotionEvent.ACTION_UP && dismiss == null) {
            float dx = e.getX() - downX, dy = e.getY() - downY;
            if (dy > px(90) && dy > 2.5f * Math.abs(dx) && e.getEventTime() - downAt < 450) openShade();
        }
        return super.dispatchTouchEvent(e);
    }

    private void openShade() {
        try {
            Object bar = getSystemService("statusbar");
            bar.getClass().getMethod("expandNotificationsPanel").invoke(bar);
        } catch (Exception ignored) {
            // the system's own edge swipe still works
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent != null && intent.getBooleanExtra("wallpaper", false)) applyWallpaper(true);
        if (readSwitches(intent)) build();
        if (dismiss != null) dismiss.run();
        else if (pager != null) pager.goTo(pageCount - 1, hasWindowFocus());
    }

    @Override
    public void onBackPressed() {
        if (dismiss != null) dismiss.run();
        else if (pager != null) pager.goTo(pageCount - 1, true);
    }

    /** am start -n io.azhal.launcher/.Home --ez refraction false --ef blur 12 --ez statusbar false */
    private boolean readSwitches(Intent intent) {
        SharedPreferences p = prefs();
        boolean touched = false;
        if (intent != null && intent.hasExtra("refraction")) {
            p.edit().putBoolean("refraction", intent.getBooleanExtra("refraction", true)).apply();
            touched = true;
        }
        if (intent != null && intent.hasExtra("statusbar")) {
            p.edit().putBoolean("statusbar", intent.getBooleanExtra("statusbar", true)).apply();
            main.post(this::recreate);
        }
        if (intent != null && intent.hasExtra("blur")) {
            p.edit().putFloat("blur", intent.getFloatExtra("blur", 22f)).apply();
            touched = true;
        }
        Glass.refraction = p.getBoolean("refraction", true);
        Glass.blurDp = Math.max(1f, p.getFloat("blur", 22f));
        return touched;
    }

    private SharedPreferences prefs() {
        return getSharedPreferences("home", MODE_PRIVATE);
    }

    // ------------------------------------------------------------------ wallpaper

    private void applyWallpaper(boolean force) {
        final SharedPreferences prefs = prefs();
        if (!force && prefs.getInt("wallpaper", 0) >= WALLPAPER_VERSION) return;
        new Thread(() -> {
            try {
                WallpaperManager wm = WallpaperManager.getInstance(Home.this);
                try (InputStream in = getAssets().open("home.jpg")) {
                    wm.setStream(in, null, true, WallpaperManager.FLAG_SYSTEM);
                }
                try (InputStream in = getAssets().open("lock.jpg")) {
                    wm.setStream(in, null, true, WallpaperManager.FLAG_LOCK);
                }
                prefs.edit().putInt("wallpaper", WALLPAPER_VERSION)
                        .putInt("wallpaper_id", wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM)).apply();
                main.post(reload);   // the glass can now blur the new wallpaper
            } catch (Exception ignored) {
                // the home screen still works with whatever wallpaper is set
            }
        }, "azhal-wallpaper").start();
    }

    /** The wallpaper to blur behind glass, or null when the user picked another one. */
    private Bitmap wallpaper() {
        try {
            int id = WallpaperManager.getInstance(this).getWallpaperId(WallpaperManager.FLAG_SYSTEM);
            if (id != prefs().getInt("wallpaper_id", -1)) return null;
            if (wallpaperCopy == null) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inSampleSize = 2;
                try (InputStream in = getAssets().open("home.jpg")) {
                    wallpaperCopy = BitmapFactory.decodeStream(in, null, o);
                }
            }
            return wallpaperCopy;
        } catch (Exception e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ helpers

    private int px(float v) {
        return Math.round(v * dp);
    }

    private static FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private static FrameLayout.LayoutParams at(int left, int top, int width, int height) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(width, height);
        lp.leftMargin = left;
        lp.topMargin = top;
        return lp;
    }

    private static String key(LauncherActivityInfo a) {
        return a.getComponentName().flattenToShortString();
    }

    private static String arabic(int n) {
        return String.format(ARABIC, "%,d", n);
    }

    /** Left edge of the icon in a grid column; column 0 is the rightmost. */
    private int colX(int col) {
        return gridLeft + (COLS - 1 - col) * pitch;
    }

    private TextView label(CharSequence text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(Color.WHITE);
        t.setTextSize(12.5f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        return t;
    }

    // ------------------------------------------------------------------ folders

    private void loadFolders() {
        folders.clear();
        String raw = prefs().getString("folders", null);
        if (raw == null) {
            Folder seed = new Folder();
            seed.name = "Google";
            for (String pkg : SEED_FOLDER) {
                for (LauncherActivityInfo a : allApps) {
                    if (a.getComponentName().getPackageName().equals(pkg)) seed.keys.add(key(a));
                }
            }
            if (seed.keys.size() >= 2) folders.add(seed);
            saveFolders();
            return;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Folder f = new Folder();
                f.name = o.optString("name", "مجلد");
                JSONArray keys = o.getJSONArray("apps");
                for (int k = 0; k < keys.length(); k++) f.keys.add(keys.getString(k));
                folders.add(f);
            }
        } catch (JSONException ignored) {
            // start again with no folders
        }
    }

    private void saveFolders() {
        JSONArray arr = new JSONArray();
        try {
            for (Folder f : folders) {
                JSONObject o = new JSONObject();
                o.put("name", f.name);
                o.put("apps", new JSONArray(f.keys));
                arr.put(o);
            }
        } catch (JSONException ignored) {
        }
        prefs().edit().putString("folders", arr.toString()).apply();
    }

    private Folder folderOf(String key) {
        for (Folder f : folders) if (f.keys.contains(key)) return f;
        return null;
    }

    private void moveToFolder(String key, Folder target) {
        for (Folder f : folders) f.keys.remove(key);
        if (target != null) target.keys.add(key);
        saveFolders();
        build();
    }

    // ------------------------------------------------------------------ layout

    private void build() {
        if (insetTop < 0) return;
        int keepPage = pager == null ? 0 : pageCount - 1 - pager.currentPage();
        closeOverlayNow();
        content.removeAllViews();
        badges.clear();
        battery = null;

        if (statusRow != null && statusRow.getLayoutParams().height != insetTop) {
            statusRow.getLayoutParams().height = insetTop;
            statusRow.requestLayout();
        }

        W = root.getWidth() > 0 ? root.getWidth() : getResources().getDisplayMetrics().widthPixels;
        H = root.getHeight() > 0 ? root.getHeight() : getResources().getDisplayMetrics().heightPixels;

        allApps.clear();
        byKey.clear();
        for (LauncherActivityInfo a : launcherApps.getActivityList(null, Process.myUserHandle())) {
            if (a.getComponentName().getPackageName().equals(getPackageName())) continue;
            allApps.add(a);
            byKey.put(key(a), a);
        }
        final Collator collator = Collator.getInstance();
        Collections.sort(allApps, (a, b) -> {
            int ra = rank(a), rb = rank(b);
            if (ra != rb) return ra - rb;
            return collator.compare(String.valueOf(a.getLabel()), String.valueOf(b.getLabel()));
        });

        // dock, left to right: phone, messages, browser, Azhal
        String[] dockPkgs = {
                resolve(new Intent(Intent.ACTION_DIAL), "com.google.android.dialer"),
                resolve(new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")), "com.google.android.apps.messaging"),
                resolve(new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")), "com.android.chrome"),
                AZHAL_APP,
        };
        List<LauncherActivityInfo> dockApps = new ArrayList<>();
        for (String pkg : dockPkgs) {
            for (LauncherActivityInfo a : allApps) {
                if (a.getComponentName().getPackageName().equals(pkg) && !dockApps.contains(a)) {
                    dockApps.add(a);
                    break;
                }
            }
        }

        loadFolders();
        boolean pruned = false;
        for (int i = folders.size() - 1; i >= 0; i--) {
            Folder f = folders.get(i);
            for (int k = f.keys.size() - 1; k >= 0; k--) {
                LauncherActivityInfo a = byKey.get(f.keys.get(k));
                if (a == null || dockApps.contains(a)) { f.keys.remove(k); pruned = true; }
            }
            if (f.keys.isEmpty()) { folders.remove(i); pruned = true; }
        }
        if (pruned) saveFolders();

        // what goes on the grid, in reading order
        List<Object> items = new ArrayList<>();
        items.add("battery");
        for (LauncherActivityInfo a : allApps) {
            if (rank(a) == 0 && !dockApps.contains(a) && folderOf(key(a)) == null) items.add(a);
        }
        items.addAll(folders);
        for (LauncherActivityInfo a : allApps) {
            if (rank(a) != 0 && !dockApps.contains(a) && folderOf(key(a)) == null) items.add(a);
        }

        // geometry, measured from the reference screen: icon 15.7% of the width,
        // column pitch 22.9%, row pitch 24.8%
        icon = Math.round(W * 0.157f);
        pad = px(11);
        pitch = Math.min(Math.round(W * 0.229f), (W - icon - px(40)) / (COLS - 1));
        gridLeft = (W - (COLS - 1) * pitch - icon) / 2;
        gridTop = insetTop + px(4);
        int labelH = px(24);
        int dockSide = Math.round(W * 0.035f);
        int dockH = Math.round(icon * 1.5f);
        int dockBottom = Math.max(px(14), insetBottom + px(2));
        int dockTop = H - dockBottom - dockH;
        int pillH = px(28), pillW = px(64);
        // The spec asks for one icon height above the dock; 0.7 keeps six rows at the reference pitch.
        int pillTop = dockTop - Math.round(icon * 0.7f) - pillH;
        rowPitch = Math.min(px(100), (pillTop - px(6) - gridTop - icon - labelH) / (ROWS - 1));

        // place the items on pages
        List<FrameLayout> pages = new ArrayList<>();
        List<boolean[][]> taken = new ArrayList<>();
        Bitmap wall = wallpaper();
        for (Object item : items) {
            int span = "battery".equals(item) ? 2 : 1;
            int p = 0, row = -1, col = -1;
            search:
            for (; ; p++) {
                if (p == pages.size()) {
                    FrameLayout page = new FrameLayout(this);
                    page.setClipChildren(false);
                    pages.add(page);
                    taken.add(new boolean[ROWS][COLS]);
                }
                boolean[][] t = taken.get(p);
                for (int r = 0; r + span <= ROWS; r++) {
                    for (int c = 0; c + span <= COLS; c++) {
                        boolean free = true;
                        for (int rr = r; rr < r + span && free; rr++)
                            for (int cc = c; cc < c + span && free; cc++) free = !t[rr][cc];
                        if (free) { row = r; col = c; break search; }
                    }
                }
            }
            for (int rr = row; rr < row + span; rr++)
                for (int cc = col; cc < col + span; cc++) taken.get(p)[rr][cc] = true;

            FrameLayout page = pages.get(p);
            int top = gridTop + row * rowPitch;
            if (span == 2) {
                int left = colX(col + 1), w = pitch + icon, h = rowPitch + icon;
                Glass g = new Glass(this, px(60), Shapes.ICON);
                g.setTone(DARK_FILL, DARK_LIFT);
                g.setBackdrop(wall, W, left, top);
                battery = new BatteryView(this);
                g.addView(battery, match());
                page.addView(g, at(left, top, w, h));
                page.addView(label("البطارية"), at(left, top + h + px(6), w, labelH));
            } else {
                View cell = item instanceof Folder ? folderCell((Folder) item) : cell((LauncherActivityInfo) item, true);
                page.addView(cell, at(colX(col) - (pitch - icon) / 2, top - pad, pitch, rowPitch));
            }
        }
        pageCount = Math.max(1, pages.size());

        // The first page is the rightmost one, so the strip holds them reversed.
        pager = new Pager(this);
        pager.setClipChildren(false);
        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setClipChildren(false);
        pager.addView(strip, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        for (int p = pages.size() - 1; p >= 0; p--) {
            strip.addView(pages.get(p), new LinearLayout.LayoutParams(W, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        pager.setPageCount(pageCount);
        content.addView(pager, match());

        // search pill
        Glass search = new Glass(this, pillH / 2f, PILL_EXPONENT);
        search.setTone(DARK_FILL, DARK_LIFT);
        search.setBackdrop(wall, W, (W - pillW) / 2, pillTop);
        TextView word = label("بحث");
        word.setTextSize(12f);
        word.setTextColor(0xE6FFFFFF);
        word.setCompoundDrawablesRelative(new Lens(px(11), 0xE6FFFFFF, dp), null, null, null);
        word.setCompoundDrawablePadding(px(5));
        word.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        FrameLayout.LayoutParams wlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        search.addView(word, wlp);
        search.setOnClickListener(v -> openSearch());
        pressable(search, search);
        pill = search;
        content.addView(search, at((W - pillW) / 2, pillTop, pillW, pillH));

        // dock
        Glass dock = new Glass(this, dockH / 2f, DOCK_EXPONENT);
        dock.setTone(DARK_FILL, DARK_LIFT);
        dock.setBackdrop(wall, W, dockSide, dockTop);
        for (int i = 0; i < dockApps.size(); i++) {
            int left = gridLeft + i * pitch - (pitch - icon) / 2 - dockSide;
            dock.addView(cell(dockApps.get(i), false), at(left, (dockH - icon) / 2 - pad, pitch, icon + 2 * pad));
        }
        content.addView(dock, at(dockSide, dockTop, W - 2 * dockSide, dockH));

        updateBadges();
        final int page = Math.min(keepPage, pageCount - 1);
        pager.post(() -> pager.goTo(pageCount - 1 - page, false));
    }

    /** Azhal's own apps come first, then everything else alphabetically. */
    private static int rank(LauncherActivityInfo a) {
        return a.getComponentName().getPackageName().contains("azhal") ? 0 : 1;
    }

    private String resolve(Intent intent, String fallback) {
        try {
            ResolveInfo r = getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
            if (r != null && r.activityInfo != null && !"android".equals(r.activityInfo.packageName)) {
                return r.activityInfo.packageName;
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    // ------------------------------------------------------------------ cells

    /** Icon (with its glass treatment), optional label and a notification badge. */
    private View cell(final LauncherActivityInfo app, boolean withLabel) {
        FrameLayout box = new FrameLayout(this);
        box.setClipChildren(false);
        int iconLeft = (pitch - icon) / 2;

        final ImageView image = new ImageView(this);
        image.setImageBitmap(treated(app));
        box.addView(image, at(iconLeft - pad, 0, icon + 2 * pad, icon + 2 * pad));
        if (withLabel) box.addView(label(app.getLabel()), at(px(1), pad + icon + px(6), pitch - px(2), px(18)));
        box.addView(badge(iconLeft, Collections.singletonList(app.getComponentName().getPackageName())));

        pressable(box, image);
        box.setOnClickListener(v -> launch(app, image));
        box.setOnLongClickListener(v -> {
            release(image);
            menu(app, image);
            return true;
        });
        return box;
    }

    private View folderCell(final Folder folder) {
        FrameLayout box = new FrameLayout(this);
        box.setClipChildren(false);
        int iconLeft = (pitch - icon) / 2;

        final Glass glass = new Glass(this, icon / 2f, Shapes.ICON);
        ImageView minis = new ImageView(this);
        minis.setImageBitmap(folderPreview(folder));
        glass.addView(minis, match());
        box.addView(glass, at(iconLeft, pad, icon, icon));
        box.addView(label(folder.name), at(px(1), pad + icon + px(6), pitch - px(2), px(18)));
        List<String> pkgs = new ArrayList<>();
        for (String k : folder.keys) {
            LauncherActivityInfo a = byKey.get(k);
            if (a != null) pkgs.add(a.getComponentName().getPackageName());
        }
        box.addView(badge(iconLeft, pkgs));

        pressable(box, glass);
        box.setOnClickListener(v -> openFolder(folder, glass));
        box.setOnLongClickListener(v -> {
            release(glass);
            folderMenu(folder, glass);
            return true;
        });
        return box;
    }

    /** Red pill at the top left of an icon; hidden until its apps have notifications. */
    private TextView badge(int iconLeft, List<String> packages) {
        TextView t = new TextView(this);
        t.setTextColor(Color.WHITE);
        t.setTextSize(12.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setMinWidth(px(23));
        t.setPadding(px(6), 0, px(6), 0);
        GradientDrawable red = new GradientDrawable();
        red.setColor(BADGE_RED);
        red.setCornerRadius(px(12));
        t.setBackground(red);
        t.setElevation(px(3));
        t.setVisibility(View.GONE);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(23));
        lp.leftMargin = iconLeft - px(8);
        lp.topMargin = pad - px(8);
        t.setLayoutParams(lp);
        Badge b = new Badge();
        b.view = t;
        b.packages.addAll(packages);
        badges.add(b);
        return t;
    }

    private void updateBadges() {
        for (Badge b : badges) {
            int n = 0;
            for (String p : b.packages) {
                Integer c = Notes.counts.get(p);
                if (c != null) n += c;
            }
            b.view.setText(arabic(n));
            b.view.setVisibility(n > 0 ? View.VISIBLE : View.GONE);
        }
    }

    /** Press shrinks to 0.92; letting go springs back. */
    private void pressable(View touch, final View target) {
        touch.setOnTouchListener((v, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                target.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90)
                        .setInterpolator(new DecelerateInterpolator());
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                release(target);
            }
            return false;
        });
    }

    private void release(View target) {
        target.animate().scaleX(1f).scaleY(1f).setDuration(420).setInterpolator(SPRING);
    }

    private void launch(LauncherActivityInfo app, View from) {
        try {
            Bundle opts = ActivityOptions.makeScaleUpAnimation(from, pad, pad, icon, icon).toBundle();
            launcherApps.startMainActivity(app.getComponentName(), app.getUser(), null, opts);
            main.postDelayed(this::closeOverlayNow, 350);
        } catch (Exception e) {
            changed(app.getComponentName().getPackageName());
        }
    }

    // ------------------------------------------------------------------ menus

    private void menu(final LauncherActivityInfo app, View anchor) {
        final String k = key(app);
        final Folder current = folderOf(k);
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(Menu.NONE, 1, 0, "معلومات التطبيق");
        m.getMenu().add(Menu.NONE, 2, 1, "إزالة التطبيق");
        m.getMenu().add(Menu.NONE, 3, 2, "نقل إلى مجلد…");
        if (current != null) m.getMenu().add(Menu.NONE, 4, 3, "إخراج من المجلد");
        m.setOnMenuItemClickListener(item -> {
            try {
                switch (item.getItemId()) {
                    case 1:
                        launcherApps.startAppDetailsActivity(app.getComponentName(), app.getUser(), null, null);
                        break;
                    case 2:
                        startActivity(new Intent(Intent.ACTION_DELETE,
                                Uri.parse("package:" + app.getComponentName().getPackageName())));
                        break;
                    case 3:
                        pickFolder(k);
                        break;
                    default:
                        moveToFolder(k, null);
                }
            } catch (Exception ignored) {
            }
            return true;
        });
        m.show();
    }

    private void pickFolder(final String key) {
        final String[] names = new String[folders.size() + 1];
        for (int i = 0; i < folders.size(); i++) names[i] = folders.get(i).name;
        names[folders.size()] = "مجلد جديد…";
        dialog().setTitle("نقل إلى مجلد").setItems(names, (d, which) -> {
            if (which < folders.size()) moveToFolder(key, folders.get(which));
            else askName("مجلد جديد", "", name -> {
                Folder f = new Folder();
                f.name = name;
                folders.add(f);
                moveToFolder(key, f);
            });
        }).show();
    }

    private void folderMenu(final Folder folder, View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(Menu.NONE, 1, 0, "إعادة تسمية");
        m.getMenu().add(Menu.NONE, 2, 1, "حذف المجلد");
        m.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                askName("اسم المجلد", folder.name, name -> {
                    folder.name = name;
                    saveFolders();
                    build();
                });
            } else {
                folders.remove(folder);     // its apps go back to the grid
                saveFolders();
                build();
            }
            return true;
        });
        m.show();
    }

    private interface NameTaker {
        void take(String name);
    }

    private void askName(String title, String initial, final NameTaker then) {
        final EditText field = new EditText(this);
        field.setText(initial);
        field.setSingleLine(true);
        field.setSelection(initial.length());
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(px(22), px(8), px(22), 0);
        wrap.addView(field);
        dialog().setTitle(title).setView(wrap)
                .setPositiveButton("تم", (d, w) -> {
                    String name = field.getText().toString().trim();
                    if (!name.isEmpty()) then.take(name);
                })
                .setNegativeButton("إلغاء", null).show();
    }

    private AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
    }

    // ------------------------------------------------------------------ overlays

    /**
     * Shows a panel above the home screen. The screen behind is blurred and the
     * panel grows out of the view it was opened from, then shrinks back into it.
     */
    private void present(View holder, final View panel, final View from) {
        closeOverlayNow();
        overlay.addView(holder, match());
        overlay.setBackgroundColor(0x59000000);
        overlay.setAlpha(0f);
        overlay.setVisibility(View.VISIBLE);
        overlay.animate().alpha(1f).setDuration(200).setInterpolator(new DecelerateInterpolator());
        if (Build.VERSION.SDK_INT >= 31) {
            float r = Math.max(1f, Glass.blurDp * 0.8f) * dp;
            content.setRenderEffect(RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP));
        }
        panel.setAlpha(0f);
        panel.post(() -> {
            int[] a = new int[2], b = new int[2];
            from.getLocationOnScreen(a);
            panel.getLocationOnScreen(b);
            panel.setPivotX(a[0] + from.getWidth() / 2f - b[0]);
            panel.setPivotY(a[1] + from.getHeight() / 2f - b[1]);
            panel.setScaleX(0.25f);
            panel.setScaleY(0.25f);
            panel.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(300)
                    .setInterpolator(new DecelerateInterpolator(2f));
        });
        overlay.setOnClickListener(v -> { if (dismiss != null) dismiss.run(); });
        dismiss = () -> {
            dismiss = null;
            hideKeyboard();
            overlay.animate().alpha(0f).setDuration(200);
            panel.animate().alpha(0f).scaleX(0.25f).scaleY(0.25f).setDuration(220)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(this::closeOverlayNow);
        };
    }

    private void closeOverlayNow() {
        dismiss = null;
        if (overlay == null) return;
        overlay.animate().cancel();
        overlay.removeAllViews();
        overlay.setVisibility(View.GONE);
        if (Build.VERSION.SDK_INT >= 31) content.setRenderEffect(null);
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(root.getWindowToken(), 0);
    }

    private void openFolder(Folder folder, View from) {
        int cols = 3;
        int n = folder.keys.size();
        int rows = Math.max(1, Math.min(4, (n + cols - 1) / cols));
        int panelW = cols * pitch + px(24);
        int panelH = rows * rowPitch + px(22);
        int left = (W - panelW) / 2, top = (H - panelH) / 2;

        FrameLayout holder = new FrameLayout(this);
        TextView title = label(folder.name);
        title.setTextSize(26f);
        holder.addView(title, at(0, top - px(58), W, px(40)));

        Glass panel = new Glass(this, px(58));
        panel.setClickable(true);       // taps inside do not close it
        for (int i = 0; i < n && i < rows * cols; i++) {
            LauncherActivityInfo a = byKey.get(folder.keys.get(i));
            if (a == null) continue;
            int cellLeft = px(12) + (cols - 1 - i % cols) * pitch;
            panel.addView(cell(a, true), at(cellLeft, px(16) + (i / cols) * rowPitch - pad, pitch, rowPitch));
        }
        holder.addView(panel, at(left, top, panelW, panelH));
        present(holder, panel, from);
    }

    private void openSearch() {
        FrameLayout holder = new FrameLayout(this);
        int fieldH = px(46), side = px(20), top = insetTop + px(6);

        Glass bar = new Glass(this, fieldH / 2f, PILL_EXPONENT);
        final EditText field = new EditText(this);
        field.setBackground(null);
        field.setHint("ابحث في التطبيقات");
        field.setHintTextColor(0x80FFFFFF);
        field.setTextColor(Color.WHITE);
        field.setTextSize(16f);
        field.setSingleLine(true);
        field.setImeOptions(EditorInfo.IME_ACTION_GO);
        field.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        field.setTextDirection(View.TEXT_DIRECTION_ANY_RTL);
        field.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        field.setCompoundDrawablesRelative(new Lens(px(16), 0xB3FFFFFF, dp), null, null, null);
        field.setCompoundDrawablePadding(px(8));
        field.setPadding(px(16), 0, px(16), 0);
        bar.addView(field, match());
        holder.addView(bar, at(side, top, W - 2 * side, fieldH));

        final FrameLayout results = new FrameLayout(this);
        results.setClipChildren(false);
        holder.addView(results, at(0, top + fieldH + px(22), W, 3 * rowPitch));

        final List<LauncherActivityInfo> shown = new ArrayList<>();
        final Runnable fill = () -> {
            String q = field.getText().toString().trim().toLowerCase(Locale.ROOT);
            results.removeAllViews();
            shown.clear();
            for (LauncherActivityInfo a : allApps) {
                String name = String.valueOf(a.getLabel()).toLowerCase(Locale.ROOT);
                if (q.isEmpty() || name.contains(q)) shown.add(a);
                if (shown.size() == 3 * COLS) break;
            }
            for (int i = 0; i < shown.size(); i++) {
                results.addView(cell(shown.get(i), true),
                        at(colX(i % COLS) - (pitch - icon) / 2, (i / COLS) * rowPitch, pitch, rowPitch));
            }
            updateBadges();
        };
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { fill.run(); }
        });
        field.setOnEditorActionListener((v, action, event) -> {
            if (!shown.isEmpty()) launch(shown.get(0), v);
            return true;
        });
        fill.run();
        present(holder, holder, pill);
        field.requestFocus();
        field.postDelayed(() -> {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            imm.showSoftInput(field, 0);
        }, 250);
    }

    // ------------------------------------------------------------------ icons

    /** The app's icon on its plate, cut to the shared squircle, before the glass goes on. */
    private Bitmap plain(LauncherActivityInfo app, int size) {
        String k = "p" + size + ":" + key(app);
        Bitmap cached = iconCache.get(k);
        if (cached != null) return cached;

        Bitmap art = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(art);
        int kind = IconPack.kind(app.getComponentName().getPackageName());
        Drawable d = kind == IconPack.NONE ? app.getIcon(getResources().getDisplayMetrics().densityDpi) : null;
        if (kind != IconPack.NONE) {
            IconPack.draw(c, kind, size);                       // Azhal's own icon
        } else if (d instanceof AdaptiveIconDrawable) {
            AdaptiveIconDrawable a = (AdaptiveIconDrawable) d;
            int o = size / 4;
            Drawable bg = a.getBackground(), fg = a.getForeground();
            Integer flat = bg == null ? Integer.valueOf(Color.WHITE) : flatColor(bg);
            if (flat != null) plate(c, size, flat);             // our plate, in the icon's own colour
            else { bg.setBounds(-o, -o, size + o, size + o); bg.draw(c); }   // full-bleed art stays
            if (fg != null) { fg.setBounds(-o, -o, size + o, size + o); fg.draw(c); }
        } else if (d != null) {
            Bitmap raw = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, size, size);
            d.draw(new Canvas(raw));
            if (fillsSquare(raw)) {
                c.drawBitmap(raw, 0, 0, null);                  // already full-bleed: only cut to shape
            } else {
                // A shaped icon on a plate of its own colour would vanish, so the plate is a light tint of it.
                plate(c, size, mix(dominant(raw), Color.WHITE, 0.74f));
                int in = Math.round(size * 0.13f);
                d.setBounds(in, in, size - in, size - in);
                d.draw(c);
            }
        }

        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setShader(new BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        new Canvas(out).drawPath(Shapes.squircle(size), p);
        iconCache.put(k, out);
        return out;
    }

    /** Plate with a vertical gradient: 8% lighter at the top, 10% darker at the bottom. Never flat white. */
    private static void plate(Canvas c, int size, int color) {
        boolean white = Color.red(color) > 226 && Color.green(color) > 226 && Color.blue(color) > 226;
        if (white) IconPack.plate(c, size, 0xFFFCFCFD, 0xFFD8D9DE);
        else IconPack.plate(c, size, mix(color, Color.WHITE, 0.08f), mix(color, Color.BLACK, 0.10f));
    }

    private static int mix(int a, int b, float t) {
        return Color.rgb(
                Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    /** The colour of an adaptive icon's background layer when it is one flat colour, otherwise null. */
    private static Integer flatColor(Drawable bg) {
        int n = 24;
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        bg.setBounds(-n / 4, -n / 4, n + n / 4, n + n / 4);
        bg.draw(new Canvas(b));
        int[] lo = {255, 255, 255}, hi = {0, 0, 0};
        long[] sum = new long[3];
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                int p = b.getPixel(x, y);
                if (Color.alpha(p) < 250) return Color.WHITE;       // see-through background
                int[] ch = {Color.red(p), Color.green(p), Color.blue(p)};
                for (int i = 0; i < 3; i++) {
                    lo[i] = Math.min(lo[i], ch[i]);
                    hi[i] = Math.max(hi[i], ch[i]);
                    sum[i] += ch[i];
                }
            }
        }
        for (int i = 0; i < 3; i++) if (hi[i] - lo[i] > 22) return null;
        int count = n * n;
        return Color.rgb((int) (sum[0] / count), (int) (sum[1] / count), (int) (sum[2] / count));
    }

    /** True when a legacy icon covers its whole square. */
    private static boolean fillsSquare(Bitmap b) {
        int w = b.getWidth() - 1, h = b.getHeight() - 1;
        float[][] at = {{0.14f, 0.14f}, {0.86f, 0.14f}, {0.14f, 0.86f}, {0.86f, 0.86f},
                {0.5f, 0.03f}, {0.5f, 0.97f}, {0.03f, 0.5f}, {0.97f, 0.5f}};
        for (float[] p : at) {
            if (Color.alpha(b.getPixel(Math.round(w * p[0]), Math.round(h * p[1]))) < 230) return false;
        }
        return true;
    }

    /** Most common colour among the opaque pixels. */
    private static int dominant(Bitmap b) {
        int[] count = new int[4096];
        long[][] sum = new long[4096][3];
        int best = -1;
        for (int y = 0; y < 20; y++) {
            for (int x = 0; x < 20; x++) {
                int p = b.getPixel(b.getWidth() * x / 20, b.getHeight() * y / 20);
                if (Color.alpha(p) < 200) continue;
                int bin = (Color.red(p) >> 4) << 8 | (Color.green(p) >> 4) << 4 | (Color.blue(p) >> 4);
                count[bin]++;
                sum[bin][0] += Color.red(p);
                sum[bin][1] += Color.green(p);
                sum[bin][2] += Color.blue(p);
                if (best < 0 || count[bin] > count[best]) best = bin;
            }
        }
        if (best < 0) return Color.WHITE;
        return Color.rgb((int) (sum[best][0] / count[best]), (int) (sum[best][1] / count[best]),
                (int) (sum[best][2] / count[best]));
    }

    /**
     * The glass on every icon: a soft shadow underneath (8dp blur, black 35%),
     * a very light sheen across the top third and a 1dp inner rim of light,
     * white 40% at the top fading out and returning at 10% along the bottom.
     * Dark icons get a stronger rim so they do not melt into the black wallpaper.
     */
    private Bitmap treated(LauncherActivityInfo app) {
        String k = "t" + icon + ":" + key(app);
        Bitmap cached = iconCache.get(k);
        if (cached != null) return cached;

        int s = icon, full = s + 2 * pad;
        Bitmap art = plain(app, s);
        Bitmap out = Bitmap.createBitmap(full, full, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Path shape = Shapes.squircle(pad, pad, pad + s, pad + s, s / 2f, Shapes.ICON);

        Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadow.setColor(Color.BLACK);
        shadow.setShadowLayer(8 * dp, 0, 3 * dp, 0x59000000);
        c.drawPath(shape, shadow);
        c.drawBitmap(art, pad, pad, null);

        Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        sheen.setShader(new LinearGradient(0, pad, 0, pad + s / 3f, 0x1CFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawPath(shape, sheen);

        boolean dark = isDark(art);
        float w = Math.max(1f, dp);
        Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(w);
        rim.setShader(new LinearGradient(0, pad, 0, pad + s,
                dark ? new int[]{0x99FFFFFF, 0x24FFFFFF, 0x47FFFFFF} : new int[]{0x66FFFFFF, 0x00FFFFFF, 0x1AFFFFFF},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawPath(Shapes.squircle(pad + w / 2, pad + w / 2, pad + s - w / 2, pad + s - w / 2,
                s / 2f - w / 2, Shapes.ICON), rim);

        iconCache.put(k, out);
        return out;
    }

    private static boolean isDark(Bitmap b) {
        long sum = 0;
        int n = 0;
        for (int y = 1; y < 8; y++) {
            for (int x = 1; x < 8; x++) {
                int p = b.getPixel(b.getWidth() * x / 8, b.getHeight() * y / 8);
                sum += (Color.red(p) * 3 + Color.green(p) * 6 + Color.blue(p)) / 10;
                n++;
            }
        }
        return sum / n < 56;
    }

    /** Up to nine small icons, laid out right to left. */
    private Bitmap folderPreview(Folder folder) {
        Bitmap out = Bitmap.createBitmap(icon, icon, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        int n = Math.min(9, folder.keys.size());
        int g = n <= 4 ? 2 : 3;
        float edge = icon * 0.17f, gap = icon * 0.075f;
        float m = (icon - 2 * edge - (g - 1) * gap) / g;
        for (int i = 0; i < n; i++) {
            LauncherActivityInfo a = byKey.get(folder.keys.get(i));
            if (a == null) continue;
            float x = edge + (g - 1 - i % g) * (m + gap), y = edge + (i / g) * (m + gap);
            c.drawBitmap(plain(a, Math.round(m)), x, y, null);
        }
        return out;
    }

    // ------------------------------------------------------------------ small drawings

    /** Magnifier for the search pill. */
    private static final class Lens extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int size;

        Lens(int size, int color, float dp) {
            this.size = size;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp * 1.7f);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(color);
            setBounds(0, 0, size, size);
        }

        @Override public void draw(Canvas c) {
            float r = size * 0.33f, cx = getBounds().left + size * 0.42f, cy = getBounds().top + size * 0.42f;
            c.drawCircle(cx, cy, r, p);
            float d = r * 0.72f;
            c.drawLine(cx + d, cy + d, getBounds().left + size * 0.93f, getBounds().top + size * 0.93f, p);
        }

        @Override public int getIntrinsicWidth() { return size; }
        @Override public int getIntrinsicHeight() { return size; }
        @Override public void setAlpha(int a) { p.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Four rings; the first shows this phone's charge. */
    private final class BatteryView extends View {
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glyph = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();

        BatteryView(Context c) {
            super(c);
            for (Paint p : Arrays.asList(track, arc, glyph)) p.setStyle(Paint.Style.STROKE);
            track.setColor(RING_EMPTY);
            arc.setColor(RING_GREEN);
            arc.setStrokeCap(Paint.Cap.ROUND);
            glyph.setColor(Color.WHITE);
            glyph.setStrokeWidth(dp * 1.8f);
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float r = w * 0.176f, stroke = 2 * r * 0.10f;
            track.setStrokeWidth(stroke);
            arc.setStrokeWidth(stroke);
            for (int i = 0; i < 4; i++) {
                float cx = w * (i % 2 == 0 ? 0.73f : 0.27f), cy = h * (i < 2 ? 0.27f : 0.73f);
                c.drawCircle(cx, cy, r, track);
                if (i != 0) continue;
                box.set(cx - r, cy - r, cx + r, cy + r);
                c.drawArc(box, -90, 360f * batteryLevel / 100f, false, arc);
                float pw = r * 0.34f, ph = r * 0.6f;
                c.drawRoundRect(cx - pw, cy - ph, cx + pw, cy + ph, pw * 0.45f, pw * 0.45f, glyph);
            }
        }
    }
}
