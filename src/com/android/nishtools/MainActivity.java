package com.android.nishtools;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.WallpaperManager;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Insets;
import android.content.ContentResolver;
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
import android.text.style.TabStopSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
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

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import android.app.AppOpsManager;
import android.widget.SeekBar;
import org.json.JSONException;
import android.widget.CompoundButton;
import java.nio.file.Files;
import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Rootless PIF & Hide My Applist manager UI ("ニシュチャイTools").
 */
public final class MainActivity extends Activity {
    private static final int NAV_PAD = 6;
    private int tabW = 80; // set in buildUi so the few tabs fill the bar
    private static final int REQ_PICK_KEYBOX = 1001;
    private static final int REQ_PICK_PIF_PROP = 1002;
    private static final int REQ_EXPORT_KEYBOX = 1003;

    private static final String[] TAB_LABELS = { "Monitor", "Battery", "Thermal", "Touch", "Integrity", "About" };
    private static final int[] TAB_ICONS = {
            R.drawable.ic_gauge, R.drawable.ic_battery, R.drawable.ic_thermo, R.drawable.ic_touch, R.drawable.ic_tab_shield,
            R.drawable.ic_tab_info };
    private static final int TAB_MONITOR = 0;
    private static final int TAB_BATTERY = 1;

    private static final String[][] INTEGRITY_TOGGLES = {
            { "spoofBuild", "Build fingerprint", "Report the Pixel build to Play Services" },
            { "spoofProps", "System properties", "Hide ROM properties from DroidGuard" },
            { "spoofProvider", "Keystore provider", "Intercept attestation in AndroidKeyStore" },
            { "spoofKeybox", "Keybox attestation", "Sign attestation with the active keybox" },
            { "spoofBrokenTee", "Broken-TEE fallback", "Software key when the TEE fails" },
            { "forceSoftwareTee", "Force software TEE", "Skip TEE and StrongBox always" },
            { "spoofSignature", "Release signature", "Present the AOSP release signature" },
            { "spoofVendingBuild", "Play Store build", "Apply the fingerprint to Play Store" },
            { "spoofVendingSdk", "Play Store legacy SDK", "Report SDK 32 for the legacy verdict" }
    };

    private static final String[][] APP_TOGGLES = {
            { "spoofPixelProps", "Pixel features", "Pixel model properties for Google apps" },
            { "spoofPhotos", "Google Photos", "Original-quality backup" },
            { "spoofTensorFeatures", "Tensor features", "Unlock Tensor-only Google features" },
            { "spoofSnapchat", "Snapchat", "Device profile for Snapchat" }
    };

    private static final String[] PROFILE_TOGGLE = {
            "spoofGameProps", "Device profiles", "Apply each app's device profile and custom identity"
    };
    private static final String[] GAME_TOGGLE = {
            "spoofAdvanced", "GPU and CPU presets", "Apply each app's GPU and SoC presets below"
    };
    // Rule keys owned by each page; the other page's keys are preserved on save.
    private static final String[] PROFILE_KEYS = { "profile", "props", "tensor" };
    private static final String[] GAME_KEYS = { "gpu", "cpu" };

    private static final String KEY_USB_DEBUG = "persist.sys.nischaydebug";
    private static final String[] USB_DEBUG_TOGGLE = {
            KEY_USB_DEBUG, "USB debugging", "Applies live"
    };
    private static final String[] DEBUG_TOGGLE = {
            "DEBUG", "Debug logging", "Verbose hook logs in logcat"
    };

    private static final String[] PIXEL_MODEL_IDS = {
            "kodiak", "mustang", "tangorpro", "husky"
    };
    private static final String[] PIXEL_MODEL_LABELS = {
            "Pixel 11 Pro XL (kodiak)",
            "Pixel 10 Pro XL (mustang)",
            "Pixel Tablet (tangorpro)",
            "Pixel 8 Pro (husky)"
    };

    private static final String[] GAME_PROFILE_IDS = {
            "", "PXL11PXL", "PXL10PXL", "PXL", "OP13_GL", "OP13", "OP12", "OP8P5G", "BS4C", "F5",
            "GZF5", "HMV2R", "LY700", "LY70023", "MI11TP", "MI13", "MI13P", "MI14P", "RM9P", "RM10P",
            "RM15P5G", "RMX14", "RMP35G", "ROG6DU", "ROG8P", "ROG9P", "S25U"
    };
    // Parallel to GAME_PROFILE_IDS (names from AppSpoofCatalog).
    private static final String[] GAME_PROFILE_LABELS = {
            "None", "Pixel 11 Pro XL", "Pixel 10 Pro XL", "Pixel XL", "OnePlus 13 (Global)",
            "OnePlus 13 (China)", "OnePlus 12", "OnePlus 8 Pro 5G", "Black Shark 4", "POCO F5",
            "Galaxy Z Fold 5", "Honor Magic V2 RSR", "Lenovo Legion Y700", "Lenovo Legion Y700 (2023)",
            "Xiaomi 11T Pro", "Xiaomi 13", "Xiaomi 13 Pro", "Xiaomi 14 Pro", "RedMagic 9 Pro",
            "RedMagic 10 Pro", "Realme 15 Pro 5G", "Realme 14", "Realme P3 5G",
            "ROG Phone 6D Ultimate", "ROG Phone 8 Pro", "ROG Phone 9 Pro", "Galaxy S25 Ultra"
    };
    private static final String[] GPU_PRESET_IDS = {
            "", "adreno830", "adreno840", "adreno750", "adreno740", "adreno730", "adreno720",
            "mali_g925", "mali_g920", "mali_g720", "mali_g715", "maleoon920", "maleoon910",
            "apple_a18pro"
    };
    private static final String[] CPU_PRESET_IDS = {
            "", "sd8elite", "sd8gen3", "dimensity9400", "kirin9020", "kirin9030pro"
    };

    private static final String[][] HMA_PRESET_META = {
            { "detector_apps", "Detectors", "Root, Magisk, Applist & Integrity detectors" },
            { "root_apps", "Root apps", "Managers, KSU/APatch & superuser utilities" },
            { "xposed", "Xposed & PifManager", "Xposed modules & HMA/PIF tools" },
            { "sus_apps", "Suspicious apps", "Termux, file managers & testkey tools" },
            { "shizuku_dhizuku", "Shizuku / Dhizuku", "Shizuku, Dhizuku & provider apps" },
            { "custom_rom", "Custom ROM", "LineageOS / EvoX / overlay packages" },
            { "accessibility_apps", "Accessibility apps", "Apps binding Accessibility Services" }
    };

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Map<String, Switch> switches = new LinkedHashMap<>();
    private final List<View> pages = new ArrayList<>();
    private final ExecutorService iconExecutor = Executors.newSingleThreadExecutor();
    private final Map<String, Drawable> iconCache = new HashMap<>();
    private final Set<String> iconPending = new HashSet<>();
    private final List<AppEntry> profileVisible = new ArrayList<>();
    private JSONObject appRules = new JSONObject();
    private volatile List<AppEntry> installedApps;
    private ListView profileListView;
    private BaseAdapter profileAdapter;
    private EditText profileSearch;
    private CheckBox profileSysToggle;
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
    private String currentPropText = "";
    private JSONObject hmaConfig = new JSONObject();
    private JSONObject hmaPresets = new JSONObject();
    private boolean syncingHmaSwitch;
    private boolean syncingSwitches;
    /** Switch saves still on the executor; a status reload must not overwrite those flips meanwhile. */
    private int pendingSwitchSaves;
    private LinearLayout thermalTiles;

    private View statusDot;
    private TextView headline;
    private TextView statusText;
    private ProgressBar progress;
    private TextView modelSummary;
    private TextView rkpStatusSummary;
    private String pendingExportXml;
    private LinearLayout gameList;
    private LinearLayout thermalList;
    private LinearLayout touchList;
    private TextView touchHalSub;
    private TextView thermalStatusSub;
    private LinearLayout hmaList;
    private Switch hmaMasterSwitch;
    private Switch hmaDetailLogSwitch;
    private TextView hmaStatusSub;
    private TextView hmaPresetSummary;
    private TextView hmaTemplateSummary;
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
        switches.clear();
        pages.clear();
        profileVisible.clear();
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

        // 2. Thermal, with the one system switch kept from the old Features page
        LinearLayout thermalPage = page(root, "Thermal", null);
        LinearLayout sysToggles = card(thermalPage);
        Switch usbDebugSw = toggle(sysToggles, USB_DEBUG_TOGGLE[1], USB_DEBUG_TOGGLE[2]);
        switches.put(USB_DEBUG_TOGGLE[0], usbDebugSw);
        usbDebugSw.setOnCheckedChangeListener((btn, checked) -> {
            if (!syncingSwitches) {
                saveUsbDebugToggle(usbDebugSw, checked);
            }
        });
        buildThermalPage(thermalPage);

        // 8. Game touch (Xiaomi touchfeature, NotGameTurbo port)
        buildTouchPage(page(root, "Game touch", null));

        // 8. About
        buildIntegrityPage(page(root, "Integrity", null));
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

    /** Card header: small label, big value on the left; a detail line bottom-right. Returns {big, sub}. */
    private TextView[] statHeader(LinearLayout card, String label) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.BOTTOM);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text(label, 13.0f, cOnSurfaceVar, true));
        TextView big = text("–", 34.0f, cOnSurface, false);
        bold(big);
        col.addView(big);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        TextView sub = text("", 13.0f, cOnSurfaceVar, false);
        sub.setGravity(Gravity.END);
        sub.setPadding(0, 0, 0, dp(8));
        row.addView(sub);
        card.addView(row);
        return new TextView[] { big, sub };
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

    // --- Integrity: the controls of a Yasvara-patched framework (Yasvara.java, SPOOF_CATALOG.md) ---

    private TextView integritySvcSub, integrityKeyboxSub, integrityPatchSub, integrityRkpSub, integrityModeSub,
            integrityHideSub;
    private LinearLayout integrityApps;
    private static final String[] SPOOF_MODES = { "Default", "Full identity", "Model only" };

    private void buildIntegrityPage(LinearLayout page) {
        section(page, "Status");
        LinearLayout st = card(page);
        integritySvcSub = row(st, R.drawable.ic_tab_shield, "Integrity service", "Checking…", cOnSurface,
                v -> refreshIntegrity());
        integrityKeyboxSub = row(st, R.drawable.ic_key, "Keybox", "Checking…", cOnSurface, v -> keyboxActions());

        section(page, "Play Integrity");
        LinearLayout pi = card(page);
        secureToggle(pi, "Play Integrity fix", "Report the spoofed build to Play Services", Yasvara.PIF_ENABLED, 0);
        row(pi, R.drawable.ic_edit, "PIF config", "Paste or import pif.json", cOnSurface,
                v -> editSecure("PIF config", "pif.json", Yasvara.PIF_CONFIG, "", true, REQ_PICK_PIF_PROP));
        secureToggle(pi, "Keystore spoof", "Answer attestation with the keybox", Yasvara.TRICKY_ENABLED, 1);
        row(pi, R.drawable.ic_group, "Keystore apps", "Apps that get the spoofed attestation", cOnSurface,
                v -> editSecure("Keystore apps", "One package per line", Yasvara.TRICKY_TARGETS,
                        Yasvara.DEFAULT_TARGETS, true, 0));
        integrityPatchSub = row(pi, R.drawable.ic_restore, "Security patch", "", cOnSurface,
                v -> editSecure("Security patch", "2025-06-01", Yasvara.PATCH_OVERRIDE, "", false, 0));
        integrityRkpSub = row(pi, R.drawable.ic_cloud, "RKP manufacturer", "", cOnSurface,
                v -> editSecure("RKP manufacturer", "Google", Yasvara.RKP_MANUFACTURER, "", false, 0));
        integrityHideSub = row(pi, R.drawable.ic_tab_hide, "Hidden from Play Services", "", cOnSurface,
                v -> showHiddenApps());

        section(page, "Device spoof");
        LinearLayout ds = card(page);
        integrityModeSub = row(ds, R.drawable.ic_tab_device, "Spoof mode", "", cOnSurface, null);
        ((View) integrityModeSub.getParent().getParent()).setOnClickListener(v -> showGlass(new AlertDialog.Builder(this)
                .setTitle("Spoof mode")
                .setSingleChoiceItems(SPOOF_MODES, spoofMode(), (d, w) -> {
                    d.dismiss();
                    saveSecure(Yasvara.SPOOF_MODE, String.valueOf(w), false, "Spoof mode: " + SPOOF_MODES[w], null);
                })));
        secureToggle(ds, "Google Photos", "Unlimited backup as a Pixel XL", Yasvara.PHOTOS_SPOOF, 1);
        secureToggle(ds, "Snapchat", "Report a Pixel XL to Snapchat", Yasvara.SNAP_SPOOF, 1);

        section(page, "Per-app device");
        integrityApps = card(page);
        renderIntegrityApps();

        section(page, "Actions");
        LinearLayout act = card(page);
        row(act, R.drawable.ic_power, "Restart Google services", "Play Services, Play Store, GSF", cOnSurface,
                v -> integrityCall("Google services restarted", () -> Yasvara.restart(Yasvara.GOOGLE)));
        row(act, R.drawable.ic_delete, "Clear integrity cache", "Forget cached verdicts and tokens", cOnSurface,
                v -> integrityCall("Integrity cache cleared", Yasvara::purgeCache));
        refreshIntegrity();
    }

    private int spoofMode() {
        return Math.max(0, Math.min(2, Yasvara.getInt(getContentResolver(), Yasvara.SPOOF_MODE, 0)));
    }

    private void refreshIntegrity() {
        work(() -> {
            boolean up = Yasvara.service() != null;
            String kb;
            try {
                kb = up ? (TextUtils.isEmpty(Yasvara.keyboxInfo()) ? "None imported" : "Imported") : "Service not found";
            } catch (Throwable t) {
                kb = "Unreadable: " + t.getMessage();
            }
            String keybox = kb;
            mainHandler.post(() -> {
                if (integritySvcSub == null) return;
                integritySvcSub.setText(up ? "Running" : "Not found: needs the patched framework");
                integritySvcSub.setTextColor(up ? cOnSurfaceVar : cError);
                integrityKeyboxSub.setText(keybox + " · tap to import or clear");
                ContentResolver cr = getContentResolver();
                integrityPatchSub.setText(noneOr(Yasvara.getString(cr, Yasvara.PATCH_OVERRIDE, ""), "Device's own"));
                integrityRkpSub.setText(noneOr(Yasvara.getString(cr, Yasvara.RKP_MANUFACTURER, ""), "Device's own"));
                integrityModeSub.setText(SPOOF_MODES[spoofMode()]);
                boolean hiding = Yasvara.getInt(cr, Yasvara.PIF_ENABLED, 0) == 1
                        || Yasvara.getInt(cr, Yasvara.TRICKY_ENABLED, 1) == 1;
                integrityHideSub.setText(hiding ? "On: your apps are hidden from Google" : "Off: turn on integrity above");
                integrityHideSub.setTextColor(hiding ? cOnSurfaceVar : cError);
            });
        });
    }

    private static String noneOr(String v, String none) {
        return TextUtils.isEmpty(v) ? none : v;
    }

    private interface Op { void run() throws Exception; }

    /** A call to the integrity service off the main thread, then a toast and a status refresh. */
    private void integrityCall(String okMsg, Op op) {
        work(() -> {
            String msg = okMsg;
            try {
                op.run();
            } catch (Throwable t) {
                msg = "Failed: " + t.getMessage();
            }
            String m = msg;
            mainHandler.post(() -> { toast(m); refreshIntegrity(); });
        });
    }

    /** Writes one Settings.Secure key (empty = back to the framework's default), restarting Google if asked. */
    private void saveSecure(String key, String value, boolean restartGoogle, String okMsg, Runnable onFail) {
        work(() -> {
            String msg = okMsg;
            boolean ok = true;
            try {
                Yasvara.put(getContentResolver(), key, value.isEmpty() ? null : value);
                if (restartGoogle && Yasvara.service() != null) Yasvara.restart(Yasvara.GOOGLE);
            } catch (Throwable t) {
                ok = false;
                msg = "Not saved: " + t.getMessage();
            }
            String m = msg;
            boolean saved = ok;
            mainHandler.post(() -> {
                toast(m);
                if (!saved && onFail != null) onFail.run();
                refreshIntegrity();
            });
        });
    }

    /** A switch bound to an int Settings.Secure key; Play Services is restarted so the change applies now. */
    private void secureToggle(LinearLayout parent, String title, String sub, String key, int def) {
        Switch sw = toggle(parent, title, sub);
        sw.setChecked(Yasvara.getInt(getContentResolver(), key, def) == 1);
        final boolean[] quiet = { false };
        sw.setOnCheckedChangeListener((b, on) -> {
            if (quiet[0]) return;
            saveSecure(key, on ? "1" : "0", true, title + (on ? " on" : " off"),
                    () -> { quiet[0] = true; sw.setChecked(!on); quiet[0] = false; });
        });
    }

    private void editSecure(String title, String hint, String key, String def, boolean multiline, int importReq) {
        EditText et = field(hint, Yasvara.getString(getContentResolver(), key, def));
        if (multiline) {
            et.setSingleLine(false);
            et.setMinLines(4);
            et.setMaxLines(12);
            et.setGravity(Gravity.TOP);
            et.setTypeface(Typeface.MONOSPACE);
            et.setTextSize(13.0f);
        }
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(sheetTitle(title));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(20), 0, dp(20), dp(8));
        body.addView(et, lp);
        final Dialog[] dlg = new Dialog[1];
        if (importReq != 0) {
            Button imp = textButton("Import file", cPrimary, v -> { dlg[0].dismiss(); pickFile(importReq); });
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ilp.leftMargin = dp(12);
            body.addView(imp, ilp);
        }
        body.addView(sheetActionBar(false, null, () -> dlg[0].dismiss(), () -> {
            dlg[0].dismiss();
            saveSecure(key, et.getText().toString().trim(), true, title + " saved", null);
        }));
        dlg[0] = sheet(body);
    }

    private void keyboxActions() {
        showGlass(new AlertDialog.Builder(this)
                .setTitle("Keybox")
                .setItems(new String[] { "Import keybox.xml", "Clear keybox" }, (d, w) -> {
                    if (w == 0) pickFile(REQ_PICK_KEYBOX);
                    else confirm("Clear keybox?", "Attestation falls back to the phone's own key.", "Clear",
                            () -> integrityCall("Keybox cleared", Yasvara::clearKeybox));
                }));
    }

    /**
     * How the Yasvara framework hides apps: when Play Integrity fix or Keystore spoof is on, filterInstalledPackages
     * returns only system apps to a Play Services / Store / GSF caller, so Google can't enumerate your user apps.
     * It's automatic and covers every user-installed app (Yasvara has no per-app list), so this just shows what's
     * covered. Yasvara's own per-app manager lives in the separate org.yasvara.laras app, not in these files.
     */
    private void showHiddenApps() {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(sheetTitle("Hidden from Play Services"));
        TextView intro = text("With Play Integrity fix or Keystore spoof on, Play Services, Play Store and GSF "
                + "can't see any of your installed apps — the framework shows them only system apps. "
                + "It covers every user app automatically; there is no list to pick.", 14.0f, cOnSurfaceVar, false);
        intro.setPadding(dp(20), 0, dp(20), dp(12));
        body.addView(intro);
        boolean on = Yasvara.getInt(getContentResolver(), Yasvara.PIF_ENABLED, 0) == 1
                || Yasvara.getInt(getContentResolver(), Yasvara.TRICKY_ENABLED, 1) == 1;
        section(body, on ? "Covered now" : "Would be covered");
        LinearLayout list = card(body);
        row(list, R.drawable.ic_search, "Counting apps…", "", cOnSurfaceVar, null);
        final Dialog dlg = sheet(wrapScroll(body));
        work(() -> {
            List<AppEntry> apps = loadInstalledApps();
            List<AppEntry> user = new ArrayList<>();
            for (AppEntry e : apps) if (!e.system) user.add(e);
            PackageManager pm = getPackageManager();
            mainHandler.post(() -> {
                list.removeAllViews();
                groupLabel(list, user.size() + " user apps");
                for (AppEntry e : user) {
                    Drawable ic = null;
                    try { ic = pm.getApplicationInfo(e.packageName, 0).loadIcon(pm); } catch (Exception ignored) {}
                    row(list, ic, e.label, e.packageName, cOnSurface, null);
                }
            });
        });
    }

    private ScrollView wrapScroll(View content) {
        ScrollView sv = new ScrollView(this);
        sv.addView(content);
        return sv;
    }

    private void renderIntegrityApps() {
        ContentResolver cr = getContentResolver();
        JSONObject map = Yasvara.appMap(cr);
        renderAppList(integrityApps, Yasvara.mappedApps(cr), "Add app", "Show one app another device",
                pkg -> "As " + Yasvara.profileName(map.optString(pkg)), this::showDeviceEditor);
    }

    private void showDeviceEditor(String pkg, String appLabel, Drawable appIcon) {
        String cur = Yasvara.appMap(getContentResolver()).optString(pkg, "");
        final String[] sel = { cur.isEmpty() ? Yasvara.PROFILE_IDS[0] : cur };
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        section(body, "Device");
        TextView sub = row(body, R.drawable.ic_tab_device, "Report as", Yasvara.profileName(sel[0]), cOnSurface, null);
        ((View) sub.getParent().getParent()).setOnClickListener(
                v -> choose("Report as", Yasvara.PROFILE_IDS, Yasvara.PROFILE_NAMES, sel, sub));
        appSheet(pkg, appLabel, appIcon, !cur.isEmpty(), body,
                () -> assignDevice(pkg, null), () -> assignDevice(pkg, sel[0]));
    }

    /** The framework reads the map when the app starts, so the app is restarted to pick it up now. */
    private void assignDevice(String pkg, String profileId) {
        work(() -> {
            String msg = profileId == null ? "Removed" : "Reports as " + Yasvara.profileName(profileId);
            try {
                Yasvara.assign(getContentResolver(), pkg, profileId);
                if (Yasvara.service() != null) Yasvara.restart(pkg);
            } catch (Throwable t) {
                msg = "Not saved: " + t.getMessage();
            }
            String m = msg;
            mainHandler.post(() -> { toast(m); renderIntegrityApps(); });
        });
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

    private static String thermalProfileLabel(String p) {
        int i = Arrays.asList(ThermalConfig.PROFILE_IDS).indexOf(p);
        return i >= 0 ? ThermalConfig.PROFILE_LABELS[i]
                : "Fixed sconfig " + ThermalConfig.sconfigLabel(Integer.parseInt(p.substring("sconfig:".length())));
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

    private void switchRow(LinearLayout parent, String[] def) {
        Switch sw = toggle(parent, def[1], def[2]);
        switches.put(def[0], sw);
        sw.setOnCheckedChangeListener((b, on) -> {
            if (!syncingSwitches) persistSwitches();
        });
    }

    /** Saves every switch to pif.prop right away (no GMS restart), so a flip survives reloads and restarts. */
    private void persistSwitches() {
        currentPropText = applySwitchesToProp(currentPropText);
        final String text = currentPropText;
        pendingSwitchSaves++;
        work(() -> {
            final PifServiceClient.OpResult res = PifServiceClient.setPifConfig(text);
            mainHandler.post(() -> {
                pendingSwitchSaves--;
                if (!res.ok) {
                    toast(res.message);
                    refreshStatus(); // show what is really stored
                } else if (pendingSwitchSaves == 0) {
                    // no Save button: the last flip of a burst restarts GMS / Play Store so the change applies
                    work(PifServiceClient::restartTargets);
                }
            });
        });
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

    private Drawable withAlphaDrawable(Drawable d, float a) {
        Drawable m = d.getConstantState().newDrawable().mutate();
        m.setAlpha(Math.round(a * 255));
        return m;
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

    private void setHeadline(int dotColor, String title) {
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(dotColor);
        statusDot.setBackground(dot);
        headline.setText(title);
    }

    private void bindHeadline(PifServiceClient.Status st) {
        boolean keyboxPaused = "false".equalsIgnoreCase(parsePropLines(currentPropText).get("spoofKeybox"));
        if (!st.ok) {
            setHeadline(cError, "Service offline");
        } else if (!st.hasKeybox) {
            setHeadline(cTertiary, "Device integrity");
        } else if (keyboxPaused) {
            setHeadline(cTertiary, "Keybox paused");
        } else if (!st.hasEc) {
            setHeadline(cTertiary, "Keybox incomplete");
        } else if (st.keyboxDesc != null && st.keyboxDesc.contains("Software Keybox")) {
            setHeadline(cTertiary, "Software keybox");
        } else {
            setHeadline(cSuccess, "Strong ready");
        }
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

    private void applied(boolean ok, String message) {
        toast(message); // no "soft reboot now?" prompt: Soft reboot has its own row
    }

    private void softReboot() {
        work(() -> {
            final PifServiceClient.OpResult res = PifServiceClient.softReboot();
            mainHandler.post(() -> toast(res.message));
        });
    }

    private void confirm(String title, String message, String positiveLabel, Runnable onConfirm) {
        showGlass(new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(positiveLabel, (d, w) -> onConfirm.run())
                .setNegativeButton("Cancel", null));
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

    private static String modelLabel(String id) {
        int idx = Arrays.asList(PIXEL_MODEL_IDS).indexOf(id);
        return idx >= 0 ? PIXEL_MODEL_LABELS[idx] : (id == null ? "Not set" : id);
    }

    private void refreshAll() {
        syncSwitchesFromProp(""); // only USB debugging is left: it reads the live prop
    }

    private void refreshStatus() {
        work(() -> {
            final PifServiceClient.Status st = PifServiceClient.getStatus();
            final String bundled = loadBundledPifProp();
            final PifServiceClient.OpResult hmaRes = PifServiceClient.getHmaConfigResult();
            mainHandler.post(() -> bindStatusUi(st, bundled, hmaRes));
        });
    }

    private void bindStatusUi(PifServiceClient.Status st, String fallbackProp,
            PifServiceClient.OpResult hmaRes) {
        currentPropText = (st.ok && !st.propText.isEmpty()) ? st.propText : fallbackProp;
        syncSwitchesFromProp(currentPropText);
    }

    /** Home shows the keybox in one line; the full root warning lives in Integrity > Check revocation. */
    private static String shortKeybox(String desc) {
        int warn = desc.indexOf(" · ⚠");
        return warn > 0 ? desc.substring(0, warn) + " ⚠" : desc;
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

    private void syncSwitchesFromProp(String propText) {
        if (pendingSwitchSaves > 0) {
            return; // the user's newer flips are still being written
        }
        syncingSwitches = true;
        try {
            Map<String, String> props = parsePropLines(propText);
            for (Map.Entry<String, Switch> e : switches.entrySet()) {
                String val = props.get(e.getKey());
                if (KEY_USB_DEBUG.equals(e.getKey())) {
                    String live = getSystemProp(KEY_USB_DEBUG, "");
                    if (!TextUtils.isEmpty(live)) {
                        val = live;
                    } else if (TextUtils.isEmpty(val)) {
                        val = readAdbEnabledProp();
                    }
                }
                e.getValue().setChecked("true".equalsIgnoreCase(val) || "1".equals(val));
            }
        } finally {
            syncingSwitches = false;
        }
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

    private String applySwitchesToProp(String propText) {
        Map<String, String> props = parsePropLines(propText);
        for (Map.Entry<String, Switch> e : switches.entrySet()) {
            boolean checked = e.getValue().isChecked();
            if (KEY_USB_DEBUG.equals(e.getKey())) {
                props.put(e.getKey(), checked ? "1" : "0");
            } else {
                props.put(e.getKey(), checked ? "true" : "false");
            }
        }
        return serializePropMap(props);
    }

    private static String serializePropMap(Map<String, String> map) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : map.entrySet()) {
            sb.append(e.getKey()).append('=').append(e.getValue()).append('\n');
        }
        return sb.toString();
    }

    private static Map<String, String> parsePropLines(String text) {
        Map<String, String> out = new LinkedHashMap<>();
        if (text != null) {
            for (String raw : text.split("\\r?\\n")) {
                int c = raw.indexOf('#');
                String line = (c >= 0 ? raw.substring(0, c) : raw).trim();
                int eq = line.indexOf('=');
                if (eq > 0) {
                    out.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
                }
            }
        }
        return out;
    }

    private static JSONObject parseJsonSafe(String raw) {
        try {
            return (raw != null && !raw.trim().isEmpty()) ? new JSONObject(raw) : new JSONObject();
        } catch (Throwable t) {
            return new JSONObject();
        }
    }

    private void pickDeviceAndFetch() {
        toast("Fetching Pixel Canary device list...");
        work(() -> {
            try {
                final List<CanaryFetcher.DeviceInfo> devices = CanaryFetcher.fetchAvailableDevices();
                final String[] labels = new String[devices.size()];
                for (int i = 0; i < devices.size(); i++) {
                    labels[i] = devices.get(i).toString();
                }
                mainHandler.post(() -> showGlass(new AlertDialog.Builder(this)
                        .setTitle("Choose Canary device")
                        .setItems(labels, (d, which) -> fetchCanary(devices.get(which)))
                        .setNegativeButton("Cancel", null)));
            } catch (Throwable t) {
                mainHandler.post(() -> toast("Device fetch failed: " + t.getMessage()));
            }
        });
    }

    private void fetchCanary(final CanaryFetcher.DeviceInfo device) {
        toast("Fetching Canary fingerprint...");
        final String baseProps = applySwitchesToProp(currentPropText);
        work(() -> {
            try {
                String updated = CanaryFetcher.fetchCanaryProp(device, baseProps);
                final PifServiceClient.OpResult res = PifServiceClient.setPifConfig(updated);
                if (res.ok) {
                    PifServiceClient.restartTargets();
                }
                mainHandler.post(() -> {
                    applied(res.ok, res.ok ? "Updated pif.prop & restarted GMS" : res.message);
                    refreshStatus();
                });
            } catch (Throwable t) {
                mainHandler.post(() -> toast("Fetch failed: " + t.getMessage()));
            }
        });
    }

    private void showEditPifDialog() {
        final EditText editor = new EditText(this);
        editor.setTypeface(Typeface.MONOSPACE);
        editor.setTextSize(12.0f);
        String text = (currentPropText == null || currentPropText.isEmpty())
                ? loadBundledPifProp()
                : currentPropText;
        editor.setText(text);
        editor.setMinLines(10);
        int pad = dp(12);
        editor.setPadding(pad, pad, pad, pad);

        showGlass(new AlertDialog.Builder(this)
                .setTitle("Edit pif.prop")
                .setView(editor)
                .setPositiveButton("Save and restart",
                        (d, w) -> savePifAndRestart(editor.getText().toString(),
                                "Saved edited pif.prop & restarted GMS"))
                .setNegativeButton("Cancel", null));
    }

    private void resetPifToApkDefault() {
        work(() -> {
            final PifServiceClient.OpResult res = PifServiceClient.clearPifConfig();
            if (res.ok) {
                PifServiceClient.restartTargets();
            }
            mainHandler.post(() -> {
                applied(res.ok, res.message);
                refreshStatus();
            });
        });
    }

    private void pickFile(int requestCode) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, requestCode);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        final Uri uri = data.getData();
        if (requestCode == REQ_PICK_KEYBOX) {
            integrityCall("Keybox imported", () -> Yasvara.setKeybox(readUriText(uri)));
        } else if (requestCode == REQ_PICK_PIF_PROP) {
            work(() -> {
                try {
                    String text = readUriText(uri).trim();
                    mainHandler.post(() -> saveSecure(Yasvara.PIF_CONFIG, text, true, "PIF config imported", null));
                } catch (Throwable t) {
                    mainHandler.post(() -> toast("Import failed: " + t.getMessage()));
                }
            });
        } else if (requestCode == REQ_EXPORT_KEYBOX) {
            final String xmlToSave = pendingExportXml;
            pendingExportXml = null;
            if (TextUtils.isEmpty(xmlToSave)) {
                toast("Nothing to export");
                return;
            }
            work(() -> {
                try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                    if (os == null) {
                        throw new IllegalStateException("Unable to open destination file");
                    }
                    os.write(xmlToSave.getBytes(StandardCharsets.UTF_8));
                    os.flush();
                    mainHandler.post(() -> toast("Exported keybox.xml"));
                } catch (Throwable t) {
                    mainHandler.post(() -> toast("Export failed: " + t.getMessage()));
                }
            });
        }
    }

    private String readUriText(Uri uri) throws Exception {
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            if (is == null) {
                return "";
            }
            return readStreamText(is);
        }
    }

    private String loadBundledPifProp() {
        try (InputStream is = getAssets().open("pif.prop")) {
            return readStreamText(is);
        } catch (Throwable t) {
            return "";
        }
    }

    private static String readStreamText(InputStream is) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }

    private void clearKeybox() {
        work(() -> {
            final PifServiceClient.OpResult res = PifServiceClient.clearKeybox();
            if (res.ok) {
                PifServiceClient.restartTargets();
            }
            mainHandler.post(() -> {
                applied(res.ok, res.message);
                refreshStatus();
            });
        });
    }

    private void generateSoftwareKeybox() {
        toast("Generating EC + RSA keybox...");
        work(() -> {
            final PifServiceClient.OpResult res = PifServiceClient.generateSoftwareKeybox();
            if (res.ok) {
                PifServiceClient.restartTargets();
            }
            mainHandler.post(() -> {
                applied(res.ok, res.ok ? ("Generated keybox: " + res.message) : res.message);
                refreshStatus();
            });
        });
    }

    private void startExportKeybox() {
        work(() -> {
            final PifServiceClient.OpResult res = PifServiceClient.exportKeybox();
            mainHandler.post(() -> {
                if (!res.ok || TextUtils.isEmpty(res.message)) {
                    toast(res.message != null && !res.message.isEmpty()
                            ? res.message
                            : "No active keybox to export");
                    return;
                }
                pendingExportXml = res.message;
                Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("application/xml");
                intent.putExtra(Intent.EXTRA_TITLE, "keybox.xml");
                startActivityForResult(intent, REQ_EXPORT_KEYBOX);
            });
        });
    }

    private void inspectKeyboxAndCrl() {
        toast("Checking keybox & Google CRL...");
        work(() -> {
            final PifServiceClient.OpResult detRes = PifServiceClient.getKeyboxDetails();
            if (!detRes.ok) {
                mainHandler.post(() -> toast("Keybox details failed: " + detRes.message));
                return;
            }
            JSONObject details = parseJsonSafe(detRes.message);
            if (!details.optBoolean("hasKeybox", false)) {
                mainHandler.post(() -> showGlass(new AlertDialog.Builder(this)
                        .setTitle("Keybox inspector")
                        .setMessage(
                                "No active keybox is loaded.\n\nImport a Google-signed keybox.xml for Strong Integrity, or generate a software keybox for broken-TEE fallback.")
                        .setPositiveButton("OK", null)));
                return;
            }
            List<String> serials = new ArrayList<>();
            JSONArray sArr = details.optJSONArray("serials");
            if (sArr != null) {
                for (int i = 0; i < sArr.length(); i++) {
                    String s = sArr.optString(i, "");
                    if (!s.isEmpty())
                        serials.add(s);
                }
            }
            final AttestationCrlChecker.CheckResult crl = AttestationCrlChecker.checkSerials(serials);

            StringBuilder sb = new StringBuilder();
            sb.append("Summary: ").append(details.optString("summary", "?")).append("\n");
            sb.append("Root: ").append(details.optString("rootLabel", "?")).append("\n\n");
            appendKeyEntryReport(sb, "ECDSA", details.optJSONObject("ec"));
            appendKeyEntryReport(sb, "RSA", details.optJSONObject("rsa"));
            sb.append("Google Attestation CRL:\n");
            if (!crl.ok) {
                sb.append("  Could not reach Google CRL (").append(crl.error).append(")\n");
            } else {
                sb.append("  Verdict: ").append(crl.anyRevoked ? "REVOKED / SUSPENDED" : "UNREVOKED")
                        .append(" (checked against ").append(crl.totalCrlEntries).append(" CRL entries)\n");
                for (Map.Entry<String, String> e : crl.serialStatuses.entrySet()) {
                    sb.append("  · ").append(e.getKey()).append(" -> ").append(e.getValue()).append("\n");
                }
            }
            final String report = sb.toString().trim();
            mainHandler.post(() -> showGlass(new AlertDialog.Builder(this)
                    .setTitle("Keybox & CRL status")
                    .setMessage(report)
                    .setPositiveButton("OK", null)));
        });
    }

    private static void appendKeyEntryReport(StringBuilder sb, String label, JSONObject j) {
        if (j == null) {
            sb.append(label).append(": missing\n\n");
            return;
        }
        sb.append(label).append(" (").append(j.optInt("bits", 0)).append("-bit, ")
                .append(j.optInt("chainLength", 0)).append(" certs):\n");
        sb.append("  Key-cert match: ").append(j.optBoolean("keyMatchesCert") ? "OK" : "MISMATCH").append("\n");
        sb.append("  CA BasicConstraints: ").append(j.optBoolean("isCa") ? "Yes" : "No").append("\n");
        sb.append("  Expired: ").append(j.optBoolean("expired") ? "YES" : "No").append("\n");
        sb.append("  Leaf subject: ").append(j.optString("subject", "")).append("\n\n");
    }

    private void refreshRkpSummary() {
        work(() -> {
            final PifServiceClient.OpResult res = PifServiceClient.getRkpStatus();
            mainHandler.post(() -> {
                if (rkpStatusSummary == null)
                    return;
                if (!res.ok) {
                    rkpStatusSummary.setText("Flash updated services.jar to inspect RKP");
                    return;
                }
                JSONObject rkp = parseJsonSafe(res.message);
                if (!rkp.optBoolean("available", false)) {
                    rkpStatusSummary.setText("RKP unavailable: " + rkp.optString("error", ""));
                    return;
                }
                JSONArray insts = rkp.optJSONArray("instances");
                StringBuilder sum = new StringBuilder();
                if (insts != null) {
                    for (int i = 0; i < insts.length(); i++) {
                        JSONObject inst = insts.optJSONObject(i);
                        if (inst == null || inst.optBoolean("disabled", false))
                            continue;
                        String name = inst.optString("name", "");
                        if ("avf".equals(name))
                            continue;
                        if (sum.length() > 0)
                            sum.append(" · ");
                        sum.append(name).append(" v").append(inst.optString("hwVersion", "?"));
                        if (inst.optBoolean("certified", false)) {
                            sum.append(" (").append(inst.optLong("daysLeft", 0)).append("d)");
                        }
                    }
                }
                rkpStatusSummary.setText(sum.length() > 0 ? sum.toString() : "RKP active");
            });
        });
    }

    private void showRkpInspector(final boolean refreshProvision) {
        toast(refreshProvision ? "Provisioning / refreshing RKP chains..." : "Inspecting RKP status...");
        work(() -> {
            final PifServiceClient.OpResult res = refreshProvision
                    ? PifServiceClient.provisionRkp()
                    : PifServiceClient.getRkpStatus();
            if (!res.ok) {
                mainHandler.post(() -> toast("RKP query failed: " + res.message));
                return;
            }
            JSONObject rkp = parseJsonSafe(res.message);
            List<String> allSerials = new ArrayList<>();
            JSONArray insts = rkp.optJSONArray("instances");
            if (insts != null) {
                for (int i = 0; i < insts.length(); i++) {
                    JSONObject inst = insts.optJSONObject(i);
                    JSONArray sArr = inst != null ? inst.optJSONArray("serials") : null;
                    if (sArr != null) {
                        for (int j = 0; j < sArr.length(); j++) {
                            String s = sArr.optString(j, "");
                            if (!s.isEmpty() && !allSerials.contains(s)) {
                                allSerials.add(s);
                            }
                        }
                    }
                }
            }
            AttestationCrlChecker.CheckResult crl = allSerials.isEmpty()
                    ? null
                    : AttestationCrlChecker.checkSerials(allSerials);

            StringBuilder sb = new StringBuilder();
            sb.append("RKPD enabled: ").append(rkp.optString("rkpdEnabled", "unknown")).append("\n");
            sb.append("Host: ").append(rkp.optString("hostname", "")).append("\n");
            String vendorSt = rkp.optString("vendorRkpStatus", "");
            if (!vendorSt.isEmpty()) {
                sb.append("Vendor RKP status: ").append(vendorSt)
                        .append(" · Widevine RKP: ").append(rkp.optString("widevineRkpStatus", "")).append("\n");
            }
            String attModel = rkp.optString("attestModel", "");
            if (!attModel.isEmpty()) {
                sb.append("Attestation props: ").append(rkp.optString("attestBrand", ""))
                        .append(" / ").append(attModel)
                        .append(" (").append(rkp.optString("attestDevice", "")).append(")\n");
            }
            sb.append("\n");

            if (insts != null) {
                for (int i = 0; i < insts.length(); i++) {
                    JSONObject inst = insts.optJSONObject(i);
                    if (inst == null)
                        continue;
                    sb.append("[").append(inst.optString("name", "?")).append("]\n");
                    if (inst.optBoolean("disabled", false)) {
                        sb.append("  Disabled by device\n\n");
                        continue;
                    }
                    sb.append("  HAL: RKP v").append(inst.optString("hwVersion", "?"))
                            .append(" · ").append(inst.optString("rpcAuthorName", ""))
                            .append("\n");
                    String uid = inst.optString("uniqueId", "");
                    if (!uid.isEmpty()) {
                        sb.append("  ID: ").append(uid).append("\n");
                    }
                    if (inst.optBoolean("certified", false)) {
                        sb.append("  Chain: ").append(inst.optInt("chainLength", 0))
                                .append(" certs · ").append(inst.optString("rootLabel", "")).append("\n");
                        sb.append("  Valid: ").append(inst.optString("validFrom", ""))
                                .append(" to ").append(inst.optString("validUntil", ""))
                                .append(" (").append(inst.optLong("daysLeft", 0)).append("d left)\n");
                        String hint = inst.optString("rkpApprovalHint", "");
                        if (!hint.isEmpty()) {
                            sb.append("  RKP tag: ").append(hint).append("\n");
                        }
                    } else {
                        String err = inst.optString("certifyError", "");
                        sb.append("  Cert chain: ").append(err.isEmpty() ? "Not provisioned" : err).append("\n");
                    }
                    sb.append("\n");
                }
            }

            if (crl != null) {
                sb.append("Google CRL (RKP chains):\n");
                if (!crl.ok) {
                    sb.append("  Unavailable (").append(crl.error).append(")\n");
                } else {
                    sb.append("  Verdict: ").append(crl.anyRevoked ? "REVOKED / SUSPENDED" : "UNREVOKED")
                            .append(" (").append(allSerials.size()).append(" certs checked)\n");
                }
            }

            final String report = sb.toString().trim();
            mainHandler.post(() -> {
                refreshRkpSummary();
                showGlass(new AlertDialog.Builder(this)
                        .setTitle(refreshProvision ? "RKP provisioned" : "RKP status")
                        .setMessage(report)
                        .setPositiveButton("OK", null)
                        .setNeutralButton("Copy report", (d, w) -> copyTextToClipboard("RKP Status", report)));
            });
        });
    }

    private void pickRkpCsrInstance() {
        final String[] options = { "default (TEE KeyMint)", "strongbox (StrongBox)" };
        final String[] names = { "default", "strongbox" };
        showGlass(new AlertDialog.Builder(this)
                .setTitle("Generate RKP CSR")
                .setItems(options, (d, which) -> generateRkpCsr(names[which]))
                .setNegativeButton("Cancel", null));
    }

    private void generateRkpCsr(final String instance) {
        toast("Generating RKP CSR for " + instance + "...");
        work(() -> {
            final PifServiceClient.OpResult res = PifServiceClient.getRkpCsr(instance, "");
            if (!res.ok) {
                mainHandler.post(() -> toast("CSR failed: " + res.message));
                return;
            }
            JSONObject obj = parseJsonSafe(res.message);
            if (!obj.optBoolean("ok", false)) {
                mainHandler.post(() -> toast("CSR error: " + obj.optString("error", "unknown")));
                return;
            }
            final String csrB64 = obj.optString("csrBase64", "");
            int sizeBytes = obj.optInt("sizeBytes", 0);
            String sha = obj.optString("sha256", "");
            String preview = csrB64.length() > 160 ? (csrB64.substring(0, 160) + "…") : csrB64;
            final String msg = "Instance: " + instance
                    + "\nCBOR size: " + sizeBytes + " bytes"
                    + "\nSHA-256: " + sha
                    + "\n\nBase64 preview:\n" + preview;
            mainHandler.post(() -> showGlass(new AlertDialog.Builder(this)
                    .setTitle("RKP CSR generated")
                    .setMessage(msg)
                    .setPositiveButton("Copy CSR", (d, w) -> copyTextToClipboard("RKP CSR (" + instance + ")", csrB64))
                    .setNegativeButton("Close", null)));
        });
    }

    private void copyTextToClipboard(String label, String value) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText(label, value));
                toast("Copied to clipboard");
            }
        } catch (Throwable t) {
            toast("Copy failed: " + t.getMessage());
        }
    }

    private void triggerUiOptimize() {
        toast("Starting UI/system dexopt in background...");
        work(() -> {
            final PifServiceClient.OpResult res = PifServiceClient.optimizeUi();
            mainHandler.post(() -> toast(res.message));
        });
    }

    private void pickPixelModel() {
        showGlass(new AlertDialog.Builder(this)
                .setTitle("PixelProps model")
                .setItems(PIXEL_MODEL_LABELS, (d, which) -> {
                    Map<String, String> props = parsePropLines(applySwitchesToProp(currentPropText));
                    props.put("pixelPropsModel", PIXEL_MODEL_IDS[which]);
                    savePifAndRestart(serializePropMap(props),
                            "PixelProps model set to " + PIXEL_MODEL_IDS[which]);
                })
                .setNegativeButton("Cancel", null));
    }

    // -------------------------------------------------------------------------
    // Shared Searchable App Picker (used by Games tab & HMA Hide Apps tab)
    // -------------------------------------------------------------------------

    private void openSingleAppPicker(String title, Set<String> excludedPkgs,
            boolean includeSystemByDefault, Consumer<AppEntry> onPicked) {
        openAppPickerInternal(title, excludedPkgs, Collections.emptySet(),
                includeSystemByDefault, false, onPicked, null);
    }

    private void openMultiAppPicker(String title, Set<String> initialSelected,
            boolean includeSystemByDefault, Consumer<Set<String>> onSaved) {
        openAppPickerInternal(title, Collections.emptySet(), initialSelected,
                includeSystemByDefault, true, null, onSaved);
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
    // Device Profile & Games Tabs (both edit one per-app rule map, each owns its
    // keys)
    // -------------------------------------------------------------------------

    private void buildProfilesPage(FrameLayout root) {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        root.addView(page);
        pages.add(page);
        pageHeader(page, "Device Profile", null);

        LinearLayout masterCard = card(page);
        switchRow(masterCard, PROFILE_TOGGLE);

        profileSearch = field("Search apps or packages", "");
        Drawable searchIcon = getDrawable(R.drawable.ic_search).mutate();
        searchIcon.setTint(cOnSurfaceVar);
        profileSearch.setCompoundDrawablesRelativeWithIntrinsicBounds(searchIcon, null, null, null);
        profileSearch.setCompoundDrawablePadding(dp(12));
        profileSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                refilterProfiles();
            }
        });
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = dp(16);
        page.addView(profileSearch, sLp);

        profileSysToggle = new CheckBox(this);
        profileSysToggle.setText("Show system apps");
        profileSysToggle.setTextColor(cOnSurfaceVar);
        profileSysToggle.setTextSize(13.0f);
        profileSysToggle.setButtonTintList(ColorStateList.valueOf(cPrimary));
        profileSysToggle.setOnCheckedChangeListener((btn, checked) -> refilterProfiles());
        page.addView(profileSysToggle);

        profileAdapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return profileVisible.size();
            }

            @Override
            public Object getItem(int position) {
                return profileVisible.get(position);
            }

            @Override
            public long getItemId(int position) {
                return position;
            }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                return appListRow(convertView, profileVisible.get(position));
            }
        };
        profileListView = new ListView(this);
        profileListView.setDivider(null);
        profileListView.setClipToPadding(false);
        profileListView.setSelector(new ColorDrawable(Color.TRANSPARENT));
        profileListView.setAdapter(profileAdapter);
        profileListView.setOnItemClickListener((parent, view, position, id) -> {
            AppEntry e = profileVisible.get(position);
            showProfileEditor(e.packageName, e.label);
        });
        TextView empty = text("Loading apps…", 14.0f, cOnSurfaceVar, false);
        empty.setGravity(Gravity.CENTER_HORIZONTAL);
        empty.setPadding(0, dp(32), 0, 0);
        page.addView(empty, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f));
        page.addView(profileListView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f));
        profileListView.setEmptyView(empty);
    }

    // Recycled row: views are built once per visible slot, only text/icon are
    // rebound.
    private View appListRow(View convertView, AppEntry e) {
        LinearLayout row = (LinearLayout) convertView;
        if (row == null) {
            row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(68));
            row.setPadding(dp(20), dp(10), dp(20), dp(10));
            row.setBackground(ripple());
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(40), dp(40));
            iconLp.rightMargin = dp(16);
            row.addView(new ImageView(this), iconLp);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            for (int i = 0; i < 2; i++) {
                TextView tv = text("", i == 0 ? 16.0f : 13.0f, cOnSurface, false);
                tv.setSingleLine(true);
                tv.setEllipsize(TextUtils.TruncateAt.END);
                col.addView(tv);
            }
            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        }
        LinearLayout col = (LinearLayout) row.getChildAt(1);
        ((TextView) col.getChildAt(0)).setText(e.label);
        String summary = profileSummary(appRules.optJSONObject(e.packageName));
        TextView sub = (TextView) col.getChildAt(1);
        sub.setText(summary != null ? summary : e.packageName);
        sub.setTextColor(summary != null ? cPrimary : cOnSurfaceVar);
        bindIcon((ImageView) row.getChildAt(0), e.packageName);
        return row;
    }

    // Icons load off the UI thread on first sight and are cached, so scrolling
    // never blocks.
    private void bindIcon(ImageView iv, String pkg) {
        iv.setTag(pkg);
        Drawable cached = iconCache.get(pkg);
        iv.setImageDrawable(cached);
        if (cached != null || !iconPending.add(pkg)) {
            return;
        }
        final PackageManager pm = getPackageManager();
        iconExecutor.execute(() -> {
            Drawable d;
            try {
                d = pm.getApplicationIcon(pkg);
            } catch (PackageManager.NameNotFoundException ex) {
                d = pm.getDefaultActivityIcon();
            }
            final Drawable icon = d;
            mainHandler.post(() -> {
                iconCache.put(pkg, icon);
                iconPending.remove(pkg);
                for (int i = 0; i < profileListView.getChildCount(); i++) {
                    View iconView = ((ViewGroup) profileListView.getChildAt(i)).getChildAt(0);
                    if (pkg.equals(iconView.getTag())) {
                        ((ImageView) iconView).setImageDrawable(icon);
                    }
                }
            });
        });
    }

    private List<AppEntry> loadInstalledApps() {
        PackageManager pm = getPackageManager();
        String self = getPackageName();
        List<AppEntry> out = new ArrayList<>();
        for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
            if (ai == null || ai.packageName == null || self.equals(ai.packageName)) {
                continue;
            }
            out.add(new AppEntry(ai.packageName, ai.loadLabel(pm).toString(), null,
                    (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0));
        }
        out.sort((a, b) -> a.label.compareToIgnoreCase(b.label));
        return out;
    }

    private void loadGameApps() {
        work(() -> {
            final JSONObject map = parseJsonSafe(PifServiceClient.getAppSpoofs());
            // shortcut: installed-app list is cached per launch; apps installed meanwhile
            // show after reopening.
            final List<AppEntry> apps = installedApps != null ? installedApps : loadInstalledApps();
            final List<String> pkgs = new ArrayList<>();
            map.keys().forEachRemaining(pkg -> {
                if (gameSummary(map.optJSONObject(pkg)) != null) {
                    pkgs.add(pkg);
                }
            });
            Collections.sort(pkgs);

            PackageManager pm = getPackageManager();
            final String[] labels = new String[pkgs.size()];
            final Drawable[] icons = new Drawable[pkgs.size()];
            for (int i = 0; i < pkgs.size(); i++) {
                String pkg = pkgs.get(i);
                try {
                    ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                    labels[i] = ai.loadLabel(pm).toString();
                    icons[i] = ai.loadIcon(pm);
                } catch (PackageManager.NameNotFoundException e) {
                    labels[i] = pkg + " (not installed)";
                    icons[i] = pm.getDefaultActivityIcon();
                }
            }
            mainHandler.post(() -> {
                appRules = map;
                installedApps = apps;
                renderGameList(pkgs, labels, icons);
                refilterProfiles();
            });
        });
    }

    private boolean hasProfile(String pkg) {
        return profileSummary(appRules.optJSONObject(pkg)) != null;
    }

    private void refilterProfiles() {
        List<AppEntry> apps = installedApps;
        if (apps == null) {
            return;
        }
        String q = profileSearch.getText().toString().trim().toLowerCase();
        boolean showSys = profileSysToggle.isChecked();
        profileVisible.clear();
        for (AppEntry e : apps) {
            if (!showSys && e.system && !hasProfile(e.packageName)) {
                continue;
            }
            if (q.isEmpty() || e.label.toLowerCase().contains(q)
                    || e.packageName.toLowerCase().contains(q)) {
                profileVisible.add(e);
            }
        }
        // Stable sort: configured apps first, label order kept within each group.
        profileVisible.sort(Comparator.comparing((AppEntry e) -> !hasProfile(e.packageName)));
        ((TextView) profileListView.getEmptyView()).setText("No apps match");
        profileAdapter.notifyDataSetChanged();
    }

    private void renderGameList(List<String> pkgs, String[] labels, Drawable[] icons) {
        gameList.removeAllViews();
        row(gameList, R.drawable.ic_add, "Add app", "Search your installed apps", cPrimary,
                v -> openSingleAppPicker("Add app", new LinkedHashSet<>(pkgs), false,
                        picked -> showGameEditor(picked.packageName, picked.label, picked.icon)));
        if (pkgs.isEmpty()) {
            TextView empty = text(
                    "Added apps get their own GPU and CPU presets. "
                            + "They restart with the new identity when you save.",
                    13.0f, cOnSurfaceVar, false);
            empty.setPadding(dp(20), dp(4), dp(20), dp(20));
            gameList.addView(empty);
            return;
        }
        for (int i = 0; i < pkgs.size(); i++) {
            final String pkg = pkgs.get(i);
            final String label = labels[i];
            final Drawable icon = icons[i];
            row(gameList, icon, label, gameSummary(appRules.optJSONObject(pkg)), cOnSurface,
                    v -> showGameEditor(pkg, label, icon));
        }
    }

    private static String profileName(String id) {
        int idx = Arrays.asList(GAME_PROFILE_IDS).indexOf(id);
        return idx >= 0 ? GAME_PROFILE_LABELS[idx] : id;
    }

    /** Device Profile page summary, or null when the rule sets none of its keys. */
    private static String profileSummary(JSONObject rule) {
        if (rule == null) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        String profile = rule.optString("profile");
        if (!profile.isEmpty()) {
            parts.add(profileName(profile));
        }
        JSONObject props = rule.optJSONObject("props");
        if (props != null && props.length() > 0) {
            parts.add("Custom identity");
        }
        if (rule.optBoolean("tensor")) {
            parts.add("Tensor");
        }
        return parts.isEmpty() ? null : String.join(" · ", parts);
    }

    /** Games page summary, or null when the rule sets no GPU/CPU preset. */
    private static String gameSummary(JSONObject rule) {
        if (rule == null) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        for (String key : GAME_KEYS) {
            String val = rule.optString(key);
            if (!val.isEmpty()) {
                parts.add(val);
            }
        }
        return parts.isEmpty() ? null : String.join(" · ", parts);
    }

    private void showProfileEditor(String pkg, String appLabel) {
        JSONObject existing = appRules.optJSONObject(pkg);
        JSONObject existingProps = existing != null ? existing.optJSONObject("props") : null;
        final String[] profile = { existing != null ? existing.optString("profile", "") : "" };

        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        Drawable icon = iconCache.get(pkg);
        addAppHeader(inner, icon != null ? icon : getPackageManager().getDefaultActivityIcon(), appLabel, pkg);

        section(inner, "Identity");
        final TextView profSub = row(inner, R.drawable.ic_tab_device, "Device profile",
                profileName(profile[0]), cOnSurface, null);
        ((View) profSub.getParent().getParent()).setOnClickListener(
                v -> choose("Device profile", GAME_PROFILE_IDS, GAME_PROFILE_LABELS, profile, profSub));
        final Switch tensorSw = toggle(inner, "Tensor features",
                "Unlock Tensor-only Google features in this app");
        tensorSw.setChecked(existing != null && existing.optBoolean("tensor", false));

        section(inner, "Custom identity (optional)");
        final String[] keys = { "MODEL", "BRAND", "MANUFACTURER", "DEVICE" };
        final EditText[] edits = new EditText[keys.length];
        for (int i = 0; i < keys.length; i++) {
            edits[i] = field(keys[i], existingProps != null ? existingProps.optString(keys[i], "") : "");
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = dp(20);
            lp.rightMargin = dp(20);
            lp.bottomMargin = dp(8);
            inner.addView(edits[i], lp);
        }

        ruleSheet(inner, pkg, appLabel, PROFILE_KEYS, profileSummary(existing) != null, () -> {
            Map<String, Object> upd = new HashMap<>();
            Map<String, String> custom = new LinkedHashMap<>();
            for (int i = 0; i < keys.length; i++) {
                String val = edits[i].getText().toString().trim();
                if (!val.isEmpty()) {
                    custom.put(keys[i], val);
                }
            }
            if (!profile[0].isEmpty())
                upd.put("profile", profile[0]);
            if (!custom.isEmpty())
                upd.put("props", new JSONObject(custom));
            if (tensorSw.isChecked())
                upd.put("tensor", true);
            return upd;
        });
    }

    private void showGameEditor(String pkg, String appLabel, Drawable appIcon) {
        JSONObject existing = appRules.optJSONObject(pkg);
        final String[] gpu = { existing != null ? existing.optString("gpu", "") : "" };
        final String[] cpu = { existing != null ? existing.optString("cpu", "") : "" };

        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        addAppHeader(inner, appIcon, appLabel, pkg);
        section(inner, "Performance presets");

        final TextView gpuSub = row(inner, R.drawable.ic_bolt, "GPU preset",
                noneIfEmpty(gpu[0]), cOnSurface, null);
        ((View) gpuSub.getParent().getParent()).setOnClickListener(
                v -> choose("GPU preset", GPU_PRESET_IDS, gpu, gpuSub));
        final TextView cpuSub = row(inner, R.drawable.ic_tab_tune, "CPU preset",
                noneIfEmpty(cpu[0]), cOnSurface, null);
        ((View) cpuSub.getParent().getParent()).setOnClickListener(
                v -> choose("CPU preset", CPU_PRESET_IDS, cpu, cpuSub));

        ruleSheet(inner, pkg, appLabel, GAME_KEYS, gameSummary(existing) != null, () -> {
            Map<String, Object> upd = new HashMap<>();
            if (!gpu[0].isEmpty())
                upd.put("gpu", gpu[0]);
            if (!cpu[0].isEmpty())
                upd.put("cpu", cpu[0]);
            return upd;
        });
    }

    private void ruleSheet(LinearLayout inner, String pkg, String appLabel, String[] ownKeys,
            boolean showRemove, Supplier<Map<String, Object>> collect) {
        ScrollView sv = new ScrollView(this);
        sv.addView(inner);
        final Dialog[] dlgRef = new Dialog[1];
        LinearLayout actions = sheetActionBar(showRemove, () -> {
            dlgRef[0].dismiss();
            saveRule(pkg, ownKeys, Collections.emptyMap(), "Removed " + appLabel);
        }, () -> dlgRef[0].dismiss(), () -> {
            dlgRef[0].dismiss();
            saveRule(pkg, ownKeys, collect.get(), null);
        });
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        wrap.addView(actions);
        dlgRef[0] = sheet(wrap);
    }

    // Replaces only ownKeys in pkg's rule so the other page's settings survive.
    private void saveRule(String pkg, String[] ownKeys, Map<String, Object> updates, String okMessage) {
        final String snapshot = appRules.toString();
        work(() -> {
            try {
                JSONObject all = new JSONObject(snapshot);
                JSONObject item = all.optJSONObject(pkg);
                if (item == null) {
                    item = new JSONObject();
                }
                for (String k : ownKeys) {
                    item.remove(k);
                }
                for (Map.Entry<String, Object> e : updates.entrySet()) {
                    item.put(e.getKey(), e.getValue());
                }
                if (item.length() == 0) {
                    all.remove(pkg);
                } else {
                    all.put(pkg, item);
                }
                final PifServiceClient.OpResult res = PifServiceClient.setAppSpoofs(all.toString(), pkg);
                mainHandler.post(() -> {
                    applied(res.ok, (res.ok && okMessage != null) ? okMessage : res.message);
                    loadGameApps();
                });
            } catch (Throwable t) {
                mainHandler.post(() -> toast("Save failed: " + t.getMessage()));
            }
        });
    }

    // -------------------------------------------------------------------------
    // Hide Apps Tab (Rootless HMA-OSS Integration)
    // -------------------------------------------------------------------------

    private void loadHmaState() {
        work(() -> {
            final PifServiceClient.OpResult cfgRes = PifServiceClient.getHmaConfigResult();
            final JSONObject cfg = cfgRes.ok ? parseJsonSafe(cfgRes.message) : new JSONObject();
            final JSONObject presets = cfgRes.ok ? parseJsonSafe(PifServiceClient.getHmaPresets()) : new JSONObject();
            JSONObject scope = cfg.optJSONObject("scope");
            final List<String> targets = new ArrayList<>();
            if (scope != null) {
                scope.keys().forEachRemaining(targets::add);
                Collections.sort(targets);
            }
            PackageManager pm = getPackageManager();
            final String[] labels = new String[targets.size()];
            final Drawable[] icons = new Drawable[targets.size()];
            for (int i = 0; i < targets.size(); i++) {
                String pkg = targets.get(i);
                try {
                    ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                    labels[i] = ai.loadLabel(pm).toString();
                    icons[i] = ai.loadIcon(pm);
                } catch (PackageManager.NameNotFoundException e) {
                    labels[i] = pkg + " (not installed)";
                    icons[i] = pm.getDefaultActivityIcon();
                }
            }
            mainHandler.post(() -> renderHmaState(cfgRes, cfg, presets, targets, labels, icons));
        });
    }

    private void renderHmaState(PifServiceClient.OpResult cfgRes, JSONObject cfg, JSONObject presets,
            List<String> targets, String[] labels, Drawable[] icons) {
        hmaConfig = cfg;
        hmaPresets = presets;

        if (cfgRes.ok) {
            boolean enabled = cfg.optBoolean("enabled", false);
            hmaStatusSub.setTextColor(enabled ? cPrimary : cOnSurfaceVar);
            hmaStatusSub.setText(enabled
                    ? ("Active inside system_server · " + targets.size() + " target app"
                            + (targets.size() == 1 ? "" : "s"))
                    : "Ready in system_server · Switch on below to filter");
        } else {
            hmaStatusSub.setTextColor(cError);
            hmaStatusSub.setText("Old services.jar detected (" + cfgRes.message
                    + "). Flash pif-rootless-CPH2793IN.zip onto /system to activate Hide Apps.");
        }

        syncingHmaSwitch = true;
        hmaMasterSwitch.setEnabled(cfgRes.ok);
        hmaMasterSwitch.setChecked(cfgRes.ok && cfg.optBoolean("enabled", false));
        hmaDetailLogSwitch.setEnabled(cfgRes.ok);
        hmaDetailLogSwitch.setChecked(cfgRes.ok && cfg.optBoolean("detailLog", false));
        syncingHmaSwitch = false;

        int totalDetected = 0;
        for (String[] m : HMA_PRESET_META) {
            JSONArray arr = presets.optJSONArray(m[0]);
            if (arr != null) {
                totalDetected += arr.length();
            }
        }
        hmaPresetSummary.setText(totalDetected > 0
                ? (totalDetected + " detected apps across " + HMA_PRESET_META.length + " presets")
                : "Inspect auto-detected detectors, root & Xposed apps");

        JSONObject tpls = cfg.optJSONObject("templates");
        int tplCount = tpls != null ? tpls.length() : 0;
        hmaTemplateSummary.setText(tplCount > 0
                ? (tplCount + " saved template" + (tplCount == 1 ? "" : "s"))
                : "Create reusable app groups");

        hmaList.removeAllViews();
        row(hmaList, R.drawable.ic_add, "Add target app",
                "Choose an app to hide others from", cPrimary, v -> {
                    Set<String> excluded = new LinkedHashSet<>(targets);
                    openSingleAppPicker("Protect target app", excluded, false,
                            picked -> showHmaRuleEditor(picked.packageName, picked.label, picked.icon));
                });

        if (targets.isEmpty()) {
            TextView empty = text(
                    "Add banking, DRM, or detector apps here to hide other installed apps and "
                            + "installer info from them cleanly inside system_server — no root or Zygisk needed.",
                    13.0f, cOnSurfaceVar, false);
            empty.setPadding(dp(20), dp(4), dp(20), dp(20));
            hmaList.addView(empty);
            return;
        }

        JSONObject scope = cfg.optJSONObject("scope");
        for (int i = 0; i < targets.size(); i++) {
            final String pkg = targets.get(i);
            final String label = labels[i];
            final Drawable icon = icons[i];
            JSONObject rule = scope != null ? scope.optJSONObject(pkg) : null;
            row(hmaList, icon, label, hmaRuleSummary(rule), cOnSurface,
                    v -> showHmaRuleEditor(pkg, label, icon));
        }
    }

    private static String hmaRuleSummary(JSONObject rule) {
        if (rule == null) {
            return "Inactive";
        }
        List<String> parts = new ArrayList<>();
        boolean wl = rule.optBoolean("useWhitelist", false);
        parts.add(wl ? "Whitelist" : "Blacklist");
        JSONArray presets = rule.optJSONArray("applyPresets");
        if (presets != null && presets.length() > 0) {
            parts.add(presets.length() + " preset" + (presets.length() == 1 ? "" : "s"));
        }
        JSONArray tpls = rule.optJSONArray("applyTemplates");
        if (tpls != null && tpls.length() > 0) {
            parts.add(tpls.length() + " template" + (tpls.length() == 1 ? "" : "s"));
        }
        JSONArray extra = rule.optJSONArray("extraAppList");
        if (extra != null && extra.length() > 0) {
            parts.add(extra.length() + (wl ? " allowed" : " extra hidden"));
        }
        if (rule.optBoolean("hideInstallationSource", false)) {
            parts.add("Hide source");
        }
        return String.join(" · ", parts);
    }

    private void updateHmaTopBool(String key, boolean value, String okMsg) {
        work(() -> {
            try {
                hmaConfig.put(key, value);
                final PifServiceClient.OpResult res = PifServiceClient.setHmaConfig(hmaConfig.toString(), "");
                mainHandler.post(() -> {
                    toast(res.ok ? okMsg : res.message);
                    if (!res.ok) {
                        loadHmaState();
                    }
                    refreshStatus();
                });
            } catch (Throwable t) {
                mainHandler.post(() -> toast("Failed: " + t.getMessage()));
            }
        });
    }

    private void saveHmaConfigAsync(String stopPkg, String okMessage) {
        final String payload = hmaConfig.toString();
        work(() -> {
            final PifServiceClient.OpResult res = PifServiceClient.setHmaConfig(payload, stopPkg);
            mainHandler.post(() -> {
                if (res.ok) {
                    toast(okMessage);
                } else {
                    toast(res.message);
                }
                loadHmaState();
                refreshStatus();
            });
        });
    }

    private void showHmaRuleEditor(String pkg, String appLabel, Drawable appIcon) {
        JSONObject scope = hmaConfig.optJSONObject("scope");
        if (scope == null) {
            scope = new JSONObject();
        }
        JSONObject existing = scope.optJSONObject(pkg);
        boolean isNew = (existing == null);

        boolean useWhitelist = existing != null && existing.optBoolean("useWhitelist", false);
        boolean hideManager = existing == null || existing.optBoolean("hideManager", true);
        boolean excludeSys = existing == null || existing.optBoolean("excludeSystemApps", true);
        boolean hideSource = existing != null && existing.optBoolean("hideInstallationSource", false);
        boolean hideSysSource = existing != null && existing.optBoolean("hideSystemInstallationSource", false);
        boolean exclSelfSource = existing == null || existing.optBoolean("excludeTargetInstallationSource", true);

        Set<String> selectedPresets = jsonArrayToSet(existing != null ? existing.optJSONArray("applyPresets") : null);
        if (isNew) {
            selectedPresets.add("detector_apps");
            selectedPresets.add("root_apps");
            selectedPresets.add("xposed");
            selectedPresets.add("sus_apps");
        }
        Set<String> selectedTemplates = jsonArrayToSet(
                existing != null ? existing.optJSONArray("applyTemplates") : null);
        final Set<String> extraApps = jsonArrayToSet(existing != null ? existing.optJSONArray("extraAppList") : null);
        final Set<String> oppositeApps = jsonArrayToSet(
                existing != null ? existing.optJSONArray("extraOppositeAppList") : null);

        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(this);
        sv.addView(inner);

        addAppHeader(inner, appIcon, appLabel, pkg);
        section(inner, "Filter mode");

        final Switch wlSw = toggle(inner, "Whitelist mode",
                "Off: hide matched presets/apps · On: hide ALL except allowed");
        wlSw.setChecked(useWhitelist);
        final Switch hideMgrSw = toggle(inner, "Hide ニシュチャイTools",
                "Prevent this app from detecting this manager");
        hideMgrSw.setChecked(hideManager);
        final Switch exclSysSw = toggle(inner, "Exclude system apps",
                "Keep system packages visible in Whitelist mode");
        exclSysSw.setChecked(excludeSys);
        final Switch hideSrcSw = toggle(inner, "Hide install source",
                "Spoof null installer package & install source info");
        hideSrcSw.setChecked(hideSource);
        final Switch hideSysSrcSw = toggle(inner, "Hide system install source",
                "Also hide Play Store / system installer names");
        hideSysSrcSw.setChecked(hideSysSource);
        final Switch exclSelfSrcSw = toggle(inner, "Keep own install source",
                "Do not strip installer info when app queries itself");
        exclSelfSrcSw.setChecked(exclSelfSource);

        section(inner, "Built-in presets (HMA-OSS)");
        final Map<String, CheckBox> presetChecks = new LinkedHashMap<>();
        for (String[] meta : HMA_PRESET_META) {
            JSONArray detected = hmaPresets.optJSONArray(meta[0]);
            int cnt = detected != null ? detected.length() : 0;
            String label = meta[1] + " (" + cnt + ")";
            CheckBox cb = checkRow(inner, label, meta[2], selectedPresets.contains(meta[0]));
            presetChecks.put(meta[0], cb);
        }

        JSONObject templatesObj = hmaConfig.optJSONObject("templates");
        final Map<String, CheckBox> templateChecks = new LinkedHashMap<>();
        if (templatesObj != null && templatesObj.length() > 0) {
            section(inner, "Templates");
            Iterator<String> it = templatesObj.keys();
            while (it.hasNext()) {
                String tName = it.next();
                JSONObject tpl = templatesObj.optJSONObject(tName);
                JSONArray apps = tpl != null ? tpl.optJSONArray("appList") : null;
                int cnt = apps != null ? apps.length() : 0;
                CheckBox cb = checkRow(inner, tName, cnt + " app" + (cnt == 1 ? "" : "s"),
                        selectedTemplates.contains(tName));
                templateChecks.put(tName, cb);
            }
        }

        section(inner, "Custom app lists");
        final TextView extraSub = row(inner, R.drawable.ic_tab_hide,
                "Extra hidden / allowed apps",
                extraApps.size() + " selected", cOnSurface, null);
        ((View) extraSub.getParent().getParent()).setOnClickListener(
                v -> openMultiAppPicker("Extra apps (" + (wlSw.isChecked() ? "Allowed" : "Hidden") + ")",
                        extraApps, false, picked -> {
                            extraApps.clear();
                            extraApps.addAll(picked);
                            extraSub.setText(extraApps.size() + " selected");
                        }));

        final TextView oppSub = row(inner, R.drawable.ic_restore,
                "Exceptions (opposite list)",
                oppositeApps.size() + " overrides", cOnSurface, null);
        ((View) oppSub.getParent().getParent()).setOnClickListener(v -> openMultiAppPicker("Exceptions (opposite list)",
                oppositeApps, false, picked -> {
                    oppositeApps.clear();
                    oppositeApps.addAll(picked);
                    oppSub.setText(oppositeApps.size() + " overrides");
                }));

        final Dialog[] dlgRef = new Dialog[1];
        LinearLayout actions = sheetActionBar(!isNew, () -> {
            dlgRef[0].dismiss();
            JSONObject sc = hmaConfig.optJSONObject("scope");
            if (sc != null) {
                sc.remove(pkg);
            }
            saveHmaConfigAsync(pkg, "Removed HMA rule for " + appLabel);
        }, () -> dlgRef[0].dismiss(), () -> {
            dlgRef[0].dismiss();
            try {
                if (!hmaConfig.has("enabled")) {
                    hmaConfig.put("enabled", true);
                } else if (!hmaConfig.optBoolean("enabled", false)) {
                    hmaConfig.put("enabled", true);
                }
                JSONObject sc = hmaConfig.optJSONObject("scope");
                if (sc == null) {
                    sc = new JSONObject();
                    hmaConfig.put("scope", sc);
                }
                JSONObject rule = new JSONObject();
                rule.put("useWhitelist", wlSw.isChecked());
                rule.put("hideManager", hideMgrSw.isChecked());
                rule.put("excludeSystemApps", exclSysSw.isChecked());
                rule.put("hideInstallationSource", hideSrcSw.isChecked());
                rule.put("hideSystemInstallationSource", hideSysSrcSw.isChecked());
                rule.put("excludeTargetInstallationSource", exclSelfSrcSw.isChecked());

                JSONArray pArr = new JSONArray();
                for (Map.Entry<String, CheckBox> e : presetChecks.entrySet()) {
                    if (e.getValue().isChecked()) {
                        pArr.put(e.getKey());
                    }
                }
                rule.put("applyPresets", pArr);

                JSONArray tArr = new JSONArray();
                for (Map.Entry<String, CheckBox> e : templateChecks.entrySet()) {
                    if (e.getValue().isChecked()) {
                        tArr.put(e.getKey());
                    }
                }
                rule.put("applyTemplates", tArr);
                rule.put("extraAppList", new JSONArray(extraApps));
                rule.put("extraOppositeAppList", new JSONArray(oppositeApps));
                sc.put(pkg, rule);
                saveHmaConfigAsync(pkg, "Saved HMA rule & restarted " + appLabel);
            } catch (Throwable t) {
                toast("Save failed: " + t.getMessage());
            }
        });

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        wrap.addView(actions);
        dlgRef[0] = sheet(wrap);
    }

    private void showPresetInspector() {
        work(() -> {
            final JSONObject refreshed = parseJsonSafe(PifServiceClient.getHmaPresets());
            mainHandler.post(() -> {
                hmaPresets = refreshed;
                LinearLayout inner = new LinearLayout(this);
                inner.setOrientation(LinearLayout.VERTICAL);
                ScrollView sv = new ScrollView(this);
                sv.addView(inner);
                inner.addView(sheetTitle("Detected HMA-OSS presets"));

                for (String[] meta : HMA_PRESET_META) {
                    JSONArray arr = refreshed.optJSONArray(meta[0]);
                    int count = arr != null ? arr.length() : 0;
                    StringBuilder sb = new StringBuilder();
                    if (arr != null && arr.length() > 0) {
                        for (int i = 0; i < arr.length(); i++) {
                            if (i > 0)
                                sb.append('\n');
                            sb.append(arr.optString(i));
                        }
                    }
                    final String details = sb.length() > 0
                            ? sb.toString()
                            : "No matching packages installed right now.";
                    row(inner, R.drawable.ic_tab_shield, meta[1] + " (" + count + ")",
                            meta[2], cOnSurface, v -> showGlass(new AlertDialog.Builder(this)
                                    .setTitle(meta[1])
                                    .setMessage(details)
                                    .setPositiveButton("Close", null)));
                }
                final Dialog dlg = sheet(sv);
                inner.setPadding(0, 0, 0, dp(16));
                sv.setOnLongClickListener(v -> {
                    dlg.dismiss();
                    return true;
                });
            });
        });
    }

    private void showTemplateManager() {
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.addView(sheetTitle("Hide list templates"));

        final Dialog[] dlgRef = new Dialog[1];
        row(inner, R.drawable.ic_add, "New template",
                "Group multiple apps once and reuse across target apps", cPrimary, v -> {
                    dlgRef[0].dismiss();
                    showEditTemplateDialog(null, Collections.emptySet());
                });

        JSONObject templates = hmaConfig.optJSONObject("templates");
        if (templates == null || templates.length() == 0) {
            TextView note = text("No templates yet. Tap \"New template\" to create one.",
                    13.0f, cOnSurfaceVar, false);
            note.setPadding(dp(20), dp(4), dp(20), dp(20));
            inner.addView(note);
        } else {
            Iterator<String> it = templates.keys();
            while (it.hasNext()) {
                final String name = it.next();
                JSONObject tpl = templates.optJSONObject(name);
                final Set<String> apps = jsonArrayToSet(tpl != null ? tpl.optJSONArray("appList") : null);
                row(inner, R.drawable.ic_tab_tune, name,
                        apps.size() + " app" + (apps.size() == 1 ? "" : "s"),
                        cOnSurface, v -> {
                            dlgRef[0].dismiss();
                            showEditTemplateDialog(name, apps);
                        });
            }
        }
        dlgRef[0] = sheet(inner);
    }

    private void showEditTemplateDialog(String existingName, Set<String> initialApps) {
        final EditText nameEdit = field("Template name", existingName != null ? existingName : "");
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.addView(sheetTitle(existingName != null ? "Edit template" : "New template"));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(20);
        lp.rightMargin = dp(20);
        lp.bottomMargin = dp(8);
        inner.addView(nameEdit, lp);

        final Set<String> picked = new LinkedHashSet<>(initialApps);
        final TextView countSub = row(inner, R.drawable.ic_tab_hide, "Apps in template",
                picked.size() + " selected", cOnSurface, null);
        ((View) countSub.getParent().getParent())
                .setOnClickListener(v -> openMultiAppPicker("Select template apps", picked, false, sel -> {
                    picked.clear();
                    picked.addAll(sel);
                    countSub.setText(picked.size() + " selected");
                }));

        final Dialog[] dlgRef = new Dialog[1];
        LinearLayout actions = sheetActionBar(existingName != null, () -> {
            dlgRef[0].dismiss();
            JSONObject tpls = hmaConfig.optJSONObject("templates");
            if (tpls != null) {
                tpls.remove(existingName);
            }
            saveHmaConfigAsync("", "Deleted template " + existingName);
        }, () -> dlgRef[0].dismiss(), () -> {
            String newName = nameEdit.getText().toString().trim();
            if (newName.isEmpty()) {
                toast("Enter a template name");
                return;
            }
            dlgRef[0].dismiss();
            try {
                JSONObject tpls = hmaConfig.optJSONObject("templates");
                if (tpls == null) {
                    tpls = new JSONObject();
                    hmaConfig.put("templates", tpls);
                }
                if (existingName != null && !existingName.equals(newName)) {
                    tpls.remove(existingName);
                }
                JSONObject item = new JSONObject();
                item.put("appList", new JSONArray(picked));
                tpls.put(newName, item);
                saveHmaConfigAsync("", "Saved template " + newName);
            } catch (Throwable t) {
                toast("Save failed: " + t.getMessage());
            }
        });
        inner.addView(actions);
        dlgRef[0] = sheet(inner);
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

    private CheckBox checkRow(LinearLayout parent, String title, String subtitle, boolean checked) {
        LinearLayout container = new LinearLayout(this);
        container.setGravity(Gravity.CENTER_VERTICAL);
        container.setMinimumHeight(dp(60));
        container.setPadding(dp(20), dp(10), dp(20), dp(10));
        container.setBackground(ripple());

        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.addView(text(title, 15.0f, cOnSurface, false));
        txt.addView(text(subtitle, 12.0f, cOnSurfaceVar, false));
        container.addView(txt, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));

        CheckBox cb = new CheckBox(this);
        cb.setChecked(checked);
        cb.setButtonTintList(ColorStateList.valueOf(cPrimary));
        container.addView(cb);
        container.setOnClickListener(v -> cb.toggle());
        parent.addView(container);
        return cb;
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

    private static Set<String> jsonArrayToSet(JSONArray arr) {
        Set<String> out = new LinkedHashSet<>();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                String v = arr.optString(i, "").trim();
                if (!v.isEmpty()) {
                    out.add(v);
                }
            }
        }
        return out;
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

    private Button textButton(String title, int color, View.OnClickListener listener) {
        return button(title, BTN_TEXT, color, listener);
    }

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

    private void savePifAndRestart(final String propText, final String okMessage) {
        work(() -> {
            final PifServiceClient.OpResult res = PifServiceClient.setPifConfig(propText);
            if (res.ok) {
                PifServiceClient.restartTargets();
            }
            mainHandler.post(() -> {
                applied(res.ok, res.ok ? okMessage : res.message);
                refreshStatus();
            });
        });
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
