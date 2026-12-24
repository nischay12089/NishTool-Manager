package com.android.nishtools;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.WallpaperManager;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import android.app.AppOpsManager;
import android.widget.SeekBar;
import org.json.JSONException;
import android.widget.CompoundButton;
import java.nio.file.Files;
import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Rootless PIF & Hide My Applist manager UI ("ニシュチャイTools").
 */
public final class MainActivity extends Activity {
    private static final int NAV_PAD = 6;
    private int tabW = 80; // set in buildUi so the few tabs fill the bar

    private static final String[] TAB_LABELS = { "Monitor", "Battery", "Thermal", "Touch", "Spoof", "About" };
    private static final int[] TAB_ICONS = {
            R.drawable.ic_gauge, R.drawable.ic_battery, R.drawable.ic_thermo, R.drawable.ic_touch,
            R.drawable.ic_key, R.drawable.ic_tab_info };
    private static final int TAB_MONITOR = 0;
    private static final int TAB_BATTERY = 1;

    private static final String KEY_USB_DEBUG = "persist.sys.nischaydebug";
    private static final String[] USB_DEBUG_TOGGLE = {
            KEY_USB_DEBUG, "USB debugging", "Applies live"
    };

    // Spoof tab: the 8 Settings.Secure keys the patched framework's AxSpoofManagerService observes
    // (verified against services-smali/.../AxSpoofManagerService.smali).
    private static final String KEY_PIF_CONFIG = "spoof_pif_config";
    private static final String KEY_PIF_PHOTOS = "spoof_pif_photos";
    private static final String KEY_PIF_NETFLIX = "spoof_pif_netflix";
    private static final String KEY_PIF_SNAPCHAT = "spoof_pif_snapchat";
    private static final String KEY_TS_KEYBOX = "spoof_trickystore_keybox";
    private static final String KEY_TS_PATCH = "spoof_trickystore_patch";
    private static final String KEY_TS_TARGET = "spoof_trickystore_target";
    private static final String KEY_GAMEPROPS = "spoof_gameprops_config";

    // Flags that live inside spoof_pif_config. Names are the camelCase keys PlayIntegritySpoofService
    // .processKeyValue actually matches (NOT the snake_case in REPORT.md §5); defaults equal the engine's
    // own pre-parse defaults, so a flag is only persisted when the user overrides it. VERBOSE_LOGS is an
    // int (parseInt) — written as 1/0, read as >0.
    private static final String[] PIF_FLAG_KEYS = {
            "spoofBuild", "spoofProps", "spoofProvider", "spoofSignature",
            "spoofVendingBuild", "spoofVendingSdk", "DEBUG", "VERBOSE_LOGS" };
    private static final boolean[] PIF_FLAG_DEF = { true, true, false, false, true, false, false, false };
    private static final String[] PIF_FLAG_LABELS = {
            "Spoof Build fields", "Spoof system properties", "Spoof KeyStore provider", "Spoof package signature",
            "Spoof Play Store build", "Spoof Play Store SDK", "Debug", "Verbose logs" };
    private static final String[] PIF_FLAG_SUBS = {
            "Apply the fingerprint and Build.* values", "Override ro.* props from the config",
            "Install the PIF security provider", "Report the stock signing certificate",
            "Build fields inside com.android.vending", "SDK level inside com.android.vending",
            "Extra PIF debug behaviour", "Log every spoofed field to logcat" };

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Switch usbDebugSwitch;
    private final List<View> pages = new ArrayList<>();
    private ListView profileListView;
    private final ImageView[] tabIcons = new ImageView[TAB_LABELS.length];
    private final TextView[] tabLabels = new TextView[TAB_LABELS.length];

    private int cBg;
    private int cSurface;
    private int cOnSurface;
    private int cOnSurfaceVar;
    private int cPrimary;
    private int cOnPrimary;
    private int cTertiary;
    private int cSurfaceVar;
    private int cPrimaryContainer;
    private int cOnPrimaryContainer;
    private int cOutline;
    private int cError;
    private int cSuccess;
    private boolean night;
    private TouchSpotlight spotlight;
    private FrameLayout rootView;
    private Bitmap wallBitmap;
    private volatile String wallSig;
    private ImageView wallView;
    private final WallpaperManager.OnColorsChangedListener wallListener = (colors, which) -> {
        if ((which & WallpaperManager.FLAG_SYSTEM) != 0) executor.execute(this::refreshWallpaper);
    };
    private View selectedTile;

    private int currentTab = 0;
    private int busy;
    private Insets insets;
    private boolean syncingSwitches;
    private LinearLayout thermalTiles;

    private ProgressBar progress;
    private LinearLayout thermalList;
    private LinearLayout touchList;
    private TextView touchHalSub;
    private TextView thermalStatusSub;
    private LinearLayout bottom;
    private HorizontalScrollView navScroll;
    private View navPill;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        startService(new Intent(this, GameService.class)); // in case it is not running since boot
        if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] { android.Manifest.permission.POST_NOTIFICATIONS }, 1); // battery notification
        }
        loadPalette();
        getWindow().setDecorFitsSystemWindows(false);
        // The app draws the wallpaper itself when it can read it: then the window is solid and the wallpaper is
        // in its first frame on every launch path. The launcher owns the system wallpaper window (it blurs,
        // dims and zooms it for the drawer and its animations), which is what made it appear late.
        // cached() is null when the wallpaper changed since it was cached: then read the new one before the
        // first frame, so the old wallpaper is never shown
        wallSig = WallpaperCache.signature(this);
        wallBitmap = WallpaperCache.cached(this);
        if (wallBitmap == null) wallBitmap = WallpaperCache.refresh(this);
        if (wallBitmap != null) {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER
                    | WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
            getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(cBg));
            WallpaperManager.getInstance(this).addOnColorsChangedListener(wallListener, mainHandler);
        }
        // No recents snapshot: reopening replays it before the live window, and it would show the old
        // wallpaper after a change (or, in the see-through fallback, black). Reopening draws live instead.
        setRecentsScreenshotEnabled(false);
        // From the app drawer ColorOS shows a launch splash (OplusStartingSurface) and parks it behind this
        // see-through window for ~2 s. Its background is transparent in the theme so it hides nothing; this
        // drops it the moment the app is ready where the launcher lets the app take over the splash exit.
        getSplashScreen().setOnExitAnimationListener(android.window.SplashScreenView::remove);
        // battery saver and some power modes turn blur off and on: follow it
        getWindowManager().addCrossWindowBlurEnabledListener(getMainExecutor(), on -> applyBackdrop());
        buildUi();
    }

    /**
     * Builds every page into a fresh root and shows it. Called once from onCreate and again when the
     * theme flips (configChanges="uiMode"), so the window, its wallpaper and its blur are never torn down.
     */
    private void buildUi() {
        pages.clear();
        final FrameLayout root = new FrameLayout(this);
        rootView = root;
        if (wallBitmap != null) {
            wallView = new ImageView(this);
            wallView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            wallView.setImageBitmap(wallBitmap);
            // the same light blur the window blur gave; the bitmap is half size, so half the radius
            float r = dp(5) / 2.0f;
            wallView.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(r, r,
                    android.graphics.Shader.TileMode.CLAMP));
            wallView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            root.addView(wallView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            wallView = null;
        }
        applyBackdrop();

        // 0. Monitor (live CPU and GPU) and 1. Battery (drain since unplug): each its own tab
        buildMonitorPage(page(root, "Monitor", null));
        buildBatteryPage(page(root, "Battery", null));

        // 2. Thermal, with the USB debugging switch on top
        LinearLayout thermalPage = page(root, "Thermal", null);
        LinearLayout sysToggles = card(thermalPage);
        Switch usbDebugSw = toggle(sysToggles, USB_DEBUG_TOGGLE[1], USB_DEBUG_TOGGLE[2]);
        usbDebugSwitch = usbDebugSw;
        usbDebugSw.setOnCheckedChangeListener((btn, checked) -> {
            if (!syncingSwitches) {
                saveUsbDebugToggle(usbDebugSw, checked);
            }
        });
        buildThermalPage(thermalPage);

        // 3. Game touch (Xiaomi touchfeature, NotGameTurbo port)
        buildTouchPage(page(root, "Game touch", null));

        // 4. Spoof (Play Integrity Fix + TrickyStore + GameProps, via the 8 spoof_* Settings.Secure keys)
        buildSpoofPage(page(root, "Spoof", "Play Integrity, TrickyStore & GameProps"));

        // 5. About
        buildAbout(page(root, "About", null));

        // Floating glass bottom bar
        bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);

        navScroll = new HorizontalScrollView(this);
        navScroll.setBackground(glass(0.11f, 0.08f, 28)); // same frosted glass as the cards
        navScroll.setClipToOutline(true);
        navScroll.setHorizontalScrollBarEnabled(false);
        navScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        navScroll.setHorizontalFadingEdgeEnabled(true);
        navScroll.setFadingEdgeLength(dp(24));

        FrameLayout navTrack = new FrameLayout(this);
        navScroll.addView(navTrack, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

        navPill = new View(this);
        navPill.setBackground(rounded(veil(0.1f), 16));
        FrameLayout.LayoutParams pillLp = new FrameLayout.LayoutParams(dp(64), dp(32), Gravity.TOP);
        pillLp.topMargin = dp(10);
        navTrack.addView(navPill, pillLp);

        LinearLayout navRow = new LinearLayout(this);
        navRow.setPadding(dp(NAV_PAD), 0, dp(NAV_PAD), 0);
        navTrack.addView(navRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // bar = screen minus its 12dp side margins and the row padding, shared by the tabs
        tabW = Math.max(64, (getResources().getConfiguration().screenWidthDp - 24 - 2 * NAV_PAD) / TAB_LABELS.length);
        for (int i = 0; i < TAB_LABELS.length; i++) {
            final int tabIdx = i;
            LinearLayout tabItem = new LinearLayout(this);
            tabItem.setOrientation(LinearLayout.VERTICAL);
            tabItem.setGravity(Gravity.CENTER);
            tabItem.setSoundEffectsEnabled(false);
            tabItem.setOnClickListener(v -> selectTab(tabIdx));
            tabItem.setStateListAnimator(pressScale(0.92f));

            tabIcons[i] = new ImageView(this);
            tabIcons[i].setImageResource(TAB_ICONS[i]);
            tabItem.addView(tabIcons[i], new LinearLayout.LayoutParams(dp(24), dp(24)));

            tabLabels[i] = text(TAB_LABELS[i], 12.0f, cOnSurfaceVar, true);
            tabLabels[i].setPadding(0, dp(4), 0, 0);
            tabLabels[i].setGravity(Gravity.CENTER_HORIZONTAL);
            tabItem.addView(tabLabels[i]);

            navRow.addView(tabItem, new LinearLayout.LayoutParams(
                    dp(tabW), ViewGroup.LayoutParams.MATCH_PARENT));
        }

        bottom.addView(navScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(76)));
        root.addView(bottom, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        spotlight = new TouchSpotlight(this, night ? 0x2EFFFFFF : 0x16000000, dp(150));
        root.addView(spotlight, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        root.setOnApplyWindowInsetsListener((v, windowInsets) -> {
            insets = windowInsets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            padPages();
            return WindowInsets.CONSUMED;
        });
        bottom.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or2, ob) -> {
            if ((b - t) != (ob - ot)) {
                root.post(this::padPages);
            }
        });

        setContentView(root);
        selectTab(currentTab);
        refreshAll();
    }

    /** Theme flipped while running: repaint in place instead of letting Android relaunch the activity. */
    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        boolean wasNight = night;
        loadPalette();
        if (night == wasNight) return;
        // the theme's light-bar flags are only read at window creation, so set the bar icons here
        int light = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        getWindow().getInsetsController().setSystemBarsAppearance(night ? 0 : light, light);
        buildUi();
    }

    private LinearLayout page(FrameLayout parent, String title, String subtitle) {
        ScrollView sv = new ScrollView(this);
        // content never slides under the status bar or the floating bar: both stay plain glass over the
        // wallpaper (Android cannot blur the app's own content behind a view); edges fade softly instead
        sv.setClipToPadding(true);
        sv.setVerticalFadingEdgeEnabled(true);
        sv.setFadingEdgeLength(dp(24));
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        sv.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        parent.addView(sv);
        pages.add(sv);
        pageHeader(content, title, subtitle);
        return content;
    }

    private void pageHeader(LinearLayout content, String title, String subtitle) {
        TextView titleView = text(title, 32.0f, cOnSurface, false);
        bold(titleView);
        titleView.setLetterSpacing(-0.01f);
        titleView.setPadding(dp(20), dp(40), dp(20), subtitle == null ? dp(8) : 0);
        content.addView(titleView);
        if (subtitle != null) {
            TextView subView = text(subtitle, 15.0f, cOnSurfaceVar, false);
            subView.setPadding(dp(20), dp(6), dp(20), dp(8));
            content.addView(subView);
        }
    }

    private void padPages() {
        if (insets == null) {
            return;
        }
        // floating bar: inset from the edges, above the gesture area
        bottom.setPadding(insets.left + dp(12), 0, insets.right + dp(12), insets.bottom + dp(8));
        navScroll.getLayoutParams().height = dp(72);
        navScroll.requestLayout();
        int navSpace = dp(72) + insets.bottom + dp(16); // pages stop 8dp above the bar
        for (View p : pages) {
            if (p instanceof ScrollView) {
                p.setPadding(0, insets.top, 0, navSpace);
                ((ScrollView) p).getChildAt(0).setPadding(dp(16) + insets.left, 0, dp(16) + insets.right, dp(8));
            } else {
                p.setPadding(dp(16) + insets.left, insets.top, dp(16) + insets.right, 0);
            }
        }
        if (profileListView != null) profileListView.setPadding(0, 0, 0, navSpace);
    }

    private void selectTab(int idx) {
        float targetX = dp(NAV_PAD) + (dp(tabW) * idx) + dp((tabW - 64) / 2);
        if (idx != currentTab) {
            View p = pages.get(idx);
            View content = p instanceof ScrollView ? ((ScrollView) p).getChildAt(0) : null;
            if (content instanceof ViewGroup) {
                // header, sections and cards rise in one after another
                ViewGroup g = (ViewGroup) content;
                for (int i = 0; i < g.getChildCount(); i++) {
                    View c = g.getChildAt(i);
                    c.animate().cancel();
                    if (i > 12) {
                        c.setAlpha(1.0f);
                        c.setTranslationY(0.0f);
                        continue;
                    }
                    c.setAlpha(0.0f);
                    c.setTranslationY(dp(14));
                    c.animate().alpha(1.0f).translationY(0.0f).setStartDelay(i * 24L).setDuration(340L)
                            .setInterpolator(EASE).start();
                }
            } else {
                p.setAlpha(0.0f);
                p.animate().alpha(1.0f).setDuration(240L).setInterpolator(EASE).start();
            }
            navPill.animate().translationX(targetX).setDuration(420L)
                    .setInterpolator(new OvershootInterpolator(1.0f)).start();
            currentTab = idx;
        } else {
            navPill.setTranslationX(targetX);
        }

        final View tabItem = (View) tabIcons[idx].getParent();
        navScroll.post(() -> navScroll.smoothScrollTo(
                (tabItem.getLeft() + (tabItem.getWidth() / 2)) - (navScroll.getWidth() / 2), 0));

        for (int i = 0; i < pages.size(); i++) {
            boolean active = (i == idx);
            pages.get(i).setVisibility(active ? View.VISIBLE : View.GONE);
            tabIcons[i].setImageTintList(ColorStateList.valueOf(active ? cOnPrimaryContainer : cOnSurfaceVar));
            tabLabels[i].setTextColor(active ? cOnSurface : cOnSurfaceVar);
            ((View) tabIcons[i].getParent()).setSelected(active);
        }
        startMonitor();
    }

    // -------------------------------------------------------------------------
    // Thermal tab: profile + per-app scene pins (pushed into scene.json, read by the
    // Nish-thermalizer daemon). Game touch tab: Xiaomi touchfeature per app (GameService).
    // Both edit their own keys of the same ThermalConfig entry (updateApp).
    // -------------------------------------------------------------------------

    // ---- Monitor and Battery tabs: refreshed once a second, only while one of them is on screen ----
    private final SysStats sysStats = new SysStats();
    private boolean resumed;
    private int monitorTicks;
    private TextView cpuSub, gpuSub, dashTemp, dashHz, batNow, batTemp, batLevel, batState;
    private TextView[] batValues;
    private TextView batStateLabel;
    // detail views live outside the pages and are lent to a sheet while it is open, so the graphs keep
    // their history and the table keeps updating whether or not the sheet is showing
    private LinearLayout historyDetail, batteryDetail;
    private RingView cpuRing, gpuRing;
    private SparkView cpuSpark, gpuSpark;
    private final TextView[] coreFreq = new TextView[SysStats.CORES];
    private final View[] coreBar = new View[SysStats.CORES];

    private final Runnable monitorTick = new Runnable() {
        @Override
        public void run() {
            if (monitorTicks % 10 == 0) BatteryTracker.get(MainActivity.this).sample(); // totals move on samples
            if (currentTab == TAB_MONITOR) {
                updateMonitor();
                updateBatteryTable();
            } else {
                updateBattery();
            }
            monitorTicks++;
            mainHandler.postDelayed(this, 1000L);
        }
    };

    private void startMonitor() {
        mainHandler.removeCallbacks(monitorTick);
        if (resumed && (currentTab == TAB_MONITOR || currentTab == TAB_BATTERY)) {
            monitorTicks = 0;
            mainHandler.post(monitorTick);
        }
    }

    private LinearLayout statCard(LinearLayout page) {
        LinearLayout c = card(page);
        c.setShowDividers(LinearLayout.SHOW_DIVIDER_NONE);
        c.setPadding(dp(20), dp(18), dp(20), dp(20));
        return c;
    }

    private SparkView spark(LinearLayout card) {
        SparkView v = new SparkView(this, cOnSurface, dp(2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        lp.topMargin = dp(12);
        card.addView(v, lp);
        return v;
    }

    // Dashboard columns share one shape: a 64dp top area (ring, or the value centred in the same height),
    // then the label on a common baseline, so values and labels line up across all four.
    private static final int DASH_TOP = 64;
    private static final float DASH_VALUE_SP = 17.0f;

    private LinearLayout dashColumn(LinearLayout row, View top, String label) {
        return dashColumn(row, top, label, DASH_TOP);
    }

    private LinearLayout dashColumn(LinearLayout row, View top, String label, int topDp) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.addView(top, new LinearLayout.LayoutParams(dp(topDp), dp(topDp)));
        TextView t = text(label, 12.0f, cOnSurfaceVar, true);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setSingleLine(true);
        t.setPadding(0, dp(10), 0, 0);
        col.addView(t);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        return col;
    }

    private TextView dashStat(LinearLayout row, String label) {
        return dashStat(row, label, DASH_TOP);
    }

    private TextView dashStat(LinearLayout row, String label, int topDp) {
        TextView v = text("–", DASH_VALUE_SP, cOnSurface, false);
        bold(v);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine(true);
        LinearLayout col = dashColumn(row, v, label, topDp);
        col.getChildAt(0).getLayoutParams().width = ViewGroup.LayoutParams.MATCH_PARENT; // the value may be wider than 64dp
        v.setAutoSizeTextTypeUniformWithConfiguration(11, (int) DASH_VALUE_SP, 1,
                android.util.TypedValue.COMPLEX_UNIT_SP); // long values ("Charging") shrink to their column
        return v;
    }

    private RingView dashRing(LinearLayout row, String label) {
        float valuePx = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,
                DASH_VALUE_SP, getResources().getDisplayMetrics());
        RingView r = new RingView(this, label, cOnSurface, veil(0.12f), dp(5), valuePx);
        dashColumn(row, r, label);
        return r;
    }

    private void buildMonitorPage(LinearLayout page) {
        // one dashboard card: CPU and GPU rings, battery temperature, display refresh rate
        LinearLayout dash = statCard(page);
        dash.setPadding(dp(8), dp(18), dp(8), dp(20)); // four columns need the width; the title keeps the 20dp inset
        TextView title = text("Dashboard", 17.0f, cOnSurface, true);
        title.setPadding(dp(12), 0, 0, dp(18));
        dash.addView(title);
        LinearLayout dashRow = new LinearLayout(this);
        dashRow.setGravity(Gravity.TOP);
        dash.addView(dashRow);
        cpuRing = dashRing(dashRow, "CPU load");
        gpuRing = dashRing(dashRow, "GPU load");
        dashTemp = dashStat(dashRow, "Battery");
        dashHz = dashStat(dashRow, "Refresh");

        section(page, "Cores");
        LinearLayout cores = statCard(page);
        LinearLayout row = null;
        for (int i = 0; i < SysStats.CORES; i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(this);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) rlp.topMargin = dp(14);
                cores.addView(row, rlp);
            }
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            LinearLayout top = new LinearLayout(this);
            top.addView(text("CPU " + i, 12.0f, cOnSurfaceVar, true),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
            coreFreq[i] = text("–", 12.0f, cOnSurface, false);
            top.addView(coreFreq[i]);
            cell.addView(top);
            FrameLayout track = new FrameLayout(this);
            track.setBackground(rounded(veil(0.08f), 3));
            track.setClipToOutline(true);
            coreBar[i] = new View(this);
            coreBar[i].setBackground(rounded(cOnSurface, 3));
            coreBar[i].setPivotX(0f);
            coreBar[i].setScaleX(0f);
            track.addView(coreBar[i], new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6)));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6));
            tlp.topMargin = dp(6);
            cell.addView(track, tlp);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
            if (i % 2 == 0) clp.rightMargin = dp(10); else clp.leftMargin = dp(10);
            row.addView(cell, clp);
        }

        historyDetail = detailBody();
        cpuSub = historyHeader(historyDetail, "CPU", false);
        cpuSpark = spark(historyDetail);
        gpuSub = historyHeader(historyDetail, "GPU", true);
        gpuSpark = spark(historyDetail);

        section(page, "Details");
        LinearLayout more = card(page);
        row(more, R.drawable.ic_gauge, "Last minute", "CPU and GPU load graphs", cOnSurface,
                v -> showDetail("Last minute", historyDetail));
        row(more, R.drawable.ic_battery, "Since unplugged", "Drain, screen time and deep sleep", cOnSurface,
                v -> showDetail("Since unplugged", batteryDetail));
    }

    private LinearLayout detailBody() {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20), dp(4), dp(20), dp(8));
        return body;
    }

    /** Opens a sheet around a detail view; the view is handed back (detached) when the sheet closes. */
    private void showDetail(String title, LinearLayout body) {
        if (body.getParent() != null) ((ViewGroup) body.getParent()).removeView(body);
        final Dialog[] dlg = new Dialog[1];
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(sheetTitle(title));
        wrap.addView(body);
        LinearLayout footer = new LinearLayout(this);
        footer.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        footer.setPadding(dp(20), dp(12), dp(20), dp(16));
        footer.addView(button("Close", BTN_TONAL, cOnSurface, v -> dlg[0].dismiss()));
        wrap.addView(footer);
        dlg[0] = sheet(wrap);
        dlg[0].setOnDismissListener(d -> wrap.removeView(body));
    }

    /** "CPU ............ Peak 3.01 GHz" above a graph; returns the right-hand detail text. */
    private TextView historyHeader(LinearLayout card, String label, boolean gap) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.BOTTOM);
        row.addView(text(label, 13.0f, cOnSurfaceVar, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        TextView sub = text("", 13.0f, cOnSurfaceVar, false);
        row.addView(sub);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (gap) lp.topMargin = dp(20);
        card.addView(row, lp);
        return sub;
    }

    private static final int[] SPEED_MA = ThermalConfig.SPEED_MA;
    private LinearLayout chargingCard;
    /** ThermalConfig.rev() last drawn: the Control Center tiles change the same settings. */
    private int seenRev = -1;
    private static final String[] SPEED_LABELS = { "15 W", "33 W", "90 W", "Top speed", "Custom" };

    private void buildChargingCard(LinearLayout page) {
        ThermalConfig tc = ThermalConfig.get(this);
        section(page, "Charging");
        chargingCard = card(page);
        chargingCard.setPadding(0, dp(16), 0, dp(12));
        renderChargingCard();
    }

    private void renderChargingCard() {
        ThermalConfig tc = ThermalConfig.get(this);
        LinearLayout card = chargingCard;
        card.removeAllViews();
        int cap = tc.chargeMaxMa();
        boolean top = tc.chargeTopSpeed();
        int preset = SPEED_MA.length; // Custom
        for (int i = 0; i < SPEED_MA.length; i++) if (SPEED_MA[i] == cap && ThermalConfig.SPEED_TOP[i] == top) preset = i;
        final int[] mode = { preset };
        TextView speedLabel = text("Speed", 15.0f, cOnSurface, true);
        speedLabel.setPadding(dp(16), 0, dp(16), dp(10));
        card.addView(speedLabel);
        LinearLayout custom = new LinearLayout(this);
        custom.setOrientation(LinearLayout.VERTICAL);
        // Custom: 0.5 A steps from 0.5 to 15.5 A (the profiles' own ceiling is 15.6 A)
        int start = cap > 0 ? cap : 5000;
        SeekBar amps = slider(custom, "Current limit", 30, Math.max(0, Math.min(30, (start - 500) / 500)),
                p -> String.format(java.util.Locale.US, "%.1f A", (500 + p * 500) / 1000f),
                p -> tc.setChargeMaxMa(500 + p * 500));
        segmented(card, SPEED_LABELS, mode, idx -> {
            boolean isCustom = idx == SPEED_MA.length;
            if (isCustom) tc.setChargeMaxMa(500 + amps.getProgress() * 500);
            else tc.setCharge(SPEED_MA[idx], ThermalConfig.SPEED_TOP[idx]);
            custom.setVisibility(isCustom ? View.VISIBLE : View.GONE);
        });
        custom.setVisibility(mode[0] == SPEED_MA.length ? View.VISIBLE : View.GONE);
        card.addView(custom);
        slider(card, "Stop charging at", 10, (tc.chargeLimit() - 50) / 5,
                p -> p == 10 ? "Off" : (50 + p * 5) + "%",
                p -> tc.setChargeLimit(50 + p * 5));
        TextView note = text("Watts are approximate. Charging resumes 3% below the stop level, "
                + "and the phone still slows charging when it's hot. Top speed lets it get warmer first, "
                + "also while gaming.", 13.0f, cOnSurfaceVar, false);
        note.setPadding(dp(16), dp(10), dp(16), dp(4));
        card.addView(note);
    }

    private void buildBatteryPage(LinearLayout page) {
        LinearLayout now = statCard(page);
        now.setPadding(dp(8), dp(18), dp(8), dp(20));
        TextView title = text("Right now", 17.0f, cOnSurface, true);
        title.setPadding(dp(12), 0, 0, dp(14));
        now.addView(title);
        LinearLayout row = new LinearLayout(this);
        now.addView(row);
        batNow = dashStat(row, "Current", 32);
        batTemp = dashStat(row, "Temp", 32);
        batLevel = dashStat(row, "Level", 32);
        batState = dashStat(row, "On battery", 32);
        batStateLabel = (TextView) ((ViewGroup) batState.getParent()).getChildAt(1);
        buildChargingCard(page);

        LinearLayout table = batteryDetail = detailBody();
        String[][] rows = BatteryTracker.get(this).rows();
        batValues = new TextView[rows.length];
        for (int k = 0; k < rows.length; k++) {
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.addView(text(rows[k][0], 15.0f, cOnSurfaceVar, false),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
            batValues[k] = text(rows[k][1], 15.0f, cOnSurface, true);
            batValues[k].setGravity(Gravity.END);
            r.addView(batValues[k]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (k > 0) lp.topMargin = dp(k == 2 || k == 4 ? 22 : 12); // drain · screen · sleep groups
            table.addView(r, lp);
        }
    }

    private void updateMonitor() {
        float[] load = sysStats.cpuLoad();
        long peak = 0;
        for (int i = 0; i < SysStats.CORES; i++) {
            long f = SysStats.curFreqKHz(i);
            peak = Math.max(peak, f);
            coreFreq[i].setText(f > 0 ? freq(f) : "off");
            float l = load != null ? load[i + 1] / 100f : 0f;
            coreBar[i].animate().scaleX(l).setDuration(400L).setInterpolator(EASE).start();
        }
        if (load == null) {
            cpuRing.set(-1);
            cpuSub.setText("Needs the module's SELinux rules");
        } else {
            cpuSub.setText(peak > 0 ? "Peak " + freq(peak) : "");
            if (monitorTicks > 0) { // the first read has no previous sample to diff
                cpuRing.set(load[0]);
                cpuSpark.push(load[0]);
            }
        }
        dashTemp.setText(BatteryTracker.get(this).tempText() + "C");
        android.view.Display d = getDisplay();
        dashHz.setText(d != null ? Math.round(d.getRefreshRate()) + " Hz" : "–");
        long busy = SysStats.gpuBusy();
        if (busy < 0) {
            gpuRing.set(-1);
            gpuSub.setText("Needs the module's SELinux rules");
        } else {
            gpuRing.set(busy);
            long clk = SysStats.gpuClkHz(), max = SysStats.gpuMaxHz(), t = SysStats.gpuTempMilliC();
            String sub = clk > 0 ? (clk / 1_000_000) + (max > 0 ? " / " + (max / 1_000_000) : "") + " MHz" : "";
            if (t > 0) sub += String.format(Locale.US, " · %.1f°", t / 1000f);
            gpuSub.setText(sub);
            gpuSpark.push(busy);
        }
    }

    private void updateBattery() {
        BatteryTracker bt = BatteryTracker.get(this);
        batNow.setText(bt.nowMa());
        batTemp.setText(bt.tempText() + "C");
        int lvl = bt.level();
        batLevel.setText(lvl >= 0 ? lvl + "%" : "–");
        boolean charging = bt.isCharging();
        batState.setText(charging ? "Charging" : bt.sinceText());
        batStateLabel.setText(charging ? "Status" : "On battery");
    }

    private void updateBatteryTable() {
        String[][] rows = BatteryTracker.get(this).rows();
        for (int k = 0; k < rows.length && k < batValues.length; k++) batValues[k].setText(rows[k][1]);
    }

    private static String freq(long kHz) {
        return kHz >= 1_000_000 ? String.format(Locale.US, "%.2f GHz", kHz / 1e6) : (kHz / 1000) + " MHz";
    }

    private void buildThermalPage(LinearLayout page) {
        LinearLayout head = new LinearLayout(this); // section label with the live sconfig on the right
        head.setGravity(Gravity.BOTTOM);
        head.setPadding(dp(20), dp(28), dp(20), dp(10));
        head.addView(text("Profile", 13.0f, cOnSurfaceVar, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        thermalStatusSub = text("", 13.0f, cOnSurfaceVar, false);
        thermalStatusSub.setOnClickListener(v -> refreshThermalStatus());
        head.addView(thermalStatusSub);
        page.addView(head);
        thermalTiles = card(page);
        thermalTiles.setShowDividers(LinearLayout.SHOW_DIVIDER_NONE);
        thermalTiles.setPadding(dp(12), dp(12), dp(12), dp(12));
        renderProfileTiles();

        section(page, "Per-app scenes");
        thermalList = card(page);
        renderThermalApps();
        refreshThermalStatus();
    }

    private void buildTouchPage(LinearLayout page) {
        ThermalConfig tc = ThermalConfig.get(this);
        section(page, "Touch HAL");
        LinearLayout hal = card(page);
        touchHalSub = row(hal, R.drawable.ic_touch, "Xiaomi touchfeature", "Checking…", cOnSurface,
                v -> refreshThermalStatus());
        row(hal, R.drawable.ic_search, "Diagnostics", "Read back every touchfeature mode",
                cOnSurface, v -> showTouchDiagnostics());
        if (!hasUsageAccess()) {
            row(hal, R.drawable.ic_key, "Usage access missing",
                    "Needed to detect games. Tap to grant",
                    cError, v -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
        }

        section(page, "Built-in game list");
        Switch auto = toggle(card(page), "Game touch for known games",
                "Genshin, PUBG, CODM, BGMI and more");
        auto.setChecked(tc.autoGames());
        auto.setOnCheckedChangeListener((b, on) -> tc.setAutoGames(on));

        section(page, "Your games");
        touchList = card(page);
        renderTouchApps();
    }

    static final String[] TILE_LABELS = {"Auto", "Balanced", "Performance", "Battery", "No limits", "Gaming"};
    static final int[] TILE_ICONS = {R.drawable.ic_auto, R.drawable.ic_balance, R.drawable.ic_bolt,
            R.drawable.ic_battery, R.drawable.ic_gauge, R.drawable.ic_tab_games, R.drawable.ic_tab_tune};

    /** Preset grid: one tile per profile (2 per row), the active one filled; a hint line under it. */
    private void renderProfileTiles() {
        ThermalConfig tc = ThermalConfig.get(this);
        String cur = tc.profile();
        boolean custom = cur.startsWith("sconfig:");
        thermalTiles.removeAllViews();
        int n = TILE_LABELS.length + 1;
        LinearLayout line = null;
        for (int i = 0; i < n; i++) {
            if (i % 2 == 0) {
                line = new LinearLayout(this);
                thermalTiles.addView(line);
            }
            final boolean isCustom = i == TILE_LABELS.length;
            final String id = isCustom ? null : ThermalConfig.PROFILE_IDS[i];
            boolean sel = isCustom ? custom : id.equals(cur);
            String label = isCustom ? (custom ? "sconfig " + cur.substring(8) : "Custom") : TILE_LABELS[i];
            View tile = profileTile(TILE_ICONS[i], label, sel, v -> {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                if (isCustom) {
                    pickCustomSconfig();
                } else {
                    tc.setProfile(id);
                    renderProfileTiles();
                    pop(selectedTile);
                    refreshThermalStatusSoon();
                }
            });
            if (sel) selectedTile = tile;
            line.addView(tile);
        }
        if (n % 2 == 1) { // keep the last tile half-width: spacer with the same margins as a tile
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, 0, 1.0f);
            sp.setMargins(dp(4), dp(4), dp(4), dp(4));
            line.addView(new View(this), sp);
        }
    }

    private View profileTile(int iconRes, String label, boolean selected, View.OnClickListener onClick) {
        LinearLayout tile = new LinearLayout(this);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(dp(14), 0, dp(10), 0);
        tile.setMinimumHeight(dp(60));
        GradientDrawable bg = rounded(selected ? cPrimary : veil(0.07f), 16);
        tile.setBackground(new RippleDrawable(ColorStateList.valueOf(withAlpha(selected ? cOnPrimary : cOnSurface,
                0.12f)), bg, null));
        tile.setOnClickListener(onClick);
        tile.setStateListAnimator(pressScale(0.95f));
        tile.setSelected(selected);
        tile.setContentDescription(label + (selected ? ", selected" : ""));
        ImageView iv = new ImageView(this);
        iv.setImageResource(iconRes);
        iv.setImageTintList(ColorStateList.valueOf(selected ? cOnPrimary : cOnSurface));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(22), dp(22));
        ilp.rightMargin = dp(12);
        tile.addView(iv, ilp);
        TextView tv = text(label, 14.0f, selected ? cOnPrimary : cOnSurface, true);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tile.addView(tv);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        lp.setMargins(dp(4), dp(4), dp(4), dp(4));
        tile.setLayoutParams(lp);
        return tile;
    }

    /** The newly chosen tile lands with a small spring. */
    private void pop(View v) {
        if (v == null) return;
        v.setScaleX(0.92f);
        v.setScaleY(0.92f);
        v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(360L)
                .setInterpolator(new OvershootInterpolator(2.2f)).start();
    }

    /** Custom profile: every sconfig as a tile (number, then its name), 3 per row; tap applies and closes. */
    private void pickCustomSconfig() {
        ThermalConfig tc = ThermalConfig.get(this);
        final Dialog[] dlg = new Dialog[1];
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(dp(16), 0, dp(16), dp(8));
        LinearLayout line = null;
        int n = ThermalConfig.SCONFIGS.length;
        for (int i = 0; i < n; i++) {
            if (i % 3 == 0) {
                line = new LinearLayout(this);
                grid.addView(line);
            }
            final int id = ThermalConfig.SCONFIGS[i];
            final boolean sel = tc.profile().equals("sconfig:" + id);
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setMinimumHeight(dp(68));
            tile.setPadding(dp(6), dp(8), dp(6), dp(8));
            tile.setBackground(new RippleDrawable(ColorStateList.valueOf(withAlpha(sel ? cOnPrimary : cOnSurface,
                    0.12f)), rounded(sel ? cPrimary : veil(0.07f), 16), null));
            tile.setStateListAnimator(pressScale(0.95f));
            tile.setContentDescription("sconfig " + ThermalConfig.sconfigLabel(id) + (sel ? ", selected" : ""));
            TextView num = text(String.valueOf(id), 20.0f, sel ? cOnPrimary : cOnSurface, true);
            num.setGravity(Gravity.CENTER);
            tile.addView(num);
            TextView name = text(ThermalConfig.SCONFIG_NAMES[i], 12.0f,
                    sel ? withAlpha(cOnPrimary, 0.75f) : cOnSurfaceVar, false);
            name.setGravity(Gravity.CENTER);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tile.addView(name);
            tile.setOnClickListener(v -> {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                dlg[0].dismiss();
                tc.setProfile("sconfig:" + id);
                renderProfileTiles();
                pop(selectedTile);
                refreshThermalStatusSoon();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            line.addView(tile, lp);
        }
        for (int k = n % 3; k != 0 && k < 3; k++) { // pad the last row so its tiles keep the grid width
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, 0, 1.0f);
            sp.setMargins(dp(4), dp(4), dp(4), dp(4));
            line.addView(new View(this), sp);
        }
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(grid);
        LinearLayout footer = new LinearLayout(this);
        footer.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        footer.setPadding(dp(20), dp(8), dp(20), dp(16));
        footer.addView(button("Cancel", BTN_TONAL, cOnSurface, v -> dlg[0].dismiss()));
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(sheetTitle("Fixed sconfig"));
        // the grid scrolls inside at most 60% of the screen, so the title and Cancel stay put
        wrap.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Math.min(dp(76) * ((n + 2) / 3) + dp(8), (int) (getResources().getDisplayMetrics().heightPixels * 0.6f))));
        wrap.addView(footer);
        dlg[0] = sheet(wrap);
    }

    /** After a change: the daemon applies it a moment later, so read the status again once it has. */
    private void refreshThermalStatusSoon() {
        refreshThermalStatus();
        mainHandler.postDelayed(this::refreshThermalStatus, 500);
        mainHandler.postDelayed(this::refreshThermalStatus, 2500); // the daemon's 2 s poll, if inotify is refused
    }

    /** Refreshes both tabs' status rows. */
    private void refreshThermalStatus() {
        // HAL lookup is a blocking binder call: keep it off the UI thread.
        new Thread(() -> {
            String sc;
            try {
                sc = new String(Files.readAllBytes(
                        new File("/sys/class/thermal/thermal_message/sconfig").toPath())).trim();
            } catch (Exception e) {
                sc = "n/a";
            }
            boolean ours = new File(createDeviceProtectedStorageContext().getFilesDir(), "scene.json").exists();
            String scLabel = sc.matches("\\d+") ? ThermalConfig.sconfigLabel(Integer.parseInt(sc)) : sc;
            String thermal = "Running sconfig " + scLabel;
            boolean halOk = TouchFeature.available();
            String touch = halOk ? "Connected"
                    : "Unavailable: vendor SELinux rules missing";
            mainHandler.post(() -> {
                thermalStatusSub.setText(thermal);
                touchHalSub.setText(touch);
                touchHalSub.setTextColor(halOk ? cOnSurfaceVar : cError);
            });
        }).start();
    }

    private interface AppRowAction { void open(String pkg, String label, Drawable icon); }

    /** "Add app" row + one row per package, shared by both tabs' lists. */
    private void renderAppList(LinearLayout list, List<String> pkgs, String addTitle, String addSub,
            java.util.function.Function<String, String> summary, AppRowAction open) {
        list.removeAllViews();
        row(list, R.drawable.ic_add, addTitle, addSub, cPrimary,
                v -> openSingleAppPicker(addTitle, new LinkedHashSet<>(pkgs), false,
                        picked -> open.open(picked.packageName, picked.label, picked.icon)));
        PackageManager pm = getPackageManager();
        for (String pkg : pkgs) {
            String label;
            Drawable icon = null;
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                label = ai.loadLabel(pm).toString();
                icon = ai.loadIcon(pm);
            } catch (PackageManager.NameNotFoundException e) {
                label = pkg + " (not installed)";
            }
            final String l = label;
            final Drawable ic = icon;
            row(list, ic, l, summary.apply(pkg), cOnSurface, v -> open.open(pkg, l, ic));
        }
    }

    private void renderThermalApps() {
        ThermalConfig tc = ThermalConfig.get(this);
        renderAppList(thermalList, tc.scenePackages(), "Pin an app", "Run an app under a chosen thermal scene",
                pkg -> sceneSummary(tc.app(pkg).optString("scene", "")), this::showSceneEditor);
    }

    private void renderTouchApps() {
        ThermalConfig tc = ThermalConfig.get(this);
        renderAppList(touchList, tc.touchPackages(), "Add game", "Tune touch for one app",
                pkg -> touchSummary(tc.app(pkg)), this::showTouchEditor);
    }

    private static String sceneSummary(String scene) {
        return scene.isEmpty() ? "Automatic"
                : scene.startsWith("sconfig:")
                        ? "sconfig " + ThermalConfig.sconfigLabel(Integer.parseInt(scene.substring(8)))
                        : "Scene: " + scene;
    }

    private static String touchSummary(JSONObject a) {
        if (a == null || !a.optBoolean("touch")) return "Off";
        return (a.optBoolean("expert", false) ? "Expert preset " + a.optInt("preset", ThermalConfig.EXPERT_DEF)
                : "Custom tuning") + (a.optBoolean("super", true) ? " · super report" : "");
    }

    /** Sheet with the app header, the given body and Remove / Cancel / Save. */
    private void appSheet(String pkg, String appLabel, Drawable appIcon, boolean canRemove, LinearLayout body,
            Runnable onRemove, Runnable onSave) {
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        addAppHeader(inner, appIcon, appLabel, pkg);
        inner.addView(body);
        ScrollView sv = new ScrollView(this);
        sv.addView(inner);
        final Dialog[] dlg = new Dialog[1];
        LinearLayout actions = sheetActionBar(canRemove,
                () -> { dlg[0].dismiss(); onRemove.run(); toast("Removed " + appLabel); },
                () -> dlg[0].dismiss(),
                () -> { dlg[0].dismiss(); onSave.run(); });
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        wrap.addView(actions);
        dlg[0] = sheet(wrap);
    }

    private void showSceneEditor(String pkg, String appLabel, Drawable appIcon) {
        ThermalConfig tc = ThermalConfig.get(this);
        JSONObject cur = tc.app(pkg);
        String pinned = cur == null ? "" : cur.optString("scene", "");
        String builtin = tc.builtinScene(pkg);
        List<String> keys = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (String sn : tc.sceneNames()) { keys.add(sn); names.add("Scene: " + sn); }
        for (int id : ThermalConfig.SCONFIGS) { keys.add("sconfig:" + id); names.add("sconfig " + ThermalConfig.sconfigLabel(id)); }
        // a new pin starts from what the daemon would pick anyway, else the first game scene
        final String[] scene = { !pinned.isEmpty() ? pinned : builtin != null ? builtin : keys.get(0) };

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        section(body, "Thermal scene");
        final TextView sceneSub = row(body, R.drawable.ic_bolt, "Scene",
                names.get(Math.max(0, keys.indexOf(scene[0]))), cOnSurface, null);
        ((View) sceneSub.getParent().getParent()).setOnClickListener(v -> choose("Thermal scene",
                keys.toArray(new String[0]), names.toArray(new String[0]), scene, sceneSub));
        TextView hint = text("Without a pin: " + (builtin != null ? "matches " + builtin : "idle profile"),
                13.0f, cOnSurfaceVar, false);
        hint.setPadding(dp(20), dp(4), dp(20), dp(12));
        body.addView(hint);

        appSheet(pkg, appLabel, appIcon, !pinned.isEmpty(), body, () -> {
            tc.updateApp(pkg, new JSONObject(), List.of("scene"));
            renderThermalApps();
            refreshThermalStatusSoon();
        }, () -> {
            try {
                tc.updateApp(pkg, new JSONObject().put("scene", scene[0]), List.of());
            } catch (JSONException e) {
                throw new IllegalStateException(e);
            }
            renderThermalApps();
            refreshThermalStatusSoon();
        });
    }

    /** NotGameTurbo's per-app screen. */
    private void showTouchEditor(String pkg, String appLabel, Drawable appIcon) {
        ThermalConfig tc = ThermalConfig.get(this);
        JSONObject existing = tc.app(pkg);
        final boolean has = existing != null && existing.has("touch");
        final JSONObject cur = has ? existing : new JSONObject();

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(12), 0, dp(12), 0);

        LinearLayout modeCard = group(body);
        // a newly added game gets game touch on: that is why it is being added
        Switch touch = toggle(modeCard, "Game touch", "Touchfeature game mode while this app is in front");
        touch.setChecked(cur.optBoolean("touch", true));
        Switch superReport = toggle(modeCard, "Super report rate", "Highest touch sampling rate");
        superReport.setChecked(cur.optBoolean("super", true));

        groupLabel(body, "Tuning");
        LinearLayout tuneCard = group(body);
        tuneCard.setPadding(0, dp(12), 0, dp(8));
        // Custom = the five sliders; Expert 1-3 = one touchfeature preset instead
        String[] modes = {"Custom", "Expert 1", "Expert 2", "Expert 3"};
        int[] mode = { cur.optBoolean("expert", false) ? cur.optInt("preset", ThermalConfig.EXPERT_DEF) : 0 };
        LinearLayout sliders = new LinearLayout(this);
        sliders.setOrientation(LinearLayout.VERTICAL);
        View seg = segmented(tuneCard, modes, mode, which -> {
            sliders.animate().cancel();
            sliders.setVisibility(which == 0 ? View.VISIBLE : View.GONE);
            if (which == 0) {
                sliders.setAlpha(0f);
                sliders.animate().alpha(1f).setDuration(220L).setInterpolator(EASE).start();
            }
        });
        TextView hint = text("Expert presets are the touch HAL's own tunings; Custom sets each value.",
                13.0f, cOnSurfaceVar, false);
        hint.setPadding(dp(16), dp(10), dp(16), dp(4));
        tuneCard.addView(hint);
        tuneCard.addView(sliders);
        sliders.setVisibility(mode[0] == 0 ? View.VISIBLE : View.GONE);
        SeekBar[] tune = new SeekBar[ThermalConfig.TUNE_MODES.length];
        for (int i = 0; i < tune.length; i++) {
            tune[i] = slider(sliders, ThermalConfig.TUNE_LABELS[i], ThermalConfig.TUNE_MAX[i],
                    cur.optInt("t" + ThermalConfig.TUNE_MODES[i], ThermalConfig.TUNE_DEF), ThermalConfig.TUNE_DEF);
        }
        CompoundButton.OnCheckedChangeListener sync = (b, on) -> {
            boolean t = touch.isChecked();
            superReport.setEnabled(t);
            setGroupEnabled(tuneCard, t);
        };
        touch.setOnCheckedChangeListener(sync);
        sync.onCheckedChanged(null, false);

        appSheet(pkg, appLabel, appIcon, has, body, () -> {
            tc.updateApp(pkg, new JSONObject(), ThermalConfig.TOUCH_KEYS);
            renderTouchApps();
        }, () -> {
            try {
                JSONObject a = new JSONObject()
                        .put("touch", touch.isChecked())
                        .put("super", superReport.isChecked())
                        .put("expert", mode[0] > 0)
                        .put("preset", mode[0] > 0 ? mode[0] : cur.optInt("preset", ThermalConfig.EXPERT_DEF));
                for (int i = 0; i < tune.length; i++) a.put("t" + ThermalConfig.TUNE_MODES[i], tune[i].getProgress());
                tc.updateApp(pkg, a, List.of());
            } catch (JSONException e) {
                throw new IllegalStateException(e);
            }
            renderTouchApps();
        });
    }

    /** A grouped block inside a sheet: the page colour, so it reads as an inset well on the sheet. */
    private LinearLayout group(LinearLayout parent) {
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setBackground(rounded(withAlpha(cBg, night ? 0.55f : 0.5f), 20));
        g.setClipToOutline(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        parent.addView(g, lp);
        return g;
    }

    private void groupLabel(LinearLayout parent, String title) {
        TextView tv = text(title, 13.0f, cOnSurfaceVar, true);
        tv.setPadding(dp(8), dp(20), dp(8), dp(2));
        parent.addView(tv);
    }

    /** Dims the whole group once and disables everything inside it. */
    private void setGroupEnabled(ViewGroup g, boolean on) {
        g.animate().alpha(on ? 1.0f : 0.38f).setDuration(180L).start();
        enableTree(g, on);
    }

    private static void enableTree(ViewGroup g, boolean on) {
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            c.setEnabled(on);
            if (c instanceof ViewGroup) enableTree((ViewGroup) c, on);
        }
    }

    /** Segmented control: one choice of a few, the chosen segment in ink. mode[0] holds the index. */
    private View segmented(LinearLayout parent, String[] labels, int[] mode,
            java.util.function.IntConsumer onPick) {
        LinearLayout bar = new LinearLayout(this);
        bar.setBackground(rounded(veil(0.07f), 14));
        bar.setPadding(dp(4), dp(4), dp(4), dp(4));
        TextView[] segs = new TextView[labels.length];
        Runnable paint = () -> {
            for (int i = 0; i < segs.length; i++) {
                boolean on = i == mode[0];
                segs[i].setBackground(on ? rounded(cPrimary, 10) : null);
                segs[i].setTextColor(on ? cOnPrimary : cOnSurface);
                segs[i].setSelected(on);
            }
        };
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView t = text(labels[i], 14.0f, cOnSurface, true);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            t.setOnClickListener(v -> {
                if (mode[0] == idx) return;
                v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                mode[0] = idx;
                paint.run();
                onPick.accept(idx);
            });
            t.setStateListAnimator(pressScale(0.94f));
            segs[i] = t;
            bar.addView(t, new LinearLayout.LayoutParams(0, dp(40), 1.0f));
        }
        paint.run();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(12), 0, dp(12), 0);
        parent.addView(bar, lp);
        return bar;
    }

    /** Discrete slider 0..max: thick track, ink fill, a tick per step, the value spelled out on the right. */
    private SeekBar slider(LinearLayout parent, String label, int max, int value, int def) {
        return slider(parent, label, max, value, p -> sliderValue(p, def), null);
    }

    private SeekBar slider(LinearLayout parent, String label, int max, int value,
            java.util.function.IntFunction<String> fmt, java.util.function.IntConsumer onRelease) {
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(16), dp(12), dp(16), 0);
        head.addView(text(label, 15.0f, cOnSurface, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        TextView t = text(fmt.apply(value), 14.0f, cOnSurfaceVar, false);
        head.addView(t);
        parent.addView(head);

        SeekBar s = new SeekBar(this);
        s.setMin(0);
        s.setMax(max);
        s.setProgress(value);
        GradientDrawable track = rounded(cSurfaceVar, 3);
        GradientDrawable fill = rounded(cPrimary, 3);
        LayerDrawable bar = new LayerDrawable(new Drawable[] {
                track, new android.graphics.drawable.ClipDrawable(fill, Gravity.START,
                        android.graphics.drawable.ClipDrawable.HORIZONTAL) });
        bar.setId(0, android.R.id.background);
        bar.setId(1, android.R.id.progress);
        s.setProgressDrawable(bar);
        s.setMinHeight(dp(6));
        s.setMaxHeight(dp(6));
        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(cPrimary);
        thumb.setStroke(dp(4), cBg);
        thumb.setSize(dp(24), dp(24));
        s.setThumb(thumb);
        s.setSplitTrack(false);
        GradientDrawable tick = new GradientDrawable();
        tick.setShape(GradientDrawable.OVAL);
        tick.setColor(cOnSurfaceVar);
        tick.setSize(dp(4), dp(4));
        if (max <= 12) s.setTickMark(tick); // a dot per step only while the steps are few
        s.setPadding(dp(28), dp(10), dp(28), dp(10)); // thumb edge lines up with the label's 16dp inset
        s.setContentDescription(label);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int p, boolean user) {
                t.setText(fmt.apply(p));
                if (user) sb.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
            }
            @Override
            public void onStartTrackingTouch(SeekBar sb) {
                sb.animate().scaleY(1.06f).setDuration(120L).start();
            }
            @Override
            public void onStopTrackingTouch(SeekBar sb) {
                sb.animate().scaleY(1.0f).setDuration(200L).start();
                if (onRelease != null) onRelease.accept(sb.getProgress());
            }
        });
        parent.addView(s);
        return s;
    }

    private static String sliderValue(int v, int def) {
        return v == def ? v + " · default" : String.valueOf(v);
    }

    private void showTouchDiagnostics() {
        TextView out = text("Querying…", 13.0f, cOnSurface, false);
        out.setTypeface(Typeface.MONOSPACE);
        out.setPadding(dp(24), dp(8), dp(24), 0);
        showGlass(new AlertDialog.Builder(this).setTitle("Touch HAL modes").setView(out)
                .setPositiveButton(android.R.string.ok, null));
        new Thread(() -> {
            StringBuilder sb = new StringBuilder();
            if (!TouchFeature.available()) {
                sb.append("vendor.xiaomi.hw.touchfeature.ITouchFeature/default not reachable.\n"
                        + "Check the HAL runs and the priv_app touchfeature rules are in the vendor policy.");
            } else {
                for (int i = 0; i < TouchFeature.ALL_MODES.length; i++) {
                    sb.append(String.format("%3d %-19s %s%n", TouchFeature.ALL_MODES[i],
                            TouchFeature.ALL_MODE_NAMES[i], TouchFeature.describe(TouchFeature.ALL_MODES[i])));
                }
            }
            mainHandler.post(() -> out.setText(sb));
        }).start();
    }

    private boolean hasUsageAccess() {
        AppOpsManager ops = getSystemService(AppOpsManager.class);
        int mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(), getPackageName());
        return mode == AppOpsManager.MODE_DEFAULT
                ? checkSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
                : mode == AppOpsManager.MODE_ALLOWED;
    }

    // -------------------------------------------------------------------------
    // Spoof tab: Play Integrity Fix + TrickyStore + GameProps. Reads/writes the 8
    // spoof_* Settings.Secure keys the patched framework consumes. The engines read
    // these via IActivityManager binder getters (see spof/REPORT.md §2); here we only
    // persist the keys, so the UI is useful even before the framework pair is flashed
    // (writes just have no effect until then).
    // -------------------------------------------------------------------------

    private void buildSpoofPage(LinearLayout page) {
        // Play Integrity config (the fingerprint/Build-fields document) and its in-config flags.
        // The stored key is the single source of truth: the editor saves it verbatim, each flag
        // toggle reads-parses-sets-writes it, and saving the editor re-syncs the toggles.
        section(page, "Play Integrity Fix");
        LinearLayout pifCard = card(page);
        section(page, "PIF flags");
        LinearLayout flagCard = card(page);

        final Switch[] pifFlags = new Switch[PIF_FLAG_KEYS.length];
        final boolean[] flagGuard = { false };
        JSONObject cfg0 = tryParsePif(getSecure(KEY_PIF_CONFIG)); // null if stored text is unparseable
        for (int i = 0; i < PIF_FLAG_KEYS.length; i++) {
            final String fk = PIF_FLAG_KEYS[i];
            Switch sw = toggle(flagCard, PIF_FLAG_LABELS[i], PIF_FLAG_SUBS[i]);
            sw.setChecked(flagOn(cfg0, fk, PIF_FLAG_DEF[i])); // state before the listener, like buildTouchPage
            sw.setOnCheckedChangeListener((b, on) -> {
                if (flagGuard[0]) return;
                if (!writePifFlag(fk, on)) { flagGuard[0] = true; b.setChecked(!on); flagGuard[0] = false; }
            });
            pifFlags[i] = sw;
        }
        // Filled last so afterSave can re-sync the flags; still drawn above them (card order is set above).
        keyRow(pifCard, KEY_PIF_CONFIG, "Fingerprint / Build config",
                "PIF JSON { \"FINGERPRINT\": \"…\", … } or key=value lines", true, null,
                () -> syncPifFlags(pifFlags, flagGuard));

        // Per-app PIF: independent keys, toggled live.
        section(page, "Per-app spoofing");
        LinearLayout appCard = card(page);
        appToggle(appCard, "Google Photos", "Unlimited original-quality backup", KEY_PIF_PHOTOS, true);
        appToggle(appCard, "Netflix", "Widevine L1 playback", KEY_PIF_NETFLIX, false);
        appToggle(appCard, "Snapchat", "Pass device attestation", KEY_PIF_SNAPCHAT, false);

        section(page, "TrickyStore");
        LinearLayout tsCard = card(page);
        keyRow(tsCard, KEY_TS_KEYBOX, "Keybox XML",
                "Paste the <AndroidAttestation> keybox XML; setting it seeds default targets", true, null, null);
        keyRow(tsCard, KEY_TS_PATCH, "Patch level",
                "Lines like security=2024-08-05 under a [all] or [package] header (# comments ok)", true, null, null);
        // The engine splits targets on newlines only, so fold the comma style the user may type into lines.
        keyRow(tsCard, KEY_TS_TARGET, "Target packages",
                "One package per line (commas ok); # for comments", true, t -> t.replace(",", "\n"), null);

        section(page, "GameProps");
        LinearLayout gpCard = card(page);
        keyRow(gpCard, KEY_GAMEPROPS, "Per-app CPU/GPU props",
                "JSON { \"enabled\": true, \"games\": { \"<pkg>\": { \"ro.product.model\": \"…\" } } }", true, null, null);
    }

    /** A card row that opens the shared editor sheet for one Settings.Secure key, with a live status line. */
    private void keyRow(LinearLayout card, String key, String title, String hint, boolean mono,
            java.util.function.Function<String, String> transform, Runnable extraAfterSave) {
        final TextView sub = row(card, R.drawable.ic_key, title, keyStatus(getSecure(key)), cOnSurface, null);
        View rowView = (View) sub.getParent().getParent();
        Runnable afterSave = () -> {
            sub.setText(keyStatus(getSecure(key)));
            if (extraAfterSave != null) extraAfterSave.run();
        };
        rowView.setOnClickListener(v -> openKeyEditor(key, title, hint, mono, transform, afterSave));
    }

    private static String keyStatus(String v) {
        return (v == null || v.trim().isEmpty()) ? "Not set — tap to edit" : "Configured — tap to edit";
    }

    /** Bottom sheet with a multiline editor for one key. In a sheet (not the page) so ADJUST_RESIZE keeps
     *  the field above the keyboard — the activity's own inset handling ignores the IME. */
    private void openKeyEditor(String key, String title, String hint, boolean mono,
            java.util.function.Function<String, String> transform, Runnable afterSave) {
        String cur = getSecure(key);
        final EditText et = multiField(hint, cur == null ? "" : cur, mono);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(sheetTitle(title));
        LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        eLp.setMargins(dp(20), 0, dp(20), 0);
        wrap.addView(et, eLp);
        final Dialog[] dlg = new Dialog[1];
        wrap.addView(sheetActionBar(cur != null,
                () -> { if (putSecure(key, null)) { dlg[0].dismiss(); toast("Cleared"); if (afterSave != null) afterSave.run(); } },
                () -> dlg[0].dismiss(),
                () -> {
                    String t = et.getText().toString();
                    if (transform != null) t = transform.apply(t);
                    String store = t.trim().isEmpty() ? null : t; // blank clears the key
                    if (putSecure(key, store)) {
                        dlg[0].dismiss();
                        toast(store == null ? "Cleared" : "Saved");
                        if (afterSave != null) afterSave.run();
                    }
                }));
        dlg[0] = sheet(wrap);
    }

    private EditText multiField(String hint, String value, boolean mono) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setTextSize(14.0f);
        et.setTextColor(cOnSurface);
        et.setHintTextColor(cOnSurfaceVar);
        et.setBackground(rounded(withAlpha(cOnSurface, 0.07f), 16));
        et.setPadding(dp(16), dp(12), dp(16), dp(12));
        et.setGravity(Gravity.TOP | Gravity.START);
        et.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        et.setSingleLine(false);
        et.setMinLines(4);
        et.setMaxLines(14); // beyond this the field scrolls internally; the sheet stays bounded
        et.setVerticalScrollBarEnabled(true);
        if (mono) et.setTypeface(Typeface.MONOSPACE);
        et.setText(value); // set last, after input type, so nothing caps or reflows a long keybox
        return et;
    }

    /** One of the three independent per-app PIF keys; toggled live ("1"/"0"), reverting on write failure. */
    private void appToggle(LinearLayout card, String title, String sub, String key, boolean def) {
        final boolean[] guard = { false };
        Switch sw = toggle(card, title, sub);
        String v = getSecure(key);
        sw.setChecked(v == null ? def : isOn(v)); // state before the listener
        sw.setOnCheckedChangeListener((b, on) -> {
            if (guard[0]) return;
            if (!putSecure(key, on ? "1" : "0")) { guard[0] = true; b.setChecked(!on); guard[0] = false; }
        });
    }

    /** Sets one flag inside spoof_pif_config, preserving the rest. false if the stored config is
     *  unparseable (so we never clobber a half-typed config) or the write is refused. */
    private boolean writePifFlag(String key, boolean on) {
        JSONObject o = tryParsePif(getSecure(KEY_PIF_CONFIG));
        if (o == null) { toast("Config isn't valid — open it and fix the JSON first"); return false; }
        try {
            if ("VERBOSE_LOGS".equals(key)) {
                o.remove("verboseLogs"); // JsonReader lets the later key win; keep a single verbose key
                o.put(key, on ? 1 : 0);  // read via parseInt, so an int not a boolean
            } else {
                o.put(key, on);
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e); // keys are compile-time constants
        }
        return putSecure(KEY_PIF_CONFIG, pretty(o));
    }

    private void syncPifFlags(Switch[] flags, boolean[] guard) {
        JSONObject o = tryParsePif(getSecure(KEY_PIF_CONFIG));
        guard[0] = true;
        for (int i = 0; i < flags.length; i++) flags[i].setChecked(flagOn(o, PIF_FLAG_KEYS[i], PIF_FLAG_DEF[i]));
        guard[0] = false;
    }

    private static boolean flagOn(JSONObject o, String key, boolean def) {
        if (o == null || !o.has(key)) return def;
        String s = o.optString(key, "").trim();
        if ("VERBOSE_LOGS".equals(key)) {
            try { return Integer.parseInt(s) > 0; } catch (NumberFormatException e) { return isOn(s); }
        }
        return isOn(s);
    }

    private static boolean isOn(String v) {
        return "1".equals(v) || "true".equalsIgnoreCase(v);
    }

    /** Pretty JSON for the engine's strict JsonReader; un-escape the slashes org.json adds to fingerprints. */
    private static String pretty(JSONObject o) {
        try { return o.toString(2).replace("\\/", "/"); }
        catch (JSONException e) { return o.toString().replace("\\/", "/"); }
    }

    /** Current value of a spoof_* key, or null when unset. */
    private String getSecure(String key) {
        return Settings.Secure.getString(getContentResolver(), key);
    }

    /** Writes a spoof_* key (null clears it). Catches the SecurityException thrown until WRITE_SECURE_SETTINGS
     *  is granted (privapp XML not yet flashed), and oversized-value RuntimeExceptions. */
    private boolean putSecure(String key, String value) {
        try {
            Settings.Secure.putString(getContentResolver(), key, value);
            return true;
        } catch (RuntimeException e) {
            toast("Can't write settings — flash the updated privapp permissions (WRITE_SECURE_SETTINGS) and reboot");
            return false;
        }
    }

    // shortcut: tryParsePif turns prop text into JSON, so toggling a flag rewrites a prop-style
    // spoof_pif_config as JSON. Both forms are read by the engine; upgrade only if someone needs the
    // prop format preserved byte-for-byte.
    /** Parses spoof_pif_config into a flag-bearing object. Empty/null → {}. Returns null ONLY when the
     *  text is a non-empty, malformed JSON object, so callers can avoid overwriting it. */
    private JSONObject tryParsePif(String s) {
        if (s == null) return new JSONObject();
        String t = s.trim();
        if (t.isEmpty()) return new JSONObject();
        if (t.startsWith("{")) {
            try { return new JSONObject(t); } catch (JSONException e) { return null; }
        }
        return propToJson(t); // key=value lines; mirrors PlayIntegritySpoofService.parseProp
    }

    private static JSONObject propToJson(String text) {
        JSONObject o = new JSONObject();
        for (String raw : text.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String k = line.substring(0, eq).trim();
            String v = line.substring(eq + 1).trim();
            int h = v.indexOf('#'); // strip a trailing comment, as the engine does
            if (h >= 0) v = v.substring(0, h).trim();
            if (v.isEmpty()) continue;
            try { o.put(k, v); } catch (JSONException ignored) { }
        }
        return o;
    }

    private void buildAbout(LinearLayout container) {
        LinearLayout hero = card(container);
        hero.setShowDividers(LinearLayout.SHOW_DIVIDER_NONE);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setPadding(dp(24), dp(32), dp(24), dp(28));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_launcher);
        logo.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View v, android.graphics.Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(28));
            }
        });
        logo.setClipToOutline(true);
        GradientDrawable rim = new GradientDrawable();
        rim.setCornerRadius(dp(28));
        rim.setStroke(Math.max(1, dp(1)), withAlpha(cOnSurface, 0.14f)); // the dark icon needs an edge on a dark card
        logo.setForeground(rim);
        logo.setContentDescription(getString(R.string.app_name) + " logo");
        hero.addView(logo, new LinearLayout.LayoutParams(dp(96), dp(96)));

        TextView appTitle = text(getString(R.string.app_name), 26.0f, cOnSurface, false);
        bold(appTitle);
        appTitle.setPadding(0, dp(18), 0, dp(6));
        hero.addView(appTitle);

        String ver;
        long code;
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            ver = pi.versionName;
            code = pi.getLongVersionCode();
        } catch (PackageManager.NameNotFoundException e) {
            ver = "?";
            code = 0;
        }
        TextView chip = text("Version " + ver + " · build " + code, 13.0f, cOnSurface, true);
        chip.setBackground(rounded(cSurfaceVar, 12));
        chip.setPadding(dp(12), dp(6), dp(12), dp(6));
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipLp.topMargin = dp(12);
        hero.addView(chip, chipLp);

        section(container, "Developer");
        LinearLayout devCard = card(container);
        link(devCard, R.drawable.ic_send, "Telegram", "t.me/Nischay_12089");
        link(devCard, R.drawable.ic_github, "GitHub", "github.com/nischay12089");

        section(container, "Community");
        LinearLayout commCard = card(container);
        link(commCard, R.drawable.ic_campaign, "Telegram channel", "t.me/Porthubstuff");
        link(commCard, R.drawable.ic_group, "Telegram group", "t.me/porthubofficial");

    }

    private void link(LinearLayout parent, int iconRes, String title, final String domainPath) {
        row(parent, iconRes, title, domainPath, cOnSurface, v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://" + domainPath)));
            } catch (ActivityNotFoundException e) {
                toast("No app can open " + domainPath);
            }
        });
    }

    private void loadPalette() {
        // Graphite: neutral greys with no hue, the ink itself as the accent. Colour is reserved for status.
        night = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        cBg = night ? 0xFF0A0A0A : 0xFFF6F6F6;
        cSurface = night ? 0xFF151515 : 0xFFFFFFFF;
        cSurfaceVar = night ? 0xFF222222 : 0xFFECECEC;
        cOnSurface = night ? 0xFFF2F2F2 : 0xFF0E0E0E;
        cOnSurfaceVar = night ? 0xFF9E9E9E : 0xFF5E5E5E;
        cPrimary = night ? 0xFFF2F2F2 : 0xFF0E0E0E;
        cOnPrimary = night ? 0xFF0E0E0E : 0xFFFFFFFF;
        cPrimaryContainer = night ? 0xFF2A2A2A : 0xFFE4E4E4;
        cOnPrimaryContainer = cOnSurface;
        cTertiary = night ? 0xFFE8B95A : 0xFFA86400; // warning amber (status only)
        cSuccess = night ? 0xFF6BD38A : 0xFF1E8A3E;
        cOutline = night ? 0xFF262626 : 0xFFE3E3E3;
        cError = night ? 0xFFFF8A80 : 0xFFC62828;
    }

    /** Card/bar surface: solid, with a hairline border (alphas kept for call-site compatibility, unused). */
    /** Frosted pane: a faint light wash, brighter at the top, with a thin light edge. */
    private GradientDrawable glass(float topAlpha, float botAlpha, int radiusDp) {
        int wash = 0xFFFFFFFF;
        float boost = night ? 1.0f : 8.0f; // light mode: mostly-white panes over the wallpaper
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {
                withAlpha(wash, Math.min(1f, topAlpha * boost)), withAlpha(wash, Math.min(1f, botAlpha * boost)) });
        if (night) d.setStroke(Math.max(1, dp(1) / 2), withAlpha(0xFFFFFFFF, 0.08f));
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    /** A translucent fill for things that sit on glass (badges, tiles, wells). */
    private int veil(float alpha) {
        return withAlpha(cOnSurface, night ? alpha : alpha * 0.8f);
    }

    /** Static backdrop: two soft neutral lights, so the glass above has something to frost. */
    /** Neutral scrim over the blurred wallpaper; heavier when the system has blur switched off. */
    /** Root background: the glass scrim over the blurred wallpaper (thicker when blur is off). */
    private void applyBackdrop() {
        if (rootView == null) return;
        if (wallView != null) { // own wallpaper: the glass tint sits on the wallpaper view, solid colour under it
            getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(cBg));
            rootView.setBackground(new android.graphics.drawable.ColorDrawable(cBg));
            wallView.setForeground(new android.graphics.drawable.ColorDrawable(
                    withAlpha(cBg, night ? 0.5f : 0.45f)));
            return;
        }
        float a = getWindowManager().isCrossWindowBlurEnabled() ? (night ? 0.5f : 0.45f) : 0.85f;
        rootView.setBackground(new android.graphics.drawable.ColorDrawable(withAlpha(cBg, a)));
    }

    /** Re-reads the wallpaper (off the UI thread) and swaps it in if the user changed it. */
    private void refreshWallpaper() {
        String sig = WallpaperCache.signature(this);
        if (sig.equals(wallSig)) return; // unchanged (the colours listener also fires for the lock screen)
        Bitmap fresh = WallpaperCache.refresh(this);
        mainHandler.post(() -> showWallpaper(sig, fresh));
    }

    /** Shows a freshly read wallpaper; if it could not be read, falls back to the system wallpaper. */
    private void showWallpaper(String sig, Bitmap fresh) {
        if (wallView == null || isDestroyed()) return;
        wallSig = sig;
        if (fresh != null) {
            wallBitmap = fresh;
            wallView.setImageBitmap(fresh);
            return;
        }
        // lost access, or now a live wallpaper: never keep the old picture up, show the real one instead
        wallBitmap = null;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER
                | WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
        getWindow().getAttributes().setBlurBehindRadius(dp(5));
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
        buildUi();
    }

    /** A tile tapped in Control Center changed the profile or charging speed: redraw what shows them. */
    private void syncFromConfig() {
        int rev = ThermalConfig.get(this).rev();
        if (rev == seenRev) return;
        seenRev = rev;
        if (thermalTiles != null) {
            renderProfileTiles();
            refreshThermalStatusSoon(); // the daemon may not have switched yet: read the live sconfig again
        }
        if (chargingCard != null) renderChargingCard();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) syncFromConfig(); // focus comes back when Control Center closes over the app
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        startMonitor();
        syncFromConfig();
        // Changed while the app sat in the background (usually the colours listener has already swapped it):
        // read it here, before the window is shown again, so the old wallpaper never appears. The check is a
        // cheap binder call; only an actual change pays for the read.
        if (wallView != null) {
            String sig = WallpaperCache.signature(this);
            if (!sig.equals(wallSig)) showWallpaper(sig, WallpaperCache.refresh(this));
        }
    }

    private static int withAlpha(int color, float alpha) {
        return (color & 0x00FFFFFF) | (Math.round(alpha * 255.0f) << 24);
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private RippleDrawable ripple() {
        return new RippleDrawable(
                ColorStateList.valueOf(withAlpha(cOnSurface, 0.1f)),
                null,
                new ColorDrawable(Color.WHITE));
    }

    private TextView text(CharSequence s, float sp, int color, boolean medium) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        if (medium) {
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            tv.setFontVariationSettings("'wght' 500"); // ColorOS OpSans is variable: weight comes from its axis
        }
        return tv;
    }

    private static void bold(TextView tv) {
        tv.setTypeface(Typeface.create(Typeface.DEFAULT, 700, false));
        tv.setFontVariationSettings("'wght' 700");
    }

    private void section(LinearLayout parent, String title) {
        TextView tv = text(title, 13.0f, cOnSurfaceVar, true);
        tv.setPadding(dp(20), dp(28), dp(20), dp(10));
        parent.addView(tv);
    }

    private LinearLayout card(LinearLayout parent) {
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setBackground(glass(0.075f, 0.04f, 24));
        ll.setClipToOutline(true);
        ll.setPadding(0, dp(4), 0, dp(4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        ll.setLayoutParams(lp);
        parent.addView(ll);
        return ll;
    }

    private Drawable badge(int iconRes, int tintColor) {
        boolean err = tintColor == cError;
        GradientDrawable bg = rounded(err ? withAlpha(cError, 0.14f) : veil(0.07f), 12);
        Drawable icon = getDrawable(iconRes).mutate();
        icon.setTint(err ? cError : cOnSurface);
        LayerDrawable ld = new LayerDrawable(new Drawable[] { bg, icon });
        ld.setLayerInset(1, dp(9), dp(9), dp(9), dp(9));
        return ld;
    }

    private TextView row(LinearLayout parent, int iconRes, String title, String subtitle,
            int titleColor, View.OnClickListener listener) {
        int iconTint = (titleColor == cError) ? cError : cPrimary;
        return row(parent, badge(iconRes, iconTint), title, subtitle, titleColor, listener);
    }

    private TextView row(LinearLayout parent, Drawable icon, String title, String subtitle,
            int titleColor, View.OnClickListener listener) {
        LinearLayout container = new LinearLayout(this);
        container.setGravity(Gravity.CENTER_VERTICAL);
        container.setMinimumHeight(dp(68));
        container.setPadding(dp(20), dp(12), dp(20), dp(12));
        container.setBackground(ripple());
        container.setOnClickListener(listener);

        if (icon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(icon);
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(40), dp(40));
            iconLp.rightMargin = dp(16);
            container.addView(iv, iconLp);
        }

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text(title, 16.0f, titleColor, true));
        TextView subTv = text(subtitle, 14.0f, cOnSurfaceVar, false);
        subTv.setPadding(0, dp(2), 0, 0);
        col.addView(subTv);
        container.addView(col, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        parent.addView(container);
        return subTv;
    }

    private Switch toggle(LinearLayout parent, String title, String subtitle) {
        SpannableString label = new SpannableString(title + "\n" + subtitle);
        int split = title.length() + 1;
        label.setSpan(new RelativeSizeSpan(0.8125f), split, label.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        label.setSpan(new ForegroundColorSpan(cOnSurfaceVar), split, label.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        Switch sw = new Switch(this);
        sw.setText(label);
        sw.setTextSize(16.0f);
        sw.setTextColor(cOnSurface);
        sw.setGravity(Gravity.CENTER_VERTICAL);
        sw.setSwitchPadding(dp(16));
        sw.setMinHeight(dp(68));
        sw.setPadding(dp(20), dp(12), dp(20), dp(12));
        sw.setBackground(ripple());
        sw.setTrackDrawable(m3Track());
        sw.setThumbDrawable(m3Thumb());
        sw.setSwitchMinWidth(dp(56)); // what Switch measures anyway: 2 x 24dp thumb + 4dp padding each side
        sw.setOnClickListener(v -> v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK));
        parent.addView(sw, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return sw;
    }

    /** Material 3 switch track: 52x32 pill, primary when on, outlined surface-variant when off. */
    private Drawable m3Track() {
        int[][] states = { { -android.R.attr.state_enabled, android.R.attr.state_checked },
                { -android.R.attr.state_enabled }, { android.R.attr.state_checked }, {} };
        GradientDrawable t = new GradientDrawable();
        t.setCornerRadius(dp(16));
        t.setSize(dp(56), dp(32));
        t.setPadding(dp(4), dp(4), dp(4), dp(4)); // keeps the thumb 4dp inside the pill
        t.setColor(new ColorStateList(states, new int[] {
                withAlpha(cPrimary, 0.38f), veil(0.04f), cPrimary, veil(0.08f) }));
        t.setStroke(Math.max(1, dp(3) / 2), new ColorStateList(states, new int[] {
                withAlpha(cPrimary, 0.0f), withAlpha(cOnSurfaceVar, 0.25f), cPrimary,
                withAlpha(cOnSurfaceVar, night ? 0.6f : 0.4f) }));
        return t;
    }

    /** Material 3 switch thumb: 24dp on-primary disc when on, 16dp outline-coloured disc when off. */
    private Drawable m3Thumb() {
        android.graphics.drawable.StateListDrawable d = new android.graphics.drawable.StateListDrawable();
        d.addState(new int[] { android.R.attr.state_checked }, disc(cOnPrimary, 24));
        d.addState(new int[0], disc(cOnSurfaceVar, 16));
        return d;
    }

    /** Pressed views shrink a little and spring back: the tap is felt before anything else happens. */
    private android.animation.StateListAnimator pressScale(float scale) {
        android.animation.StateListAnimator sla = new android.animation.StateListAnimator();
        sla.addState(new int[] { android.R.attr.state_pressed }, scaleTo(scale, 90L));
        sla.addState(new int[0], scaleTo(1.0f, 260L));
        return sla;
    }

    private android.animation.Animator scaleTo(float scale, long ms) {
        android.animation.AnimatorSet set = new android.animation.AnimatorSet();
        set.playTogether(
                android.animation.ObjectAnimator.ofFloat(null, View.SCALE_X, scale),
                android.animation.ObjectAnimator.ofFloat(null, View.SCALE_Y, scale));
        set.setDuration(ms);
        set.setInterpolator(EASE);
        return set;
    }

    private static final android.view.animation.Interpolator EASE =
            new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f);

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        if (spotlight != null) spotlight.track(ev);
        return super.dispatchTouchEvent(ev);
    }

    private Drawable disc(int color, int sizeDp) {
        GradientDrawable c = new GradientDrawable();
        c.setShape(GradientDrawable.OVAL);
        c.setColor(color);
        c.setSize(dp(sizeDp), dp(sizeDp));
        // Every thumb state is a 32dp box with 4dp of plain padding and the dot centred in it. Not an
        // InsetDrawable: Switch subtracts its optical inset AND its padding from the thumb's travel,
        // which stopped the "on" dot 8dp short of the track's end.
        int inset = dp((32 - sizeDp) / 2);
        LayerDrawable box = new LayerDrawable(new Drawable[] { c });
        box.setLayerInset(0, inset, inset, inset, inset);
        box.setPadding(dp(4), dp(4), dp(4), dp(4));
        return box;
    }

    private void work(final Runnable task) {
        busy++;
        if (progress != null) progress.setVisibility(View.VISIBLE); // the spinner lived on the old Home page
        executor.execute(() -> {
            try {
                task.run();
            } finally {
                mainHandler.post(() -> {
                    busy--;
                    if (busy <= 0) {
                        busy = 0;
                        if (progress != null) progress.setVisibility(View.INVISIBLE);
                    }
                });
            }
        });
    }

    private void showGlass(AlertDialog.Builder builder) {
        AlertDialog dlg = builder.create();
        applyBlurBehind(dlg.getWindow());
        dlg.show();
    }

    private void applyBlurBehind(Window w) {
        if (w == null) {
            return;
        }
        try {
            w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
            w.getAttributes().setBlurBehindRadius(dp(8));
        } catch (Throwable ignored) {
        }
    }

    private void refreshAll() {
        String val = getSystemProp(KEY_USB_DEBUG, "");
        if (TextUtils.isEmpty(val)) val = readAdbEnabledProp();
        syncingSwitches = true;
        try {
            usbDebugSwitch.setChecked("true".equalsIgnoreCase(val) || "1".equals(val));
        } finally {
            syncingSwitches = false;
        }
    }

    private static String getSystemProp(String key, String def) {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            Object val = sp.getMethod("get", String.class, String.class).invoke(null, key, def);
            return val instanceof String ? (String) val : def;
        } catch (Throwable ignored) {
            return def;
        }
    }

    private String readAdbEnabledProp() {
        try {
            int v = Settings.Global.getInt(getContentResolver(), Settings.Global.ADB_ENABLED, -1);
            if (v == 0 || v == 1) {
                return String.valueOf(v);
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    // Stock services.jar has no PIF service: set the init prop directly. pif_init_props.rc reacts to it
    // (adbd, usb config, debuggable masks) and keeps it across reboots. Needs the module's
    // "priv_app system_prop property_service set" rule.
    private void saveUsbDebugToggle(final Switch sw, final boolean checked) {
        final String targetVal = checked ? "1" : "0";
        sw.setEnabled(false);
        work(() -> {
            String err = null;
            try {
                Process pr = new ProcessBuilder("/system/bin/setprop", KEY_USB_DEBUG, targetVal)
                        .redirectErrorStream(true).start();
                String out = new String(pr.getInputStream().readAllBytes()).trim();
                if (pr.waitFor() != 0) err = out.isEmpty() ? "setprop failed" : out;
            } catch (Exception e) {
                err = e.getMessage();
            }
            final boolean ok = err == null && targetVal.equals(getSystemProp(KEY_USB_DEBUG, ""));
            final String msg = err;
            mainHandler.post(() -> {
                sw.setEnabled(true);
                if (ok) {
                    toast("USB debugging " + (checked ? "enabled" : "disabled"));
                    return;
                }
                syncingSwitches = true;
                try {
                    sw.setChecked(!checked);
                } finally {
                    syncingSwitches = false;
                }
                toast("Couldn't change USB debugging" + (msg != null ? ": " + msg : " (flash the module's SELinux rule)"));
            });
        });
    }

    // -------------------------------------------------------------------------
    // Searchable app picker (Thermal pins and Touch games)
    // -------------------------------------------------------------------------

    private void openSingleAppPicker(String title, Set<String> excludedPkgs,
            boolean includeSystemByDefault, Consumer<AppEntry> onPicked) {
        openAppPickerInternal(title, excludedPkgs, Collections.emptySet(),
                includeSystemByDefault, false, onPicked, null);
    }

    private static final class AppEntry {
        final String packageName;
        final String label;
        final Drawable icon;
        final boolean system;

        AppEntry(String packageName, String label, Drawable icon, boolean system) {
            this.packageName = packageName;
            this.label = label;
            this.icon = icon;
            this.system = system;
        }
    }

    private void openAppPickerInternal(
            String title,
            Set<String> excludedPkgs,
            Set<String> initialSelected,
            boolean includeSystemDefault,
            boolean multiSelect,
            Consumer<AppEntry> onSinglePick,
            Consumer<Set<String>> onMultiDone) {
        work(() -> {
            PackageManager pm = getPackageManager();
            List<ApplicationInfo> raw = pm.getInstalledApplications(0);
            List<AppEntry> entries = new ArrayList<>();
            String selfPkg = getPackageName();
            for (ApplicationInfo ai : raw) {
                if (ai == null || ai.packageName == null) {
                    continue;
                }
                if (excludedPkgs.contains(ai.packageName)) {
                    continue;
                }
                if (!multiSelect && selfPkg.equals(ai.packageName)) {
                    continue;
                }
                boolean isSys = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                String lbl = ai.loadLabel(pm).toString();
                entries.add(new AppEntry(ai.packageName, lbl, ai.loadIcon(pm), isSys));
            }
            Collections.sort(entries, Comparator.comparing(e -> e.label.toLowerCase()));
            mainHandler.post(() -> showAppPickerSheet(
                    title, entries, initialSelected, includeSystemDefault,
                    multiSelect, onSinglePick, onMultiDone));
        });
    }

    private void showAppPickerSheet(
            String title,
            List<AppEntry> allEntries,
            Set<String> initialSelected,
            boolean includeSystemDefault,
            boolean multiSelect,
            Consumer<AppEntry> onSinglePick,
            Consumer<Set<String>> onMultiDone) {
        if (allEntries.isEmpty()) {
            toast("Every installed app is already added");
            return;
        }
        final Set<String> selected = new LinkedHashSet<>(initialSelected);
        final boolean[] showSys = { includeSystemDefault };
        final List<AppEntry> visible = new ArrayList<>();

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.addView(sheetTitle(title));

        final EditText search = field("Search apps or packages", "");
        Drawable searchIcon = getDrawable(R.drawable.ic_search).mutate();
        searchIcon.setTint(cOnSurfaceVar);
        search.setCompoundDrawablesRelativeWithIntrinsicBounds(searchIcon, null, null, null);
        search.setCompoundDrawablePadding(dp(12));
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.leftMargin = dp(20);
        sLp.rightMargin = dp(20);
        sLp.bottomMargin = dp(8);
        container.addView(search, sLp);

        final CheckBox sysToggle = new CheckBox(this);
        sysToggle.setText("Show system apps");
        sysToggle.setTextColor(cOnSurfaceVar);
        sysToggle.setTextSize(13.0f);
        sysToggle.setButtonTintList(ColorStateList.valueOf(cPrimary));
        sysToggle.setChecked(showSys[0]);
        LinearLayout.LayoutParams sysLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sysLp.leftMargin = dp(16);
        sysLp.rightMargin = dp(20);
        sysLp.bottomMargin = dp(4);
        container.addView(sysToggle, sysLp);

        final BaseAdapter adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return visible.size();
            }

            @Override
            public Object getItem(int position) {
                return visible.get(position);
            }

            @Override
            public long getItemId(int position) {
                return position;
            }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                LinearLayout rowWrap = new LinearLayout(MainActivity.this);
                rowWrap.setGravity(Gravity.CENTER_VERTICAL);
                AppEntry item = visible.get(position);
                TextView sub = MainActivity.this.row(
                        rowWrap, item.icon, item.label, item.packageName, cOnSurface, null);
                View inner = rowWrap.getChildAt(0);
                inner.setClickable(false);
                if (multiSelect) {
                    inner.setLayoutParams(new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
                    CheckBox cb = new CheckBox(MainActivity.this);
                    cb.setChecked(selected.contains(item.packageName));
                    cb.setClickable(false);
                    cb.setFocusable(false);
                    cb.setButtonTintList(ColorStateList.valueOf(cPrimary));
                    LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    cbLp.rightMargin = dp(16);
                    rowWrap.addView(cb, cbLp);
                }
                if (item.system && sub != null) {
                    sub.setText(item.packageName + " · system");
                }
                return rowWrap;
            }
        };

        Runnable refilter = () -> {
            String q = search.getText().toString().trim().toLowerCase();
            visible.clear();
            for (AppEntry e : allEntries) {
                if (!showSys[0] && e.system && !selected.contains(e.packageName)) {
                    continue;
                }
                if (q.isEmpty() || e.label.toLowerCase().contains(q)
                        || e.packageName.toLowerCase().contains(q)) {
                    visible.add(e);
                }
            }
            Collections.sort(visible, (a, b) -> {
                if (multiSelect) {
                    boolean as = selected.contains(a.packageName);
                    boolean bs = selected.contains(b.packageName);
                    if (as != bs) {
                        return as ? -1 : 1;
                    }
                }
                return a.label.compareToIgnoreCase(b.label);
            });
            adapter.notifyDataSetChanged();
        };
        refilter.run();

        ListView listView = new ListView(this);
        listView.setDivider(null);
        listView.setSelector(ripple());
        listView.setAdapter(adapter);
        int listHeight = (int) (getResources().getDisplayMetrics().heightPixels
                * (multiSelect ? 0.48f : 0.54f));
        container.addView(listView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, listHeight));

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                refilter.run();
            }
        });
        sysToggle.setOnCheckedChangeListener((btn, checked) -> {
            showSys[0] = checked;
            refilter.run();
        });

        final Dialog[] dlgRef = new Dialog[1];
        if (multiSelect) {
            LinearLayout footer = new LinearLayout(this);
            footer.setGravity(Gravity.CENTER_VERTICAL);
            footer.setPadding(dp(16), dp(10), dp(16), dp(16));
            footer.addView(button("Clear", BTN_TEXT, cError, v -> {
                selected.clear();
                adapter.notifyDataSetChanged();
            }));
            footer.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1.0f));
            footer.addView(button("Cancel", BTN_TONAL, cOnSurface, v -> dlgRef[0].dismiss()));
            Button doneBtn = button("Done", BTN_FILLED, cOnPrimary, v -> {
                dlgRef[0].dismiss();
                if (onMultiDone != null) {
                    onMultiDone.accept(selected);
                }
            });
            footer.addView(doneBtn, gapBefore(doneBtn, dp(8)));
            container.addView(footer);
        }

        dlgRef[0] = sheet(container);
        listView.setOnItemClickListener((parent, view, position, id) -> {
            AppEntry picked = visible.get(position);
            if (multiSelect) {
                if (selected.contains(picked.packageName)) {
                    selected.remove(picked.packageName);
                } else {
                    selected.add(picked.packageName);
                }
                adapter.notifyDataSetChanged();
            } else {
                dlgRef[0].dismiss();
                if (onSinglePick != null) {
                    onSinglePick.accept(picked);
                }
            }
        });
    }

    // -------------------------------------------------------------------------
    // Shared Sheet & Widget Helpers
    // -------------------------------------------------------------------------

    private void addAppHeader(LinearLayout parent, Drawable icon, String label, String pkg) {
        LinearLayout hdr = new LinearLayout(this);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setPadding(dp(20), dp(24), dp(20), dp(8));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(icon);
        hdr.addView(iv, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.setPadding(dp(16), 0, 0, 0);
        TextView name = text(label, 20.0f, cOnSurface, false);
        bold(name);
        txt.addView(name);
        txt.addView(text(pkg, 13.0f, cOnSurfaceVar, false));
        hdr.addView(txt);
        parent.addView(hdr);
    }

    private LinearLayout sheetActionBar(
            boolean showRemove, Runnable onRemove, Runnable onCancel, Runnable onSave) {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(12), dp(16), dp(16));
        if (showRemove) {
            bar.addView(button("Remove", BTN_TEXT, cError, v -> onRemove.run()));
        }
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1.0f));
        bar.addView(button("Cancel", BTN_TONAL, cOnSurface, v -> onCancel.run()));
        Button save = button("Save", BTN_FILLED, cOnPrimary, v -> onSave.run());
        bar.addView(save, gapBefore(save, dp(8)));
        return bar;
    }

    private Dialog sheet(View content) {
        LinearLayout frame = new LinearLayout(this);
        frame.setOrientation(LinearLayout.VERTICAL);
        View handle = new View(this);
        handle.setBackground(rounded(withAlpha(cOnSurfaceVar, 0.5f), 2));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(36), dp(4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.topMargin = dp(12);
        frame.addView(handle, hlp);
        frame.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dlg.setContentView(frame);
        Window w = dlg.getWindow();
        if (w != null) {
            // frosted pane: the sheet blurs what is directly behind it, on top of the dimmed screen blur
            GradientDrawable pane = rounded(withAlpha(cSurface, night ? 0.6f : 0.66f), 28);
            if (night) pane.setStroke(Math.max(1, dp(1) / 2), withAlpha(0xFFFFFFFF, 0.08f));
            w.setBackgroundDrawable(new InsetDrawable(pane, dp(8)));
            w.setBackgroundBlurRadius(dp(16));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
            w.setWindowAnimations(android.R.style.Animation_InputMethod); // slides up from the bottom
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            applyBlurBehind(w);
        }
        dlg.show();
        return dlg;
    }

    private EditText field(String hint, String value) {
        EditText et = new EditText(this);
        et.setSingleLine(true);
        et.setHint(hint);
        et.setText(value);
        et.setTextSize(15.0f);
        et.setTextColor(cOnSurface);
        et.setHintTextColor(cOnSurfaceVar);
        et.setBackground(rounded(withAlpha(cOnSurface, 0.07f), 16));
        et.setPadding(dp(16), dp(12), dp(16), dp(12));
        return et;
    }

    private TextView sheetTitle(String title) {
        TextView tv = text(title, 22.0f, cOnSurface, false);
        bold(tv);
        tv.setPadding(dp(20), dp(24), dp(20), dp(12));
        return tv;
    }

    private static String noneIfEmpty(String s) {
        return (s == null || s.isEmpty()) ? "None" : s;
    }

    private void choose(String title, String[] ids, String[] holder, TextView summaryView) {
        String[] labels = new String[ids.length];
        for (int i = 0; i < ids.length; i++) {
            labels[i] = noneIfEmpty(ids[i]);
        }
        choose(title, ids, labels, holder, summaryView);
    }

    private void choose(String title, String[] ids, String[] labels, String[] holder, TextView summaryView) {
        showGlass(new AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(labels, Arrays.asList(ids).indexOf(holder[0]), (d, which) -> {
                    holder[0] = ids[which];
                    summaryView.setText(labels[which]);
                    d.dismiss();
                }));
    }

    private static final int BTN_TEXT = 0, BTN_TONAL = 1, BTN_FILLED = 2;

    /** Buttons share one height, padding and radius; the kind sets only the fill. */
    private Button button(String title, int kind, int textColor, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(title);
        b.setAllCaps(false);
        b.setTextSize(15.0f);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setFontVariationSettings("'wght' 560");
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(dp(20), 0, dp(20), 0);
        b.setGravity(Gravity.CENTER);
        int fill = kind == BTN_FILLED ? cPrimary : kind == BTN_TONAL ? veil(0.09f) : 0;
        int fg = kind == BTN_FILLED ? cOnPrimary : textColor;
        b.setTextColor(fg);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(withAlpha(fg, 0.16f)),
                kind == BTN_TEXT ? null : rounded(fill, 24), rounded(0xFFFFFFFF, 24)));
        b.setStateListAnimator(pressScale(0.96f));
        b.setOnClickListener(listener);
        b.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)));
        return b;
    }

    private static LinearLayout.LayoutParams gapBefore(View v, int px) {
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
        lp.leftMargin = px;
        return lp;
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private int dp(int px) {
        return Math.round(px * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        mainHandler.removeCallbacks(monitorTick);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            work(() -> {
                BatteryTracker bt = BatteryTracker.get(this);
                bt.sample();
                bt.publish();
            });
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        WallpaperManager.getInstance(this).removeOnColorsChangedListener(wallListener);
        executor.shutdownNow();
    }
}
