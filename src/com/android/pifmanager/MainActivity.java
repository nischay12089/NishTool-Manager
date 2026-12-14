package com.android.pifmanager;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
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
    private static final int TAB_W = 80;
    private static final int REQ_PICK_KEYBOX = 1001;
    private static final int REQ_PICK_PIF_PROP = 1002;
    private static final int REQ_EXPORT_KEYBOX = 1003;

    private static final int TAB_HOME = 0;
    private static final int TAB_INTEGRITY = 2;
    private static final int TAB_FEATURES = 3;
    private static final int TAB_PROFILES = 4;
    private static final int TAB_GAMES = 5;

    private static final String[] TAB_LABELS = {
            "Home", "Fingerprint", "Integrity", "Features", "Profiles", "Games", "Hide Apps", "Thermal", "Touch", "About"
    };
    private static final int[] TAB_ICONS = {
            R.drawable.ic_tab_home,
            R.drawable.ic_tab_device,
            R.drawable.ic_tab_shield,
            R.drawable.ic_tab_tune,
            R.drawable.ic_group,
            R.drawable.ic_tab_games,
            R.drawable.ic_tab_hide,
            R.drawable.ic_bolt,
            R.drawable.ic_touch,
            R.drawable.ic_tab_info
    };

    private static final String[][] INTEGRITY_TOGGLES = {
            { "spoofBuild", "Build fingerprint", "Report the Pixel build to Play Services" },
            { "spoofProps", "System properties", "Hide ROM properties from DroidGuard" },
            { "spoofProvider", "Keystore provider", "Intercept attestation in AndroidKeyStore" },
            { "spoofKeybox", "Keybox attestation", "Sign attestation with the active keybox" },
            { "spoofBrokenTee", "Broken-TEE fallback", "Use software keypair + keybox cert if hardware TEE fails" },
            { "forceSoftwareTee", "Force software TEE", "Always bypass hardware TEE/StrongBox for attestation keys" },
            { "spoofSignature", "Release signature", "Present the AOSP release signature" },
            { "spoofVendingBuild", "Play Store build", "Apply the fingerprint to Play Store" },
            { "spoofVendingSdk", "Play Store legacy SDK", "Report SDK 32 for the legacy verdict" }
    };

    private static final String[][] APP_TOGGLES = {
            { "spoofPixelProps", "Pixel features", "Pixel model properties for Google apps" },
            { "spoofPhotos", "Google Photos", "Pixel XL profile for original-quality backup" },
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
            KEY_USB_DEBUG, "USB debugging", "Toggle persist.sys.nischaydebug (1/0) live without reboot"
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

    private int currentTab = TAB_HOME;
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
    private TextView thermalProfileSub;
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
    private View statusScrim;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        startService(new Intent(this, GameService.class)); // in case it is not running since boot
        loadPalette();
        getWindow().setDecorFitsSystemWindows(false);

        final FrameLayout root = new FrameLayout(this);

        // 0. Home
        LinearLayout homePage = page(root, getString(R.string.app_name), "Play Integrity & Rootless Privacy");
        LinearLayout statusCard = card(homePage);
        statusCard.setShowDividers(LinearLayout.SHOW_DIVIDER_NONE);
        statusCard.setPadding(dp(20), dp(20), dp(20), dp(8));
        LinearLayout headlineRow = new LinearLayout(this);
        headlineRow.setGravity(Gravity.CENTER_VERTICAL);
        statusDot = new View(this);
        headlineRow.addView(statusDot, new LinearLayout.LayoutParams(dp(10), dp(10)));
        headline = text("", 22.0f, cOnSurface, false);
        headline.setPadding(dp(12), 0, 0, 0);
        headlineRow.addView(headline);
        statusCard.addView(headlineRow);

        statusText = text("", 14.0f, cOnSurfaceVar, false);
        statusText.setPadding(0, dp(12), 0, 0);
        statusText.setLineSpacing(dp(4), 1.0f);
        statusCard.addView(statusText);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        progress.setIndeterminateTintList(ColorStateList.valueOf(cPrimary));
        progress.setVisibility(View.INVISIBLE);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(4));
        pLp.topMargin = dp(12);
        statusCard.addView(progress, pLp);
        setHeadline(cOutline, "Connecting…");

        section(homePage, "Quick actions");
        LinearLayout quickCard = card(homePage);
        row(quickCard, R.drawable.ic_cloud, "Fetch latest Pixel Canary",
                "Newest beta fingerprint, picked automatically", cOnSurface, v -> fetchCanary(null));
        row(quickCard, R.drawable.ic_key, "Import keybox.xml",
                "Required for Strong integrity", cOnSurface, v -> pickFile(REQ_PICK_KEYBOX));
        row(quickCard, R.drawable.ic_power, "Soft reboot",
                "Restart Android without a full reboot", cOnSurface, v -> softReboot());

        // 1. Fingerprint
        LinearLayout fpPage = page(root, "Fingerprint", null);
        section(fpPage, "Pixel Canary");
        LinearLayout canaryCard = card(fpPage);
        row(canaryCard, R.drawable.ic_cloud, "Fetch latest Pixel Canary",
                "Newest beta fingerprint, picked automatically", cOnSurface, v -> fetchCanary(null));
        row(canaryCard, R.drawable.ic_tab_device, "Choose Canary device",
                "Pick the Pixel model to imitate", cOnSurface, v -> pickDeviceAndFetch());

        section(fpPage, "pif.prop");
        LinearLayout pifCard = card(fpPage);
        row(pifCard, R.drawable.ic_edit, "Edit pif.prop",
                "Change values by hand", cOnSurface, v -> showEditPifDialog());
        row(pifCard, R.drawable.ic_upload, "Import pif.prop",
                "Load a file from storage", cOnSurface, v -> pickFile(REQ_PICK_PIF_PROP));
        row(pifCard, R.drawable.ic_restore, "Reset to default",
                "Restore the pif.prop bundled with this app", cError, v -> confirm(
                        "Reset pif.prop?",
                        "Your custom fingerprint and toggles are replaced by the built-in default.",
                        "Reset", this::resetPifToApkDefault));

        // 2. Integrity
        LinearLayout integrityPage = page(root, "Integrity", null);
        section(integrityPage, "Keybox");
        LinearLayout kbCard = card(integrityPage);
        row(kbCard, R.drawable.ic_key, "Import keybox.xml",
                "Load a hardware or RKP keybox for Strong integrity", cOnSurface, v -> pickFile(REQ_PICK_KEYBOX));
        row(kbCard, R.drawable.ic_bolt, "Generate software keybox",
                "Create a fresh EC + RSA keybox for broken-TEE attestation", cOnSurface,
                v -> confirm(
                        "Generate software keybox?",
                        "Creates a fresh 3-tier EC (P-256) + RSA (2048-bit) keybox inside system_server and replaces the current keybox.\n\n"
                                + "Self-signed software keyboxes fix broken-TEE attestation chains locally; Google Play Strong Integrity still requires a Google-signed keybox.",
                        "Generate", this::generateSoftwareKeybox));
        row(kbCard, R.drawable.ic_tab_shield, "Inspect & check revocation (CRL)",
                "Validate keybox certs against Google's live CRL", cOnSurface, v -> inspectKeyboxAndCrl());
        row(kbCard, R.drawable.ic_upload, "Export keybox.xml",
                "Save active keybox.xml to storage", cOnSurface, v -> startExportKeybox());
        row(kbCard, R.drawable.ic_delete, "Remove keybox",
                "Fall back to Device integrity", cError, v -> confirm(
                        "Remove keybox?",
                        "You will need the keybox.xml file again to restore Strong integrity.",
                        "Remove", this::clearKeybox));

        section(integrityPage, "Remote Key Provisioning (RKP)");
        LinearLayout rkpCard = card(integrityPage);
        rkpStatusSummary = row(rkpCard, R.drawable.ic_cloud, "RKP status & cert chains",
                "Inspect TEE & StrongBox RKP hardware and certificates", cOnSurface, v -> showRkpInspector(false));
        row(rkpCard, R.drawable.ic_restore, "Provision / refresh RKP keys",
                "Request live Google RKP cert chains via rkpd", cOnSurface, v -> showRkpInspector(true));
        row(rkpCard, R.drawable.ic_edit, "Generate RKP CSR",
                "Generate Base64 CBOR CSR from TEE or StrongBox", cOnSurface, v -> pickRkpCsrInstance());
        if (RkpTa.installed()) {
            row(rkpCard, R.drawable.ic_key, "Hardware CSR (rkp_ta, root)",
                    "Ask the KeyMint TA directly for a CSR over a fresh P-256 key", cOnSurface, v -> generateRkpTaCsr());
        }

        section(integrityPage, "Play Integrity");
        LinearLayout piCard = card(integrityPage);
        for (String[] t : INTEGRITY_TOGGLES) {
            switchRow(piCard, t);
        }

        // 3. Features
        LinearLayout featPage = page(root, "Features", null);
        section(featPage, "Pixel spoofing");
        LinearLayout pxCard = card(featPage);
        modelSummary = row(pxCard, R.drawable.ic_tab_device, "PixelProps model", "",
                cOnSurface, v -> pickPixelModel());
        for (String[] t : APP_TOGGLES) {
            switchRow(pxCard, t);
        }

        section(featPage, "System");
        LinearLayout sysCard = card(featPage);
        row(sysCard, R.drawable.ic_bolt, "Optimize and compile apps",
                "Runs dexopt in the background to fix UI lag", cOnSurface, v -> triggerUiOptimize());
        row(sysCard, R.drawable.ic_power, "Soft reboot",
                "Restart Android without a full reboot", cOnSurface, v -> softReboot());
        Switch usbDebugSw = toggle(sysCard, USB_DEBUG_TOGGLE[1], USB_DEBUG_TOGGLE[2]);
        switches.put(USB_DEBUG_TOGGLE[0], usbDebugSw);
        usbDebugSw.setOnCheckedChangeListener((btn, checked) -> {
            if (!syncingSwitches) {
                saveUsbDebugToggle(usbDebugSw, checked);
            }
        });
        switchRow(sysCard, DEBUG_TOGGLE);

        // 4. Device Profile: fixed header + recycled ListView of every installed app
        buildProfilesPage(root);

        // 5. Games
        LinearLayout gamesPage = page(root, "Games", "GPU and CPU presets per app");
        LinearLayout gmMasterCard = card(gamesPage);
        switchRow(gmMasterCard, GAME_TOGGLE);
        section(gamesPage, "Apps");
        gameList = card(gamesPage);

        // 6. Hide Apps (Rootless HMA-OSS)
        LinearLayout hmaPage = page(root, "Hide Apps", "Rootless HMA-OSS · Built into system_server");
        section(hmaPage, "Engine");
        LinearLayout hmaEngineCard = card(hmaPage);
        hmaStatusSub = row(hmaEngineCard, R.drawable.ic_tab_hide, "Service status",
                "Checking system_server hook…", cOnSurface, v -> loadHmaState());
        hmaMasterSwitch = toggle(hmaEngineCard, "Enable Hide My Applist",
                "Filter app visibility & install sources with no Zygisk/LSPosed");
        hmaMasterSwitch.setOnCheckedChangeListener((btn, checked) -> {
            if (!syncingHmaSwitch) {
                updateHmaTopBool("enabled", checked,
                        checked ? "Hide My Applist enabled" : "Hide My Applist disabled");
            }
        });
        hmaDetailLogSwitch = toggle(hmaEngineCard, "Detailed HMA logs",
                "Log filtered package lookups under logcat tag PIF-HMA");
        hmaDetailLogSwitch.setOnCheckedChangeListener((btn, checked) -> {
            if (!syncingHmaSwitch) {
                updateHmaTopBool("detailLog", checked,
                        checked ? "HMA detail logs enabled" : "HMA detail logs disabled");
            }
        });
        hmaPresetSummary = row(hmaEngineCard, R.drawable.ic_tab_shield, "App presets (HMA-OSS)",
                "Inspect auto-detected detectors, root & Xposed apps",
                cOnSurface, v -> showPresetInspector());
        hmaTemplateSummary = row(hmaEngineCard, R.drawable.ic_tab_tune, "Hide list templates",
                "Create reusable app groups", cOnSurface, v -> showTemplateManager());

        section(hmaPage, "Protected target apps");
        hmaList = card(hmaPage);

        // 7. Thermal (Nish-thermalizer profiles, scene.json pins, NotGameTurbo touch)
        buildThermalPage(page(root, "Thermal", "Thermal profile and per-app scenes"));

        // 8. Game touch (Xiaomi touchfeature, NotGameTurbo port)
        buildTouchPage(page(root, "Game touch", "Touch tuning while a game is in front"));

        // 8. About
        buildAbout(page(root, "About", null));

        // Floating glass bottom bar
        bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[] { cBg, cBg, cBg, withAlpha(cBg, 0.0f) }));


        navScroll = new HorizontalScrollView(this);
        navScroll.setBackgroundColor(cSurface);
        navScroll.setClipToOutline(true);
        navScroll.setHorizontalScrollBarEnabled(false);
        navScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        navScroll.setHorizontalFadingEdgeEnabled(true);
        navScroll.setFadingEdgeLength(dp(24));

        FrameLayout navTrack = new FrameLayout(this);
        navScroll.addView(navTrack, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

        navPill = new View(this);
        navPill.setBackground(rounded(cPrimaryContainer, 16));
        FrameLayout.LayoutParams pillLp = new FrameLayout.LayoutParams(dp(64), dp(32), Gravity.TOP);
        pillLp.topMargin = dp(12);
        navTrack.addView(navPill, pillLp);

        LinearLayout navRow = new LinearLayout(this);
        navRow.setPadding(dp(NAV_PAD), 0, dp(NAV_PAD), 0);
        navTrack.addView(navRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

        for (int i = 0; i < TAB_LABELS.length; i++) {
            final int tabIdx = i;
            LinearLayout tabItem = new LinearLayout(this);
            tabItem.setOrientation(LinearLayout.VERTICAL);
            tabItem.setGravity(Gravity.CENTER);
            tabItem.setSoundEffectsEnabled(false);
            tabItem.setOnClickListener(v -> selectTab(tabIdx));

            tabIcons[i] = new ImageView(this);
            tabIcons[i].setImageResource(TAB_ICONS[i]);
            tabItem.addView(tabIcons[i], new LinearLayout.LayoutParams(dp(24), dp(24)));

            tabLabels[i] = text(TAB_LABELS[i], 12.0f, cOnSurfaceVar, true);
            tabLabels[i].setPadding(0, dp(4), 0, 0);
            tabLabels[i].setGravity(Gravity.CENTER_HORIZONTAL);
            tabItem.addView(tabLabels[i]);

            navRow.addView(tabItem, new LinearLayout.LayoutParams(
                    dp(TAB_W), ViewGroup.LayoutParams.MATCH_PARENT));
        }

        bottom.addView(navScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(76)));
        // solid strip behind the status bar so scrolled content never runs under the clock
        statusScrim = new View(this);
        statusScrim.setBackgroundColor(cBg);
        root.addView(statusScrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, Gravity.TOP));
        root.addView(bottom, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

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
        selectTab(TAB_HOME);
        refreshAll();
    }

    private LinearLayout page(FrameLayout parent, String title, String subtitle) {
        ScrollView sv = new ScrollView(this);
        sv.setClipToPadding(false);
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
        TextView titleView = text(title, 34.0f, cOnSurface, false);
        titleView.setTypeface(Typeface.create(Typeface.SERIF, 600, false));
        titleView.setPadding(dp(20), dp(36), dp(20), subtitle == null ? dp(12) : 0);
        content.addView(titleView);
        if (subtitle != null) {
            TextView subView = text(subtitle, 14.0f, cOnSurfaceVar, false);
            subView.setPadding(dp(20), dp(6), dp(20), dp(12));
            content.addView(subView);
        }
    }

    private void padPages() {
        if (insets == null) {
            return;
        }
        statusScrim.getLayoutParams().height = insets.top;
        statusScrim.requestLayout();
        bottom.setPadding(insets.left, dp(32), insets.right, 0);
        // flat bar reaches the screen edge; its items sit above the gesture inset
        navScroll.setPadding(0, 0, 0, insets.bottom);
        navScroll.getLayoutParams().height = dp(80) + insets.bottom;
        navScroll.requestLayout();
        int navSpace = bottom.getHeight() + dp(8);
        for (View p : pages) {
            boolean scroll = p instanceof ScrollView;
            View target = scroll ? ((ScrollView) p).getChildAt(0) : p;
            target.setPadding(dp(16) + insets.left, insets.top, dp(16) + insets.right,
                    scroll ? navSpace : 0);
        }
        profileListView.setPadding(0, 0, 0, navSpace);
    }

    private void selectTab(int idx) {
        float targetX = dp(NAV_PAD) + (dp(TAB_W) * idx) + dp((TAB_W - 64) / 2);
        if (idx != currentTab) {
            View p = pages.get(idx);
            p.setAlpha(0.0f);
            p.setTranslationY(dp(16));
            p.animate().alpha(1.0f).translationY(0.0f).setDuration(220L)
                    .setInterpolator(new DecelerateInterpolator()).start();
            navPill.animate().translationX(targetX).setDuration(380L)
                    .setInterpolator(new OvershootInterpolator(1.1f)).start();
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
    }

    // -------------------------------------------------------------------------
    // Thermal tab: profile + per-app scene pins (pushed into scene.json, read by the
    // Nish-thermalizer daemon). Game touch tab: Xiaomi touchfeature per app (GameService).
    // Both edit their own keys of the same ThermalConfig entry (updateApp).
    // -------------------------------------------------------------------------

    private void buildThermalPage(LinearLayout page) {
        section(page, "Profile");
        thermalTiles = card(page);
        thermalTiles.setShowDividers(LinearLayout.SHOW_DIVIDER_NONE);
        thermalTiles.setPadding(dp(12), dp(12), dp(12), dp(4));
        renderProfileTiles();

        section(page, "Now running");
        thermalStatusSub = row(card(page), R.drawable.ic_restore, "Live status", "Checking…", cOnSurface,
                v -> refreshThermalStatus());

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
                    "Games can't be detected. Tap to grant (the ROM's privapp XML normally does it)",
                    cError, v -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
        }

        section(page, "Built-in game list");
        Switch auto = toggle(card(page), "Game touch for known games",
                "Genshin, PUBG, CODM, BGMI and the rest of the bundled list, with default tuning");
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

    private static final String[] TILE_LABELS = {"Auto", "Balanced", "Performance", "Battery", "No limits", "Gaming"};
    private static final int[] TILE_ICONS = {R.drawable.ic_restore, R.drawable.ic_tab_shield, R.drawable.ic_bolt,
            R.drawable.ic_power, R.drawable.ic_campaign, R.drawable.ic_tab_games, R.drawable.ic_edit};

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
            line.addView(profileTile(TILE_ICONS[i], label, sel, v -> {
                if (isCustom) {
                    pickCustomSconfig();
                } else {
                    tc.setProfile(id);
                    renderProfileTiles();
                    refreshThermalStatusSoon();
                }
            }));
        }
        if (n % 2 == 1) { // keep the last tile half-width: spacer with the same margins as a tile
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, 0, 1.0f);
            sp.setMargins(dp(4), dp(4), dp(4), dp(4));
            line.addView(new View(this), sp);
        }
        thermalProfileSub = text(thermalProfileLabel(cur), 14.0f, cOnSurfaceVar, false);
        thermalProfileSub.setPadding(dp(8), dp(8), dp(8), dp(8));
        thermalTiles.addView(thermalProfileSub);
    }

    private View profileTile(int iconRes, String label, boolean selected, View.OnClickListener onClick) {
        LinearLayout tile = new LinearLayout(this);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(dp(16), 0, dp(12), 0);
        tile.setMinimumHeight(dp(56));
        GradientDrawable bg = rounded(selected ? cPrimary : cSurfaceVar, 16);
        tile.setBackground(new RippleDrawable(ColorStateList.valueOf(withAlpha(cOnSurface, 0.12f)), bg, null));
        tile.setOnClickListener(onClick);
        ImageView iv = new ImageView(this);
        iv.setImageResource(iconRes);
        iv.setImageTintList(ColorStateList.valueOf(selected ? cOnPrimary : cOnSurfaceVar));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(22), dp(22));
        ilp.rightMargin = dp(10);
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

    private void pickCustomSconfig() {
        ThermalConfig tc = ThermalConfig.get(this);
        String[] labels = new String[ThermalConfig.SCONFIGS.length];
        for (int i = 0; i < labels.length; i++) labels[i] = ThermalConfig.sconfigLabel(ThermalConfig.SCONFIGS[i]);
        int cur = -1;
        for (int i = 0; i < labels.length; i++) {
            if (tc.profile().equals("sconfig:" + ThermalConfig.SCONFIGS[i])) cur = i;
        }
        showGlass(new AlertDialog.Builder(this)
                .setTitle("Fixed sconfig")
                .setSingleChoiceItems(labels, cur, (d, which) -> {
                    tc.setProfile("sconfig:" + ThermalConfig.SCONFIGS[which]);
                    renderProfileTiles();
                    refreshThermalStatusSoon();
                    d.dismiss();
                }));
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
            String thermal = "Active sconfig: " + scLabel
                    + "\nScene table: " + (ours ? "PifManager" : "vendor default");
            boolean halOk = TouchFeature.available();
            String touch = halOk ? "Connected. Game mode follows the app in front"
                    : "Unavailable: the vendor SELinux rules for priv_app are missing (see the release zip)";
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
        if (a == null || !a.optBoolean("touch")) return "Game touch off";
        return "Game touch" + (a.optBoolean("super", true) ? " + super report" : "")
                + (a.optBoolean("expert", false) ? " · expert " + a.optInt("preset", ThermalConfig.EXPERT_DEF)
                        : " · custom tuning");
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
        section(body, "Mode");
        // a newly added game gets game touch on: that is why it is being added
        Switch touch = toggle(body, "Game touch", "Touchfeature game mode while this app is in front");
        touch.setChecked(cur.optBoolean("touch", true));
        Switch superReport = toggle(body, "Super report rate", "Highest touch sampling rate");
        superReport.setChecked(cur.optBoolean("super", true));
        Switch expert = toggle(body, "Expert preset", "One preset instead of the five sliders");
        expert.setChecked(cur.optBoolean("expert", false));
        section(body, "Tuning");
        SeekBar preset = thermalSlider(body, "Expert preset", ThermalConfig.EXPERT_MIN, ThermalConfig.EXPERT_MAX,
                cur.optInt("preset", ThermalConfig.EXPERT_DEF));
        SeekBar[] tune = new SeekBar[ThermalConfig.TUNE_MODES.length];
        for (int i = 0; i < tune.length; i++) {
            tune[i] = thermalSlider(body, ThermalConfig.TUNE_LABELS[i], 0, ThermalConfig.TUNE_MAX[i],
                    cur.optInt("t" + ThermalConfig.TUNE_MODES[i], ThermalConfig.TUNE_DEF));
        }
        CompoundButton.OnCheckedChangeListener sync = (b, on) -> {
            boolean t = touch.isChecked();
            superReport.setEnabled(t);
            expert.setEnabled(t);
            preset.setEnabled(t && expert.isChecked());
            for (SeekBar sb : tune) sb.setEnabled(t && !expert.isChecked());
        };
        touch.setOnCheckedChangeListener(sync);
        expert.setOnCheckedChangeListener(sync);
        sync.onCheckedChanged(null, false);

        appSheet(pkg, appLabel, appIcon, has, body, () -> {
            tc.updateApp(pkg, new JSONObject(), ThermalConfig.TOUCH_KEYS);
            renderTouchApps();
        }, () -> {
            try {
                JSONObject a = new JSONObject()
                        .put("touch", touch.isChecked())
                        .put("super", superReport.isChecked())
                        .put("expert", expert.isChecked())
                        .put("preset", preset.getProgress());
                for (int i = 0; i < tune.length; i++) a.put("t" + ThermalConfig.TUNE_MODES[i], tune[i].getProgress());
                tc.updateApp(pkg, a, List.of());
            } catch (JSONException e) {
                throw new IllegalStateException(e);
            }
            renderTouchApps();
        });
    }

    private SeekBar thermalSlider(LinearLayout parent, String label, int min, int max, int value) {
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(20), dp(14), dp(20), 0);
        head.addView(text(label, 15.0f, cOnSurface, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        TextView t = text(String.valueOf(value), 13.0f, cOnPrimaryContainer, true);
        t.setBackground(rounded(cPrimaryContainer, 12));
        t.setPadding(dp(12), dp(4), dp(12), dp(4));
        head.addView(t);
        parent.addView(head);
        SeekBar s = new SeekBar(this);
        s.setMin(min);
        s.setMax(max);
        s.setProgress(value);
        s.setProgressTintList(ColorStateList.valueOf(cPrimary));
        s.setThumbTintList(ColorStateList.valueOf(cPrimary));
        s.setPadding(dp(20), dp(8), dp(20), dp(8));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int p, boolean user) { t.setText(String.valueOf(p)); }
            @Override
            public void onStartTrackingTouch(SeekBar sb) {}
            @Override
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        parent.addView(s);
        return s;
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
        LinearLayout headerCard = card(container);
        headerCard.setGravity(Gravity.CENTER_HORIZONTAL);
        headerCard.setPadding(dp(20), dp(28), dp(20), dp(24));

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_launcher);
        headerCard.addView(icon, new LinearLayout.LayoutParams(dp(72), dp(72)));

        TextView appTitle = text(getString(R.string.app_name), 22.0f, cOnSurface, false);
        appTitle.setPadding(0, dp(12), 0, dp(2));
        appTitle.setGravity(Gravity.CENTER_HORIZONTAL);
        headerCard.addView(appTitle);

        String ver;
        try {
            ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            ver = "?";
        }
        TextView authorLine = text("@Nischay_12089  ·  v" + ver, 14.0f, cOnSurfaceVar, false);
        authorLine.setGravity(Gravity.CENTER_HORIZONTAL);
        headerCard.addView(authorLine);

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
        // Fixed palette: white + ink + ultramarine by day, the same idea on deep navy at night.
        boolean night = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        cBg = night ? 0xFF0D0E18 : 0xFFFFFFFF;
        cSurface = night ? 0xFF161827 : 0xFFF4F5F8;
        cSurfaceVar = night ? 0xFF232638 : 0xFFE7E9F0;
        cOnSurface = night ? 0xFFECEDF3 : 0xFF14110F;
        cOnSurfaceVar = night ? 0xFF9A9EB2 : 0xFF5C6070;
        cPrimary = night ? 0xFF8C96FF : 0xFF1D2BD8;
        cOnPrimary = night ? 0xFF0D0E18 : 0xFFFFFFFF;
        cPrimaryContainer = night ? 0xFF1F2560 : 0xFFE5E7FC;
        cOnPrimaryContainer = night ? 0xFFD0D4FF : 0xFF131C96;
        cTertiary = night ? 0xFF9A9EB2 : 0xFF5C6070;
        cOutline = night ? 0xFF2A2D40 : 0xFFE1E3EA;
        cError = night ? 0xFFFF9C94 : 0xFFC4271C;
    }

    /** Card/bar surface: solid, with a hairline border (alphas kept for call-site compatibility, unused). */
    private GradientDrawable glass(float topAlpha, float botAlpha, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(cSurface);
        d.setStroke(Math.max(1, dp(1) / 2), cOutline);
        d.setCornerRadius(dp(radiusDp));
        return d;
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
        }
        return tv;
    }

    private void section(LinearLayout parent, String title) {
        TextView tv = text(title, 15.0f, cOnSurface, true);
        tv.setPadding(dp(20), dp(24), dp(20), dp(10));
        parent.addView(tv);
    }

    private LinearLayout card(LinearLayout parent) {
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setBackground(glass(0.09f, 0.04f, 24));
        ll.setClipToOutline(true);
        GradientDrawable divider = new GradientDrawable();
        divider.setColor(cOutline);
        divider.setSize(1, Math.max(1, dp(1) / 2));
        // inset to the row text column (20 padding + 40 icon + 16 gap), like Material list dividers
        ll.setDividerDrawable(new InsetDrawable(divider, dp(76), 0, dp(20), 0));
        ll.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(4);
        ll.setLayoutParams(lp);
        parent.addView(ll);
        return ll;
    }

    private Drawable badge(int iconRes, int tintColor) {
        boolean err = tintColor == cError;
        GradientDrawable bg = rounded(err ? withAlpha(cError, 0.16f) : cPrimaryContainer, 14);
        Drawable icon = getDrawable(iconRes).mutate();
        icon.setTint(err ? cError : cOnPrimaryContainer);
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
        sw.setSwitchMinWidth(dp(52)); // Switch subtracts the thumb inset from its width, so pin M3's 52dp
        parent.addView(sw, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return sw;
    }

    /** Material 3 switch track: 52x32 pill, primary when on, outlined surface-variant when off. */
    private Drawable m3Track() {
        GradientDrawable on = rounded(cPrimary, 16);
        on.setSize(dp(52), dp(32));
        on.setPadding(dp(4), dp(4), dp(4), dp(4)); // keeps the thumb 4dp inside the pill
        GradientDrawable off = rounded(cSurfaceVar, 16);
        off.setStroke(dp(2), cOnSurfaceVar);
        off.setSize(dp(52), dp(32));
        off.setPadding(dp(4), dp(4), dp(4), dp(4)); // keeps the thumb 4dp inside the pill
        android.graphics.drawable.StateListDrawable d = new android.graphics.drawable.StateListDrawable();
        d.addState(new int[] { android.R.attr.state_checked }, on);
        d.addState(new int[0], off);
        return d;
    }

    /** Material 3 switch thumb: 24dp on-primary disc when on, 16dp outline-coloured disc when off. */
    private Drawable m3Thumb() {
        android.graphics.drawable.StateListDrawable d = new android.graphics.drawable.StateListDrawable();
        d.addState(new int[] { android.R.attr.state_checked }, disc(cOnPrimary, 24));
        d.addState(new int[0], disc(cOnSurfaceVar, 16));
        return d;
    }

    private Drawable disc(int color, int sizeDp) {
        GradientDrawable c = new GradientDrawable();
        c.setShape(GradientDrawable.OVAL);
        c.setColor(color);
        c.setSize(dp(sizeDp), dp(sizeDp)); // with the inset, every thumb state measures 32dp
        int inset = dp((32 - sizeDp) / 2);
        InsetDrawable d = new InsetDrawable(c, inset);
        return d;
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
            setHeadline(cPrimary, "Strong ready");
        }
    }

    private void work(final Runnable task) {
        busy++;
        progress.setVisibility(View.VISIBLE);
        executor.execute(() -> {
            try {
                task.run();
            } finally {
                mainHandler.post(() -> {
                    busy--;
                    if (busy <= 0) {
                        busy = 0;
                        progress.setVisibility(View.INVISIBLE);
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
            w.getAttributes().setBlurBehindRadius(dp(24));
        } catch (Throwable ignored) {
        }
    }

    private static String modelLabel(String id) {
        int idx = Arrays.asList(PIXEL_MODEL_IDS).indexOf(id);
        return idx >= 0 ? PIXEL_MODEL_LABELS[idx] : (id == null ? "Not set" : id);
    }

    private void refreshAll() {
        refreshStatus();
        refreshRkpSummary();
        loadGameApps();
        loadHmaState();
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
        Map<String, String> props = parsePropLines(currentPropText);
        String profile = props.getOrDefault("MODEL", "Unknown") + " · "
                + props.getOrDefault("SECURITY_PATCH", "no patch level");

        String hmaDesc;
        if (!hmaRes.ok) {
            hmaDesc = "Flash updated services.jar";
        } else {
            JSONObject hma = parseJsonSafe(hmaRes.message);
            boolean hmaOn = hma.optBoolean("enabled", false);
            JSONObject scope = hma.optJSONObject("scope");
            int hmaCount = scope != null ? scope.length() : 0;
            hmaDesc = hmaOn ? ("Active (" + hmaCount + " target apps)") : "Disabled";
        }

        String summary = st.ok
                ? ("Profile\t" + profile
                        + "\nSource\t" + (st.customPif ? "Custom override" : "Built-in default")
                        + "\nKeybox\t" + (st.hasKeybox ? st.keyboxDesc : "Not loaded")
                        + "\nHide Apps\t" + hmaDesc)
                : ("Profile\t" + profile
                        + "\nBridge\t" + st.keyboxDesc
                        + "\nConfig\tBundled pif.prop");

        SpannableString sp = new SpannableString(summary);
        sp.setSpan(new TabStopSpan.Standard(dp(76)), 0, sp.length(),
                Spanned.SPAN_INCLUSIVE_INCLUSIVE);
        statusText.setText(sp);
        bindHeadline(st);
        modelSummary.setText(modelLabel(props.get("pixelPropsModel")));
        syncSwitchesFromProp(currentPropText);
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

    private void saveUsbDebugToggle(final Switch sw, final boolean checked) {
        final String targetVal = checked ? "1" : "0";
        final String snapshot = currentPropText;
        sw.setEnabled(false);
        work(() -> {
            String base = snapshot;
            if (TextUtils.isEmpty(base)) {
                PifServiceClient.Status st = PifServiceClient.getStatus();
                if (st.ok && !TextUtils.isEmpty(st.propText)) {
                    base = st.propText;
                } else {
                    base = loadBundledPifProp();
                }
            }
            Map<String, String> props = parsePropLines(base);
            props.remove("ro.nischay.usbdebug");
            props.put(KEY_USB_DEBUG, targetVal);
            final String updated = serializePropMap(props);
            final PifServiceClient.OpResult res = PifServiceClient.setPifConfig(updated);
            boolean liveConfirmed = false;
            if (res.ok) {
                if (res.message != null && res.message.contains("usbdebug=" + targetVal)) {
                    liveConfirmed = true;
                } else {
                    try {
                        Thread.sleep(350L);
                    } catch (InterruptedException ignored) {
                    }
                    String liveVal = getSystemProp(KEY_USB_DEBUG, "");
                    liveConfirmed = targetVal.equals(liveVal);
                }
            }
            final boolean appliedLive = liveConfirmed;
            mainHandler.post(() -> {
                sw.setEnabled(true);
                if (res.ok) {
                    currentPropText = updated;
                    if (appliedLive) {
                        toast("USB debugging " + (checked ? "enabled" : "disabled") + " live");
                    } else {
                        toast(KEY_USB_DEBUG + "=" + targetVal + " saved (flash updated system to apply live)");
                    }
                } else {
                    syncingSwitches = true;
                    try {
                        sw.setChecked(!checked);
                    } finally {
                        syncingSwitches = false;
                    }
                    toast(res.message != null ? res.message : "Failed to save " + KEY_USB_DEBUG);
                }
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
            work(() -> {
                try {
                    final PifServiceClient.OpResult res = PifServiceClient.setKeybox(readUriText(uri));
                    if (res.ok) {
                        PifServiceClient.restartTargets();
                    }
                    mainHandler.post(() -> {
                        applied(res.ok, res.ok ? ("Imported keybox: " + res.message) : res.message);
                        refreshStatus();
                    });
                } catch (Throwable t) {
                    mainHandler.post(() -> toast("Keybox import failed: " + t.getMessage()));
                }
            });
        } else if (requestCode == REQ_PICK_PIF_PROP) {
            work(() -> {
                try {
                    final PifServiceClient.OpResult res = PifServiceClient.setPifConfig(readUriText(uri));
                    if (res.ok) {
                        PifServiceClient.restartTargets();
                    }
                    mainHandler.post(() -> {
                        applied(res.ok, res.ok ? "Imported pif.prop & restarted GMS" : res.message);
                        refreshStatus();
                    });
                } catch (Throwable t) {
                    mainHandler.post(() -> toast("pif.prop import failed: " + t.getMessage()));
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

    private void generateRkpTaCsr() {
        toast("Asking the TEE via rkp_ta (grant root if KernelSU asks)…");
        work(() -> {
            final JSONObject r = RkpTa.requestCsr();
            mainHandler.post(() -> {
                if (!r.optBoolean("ok", false)) {
                    showGlass(new AlertDialog.Builder(this)
                            .setTitle("rkp_ta failed")
                            .setMessage(r.optString("code", "error") + ": " + r.optString("message", ""))
                            .setPositiveButton("Close", null));
                    return;
                }
                final String payload = r.optString("payload_hex", "");
                String preview = payload.length() > 160 ? payload.substring(0, 160) + "…" : payload;
                showGlass(new AlertDialog.Builder(this)
                        .setTitle("Hardware CSR")
                        .setMessage("Size: " + payload.length() / 2 + " bytes\n\nHex preview:\n" + preview)
                        .setPositiveButton("Copy CSR", (d, w) -> copyTextToClipboard("RKP CSR (rkp_ta)", payload))
                        .setNegativeButton("Close", null));
            });
        });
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
            footer.setPadding(dp(12), dp(10), dp(20), dp(16));
            footer.addView(textButton("Clear", cError, v -> {
                selected.clear();
                adapter.notifyDataSetChanged();
            }));
            footer.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1.0f));
            footer.addView(textButton("Cancel", cPrimary, v -> dlgRef[0].dismiss()));
            Button doneBtn = textButton("Done", cOnPrimary, v -> {
                dlgRef[0].dismiss();
                if (onMultiDone != null) {
                    onMultiDone.accept(selected);
                }
            });
            doneBtn.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(withAlpha(cOnPrimary, 0.2f)),
                    rounded(cPrimary, 20), null));
            doneBtn.setPadding(dp(24), 0, dp(24), 0);
            footer.addView(doneBtn, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)));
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
        pageHeader(page, "Device Profile", "Device identity, custom props and Tensor features per app");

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
                "Choose an app whose package visibility should be restricted", cPrimary, v -> {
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
        txt.addView(text(label, 20.0f, cOnSurface, false));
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
        bar.setPadding(dp(12), dp(12), dp(20), dp(20));
        if (showRemove) {
            bar.addView(textButton("Remove", cError, v -> onRemove.run()));
        }
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1.0f));
        bar.addView(textButton("Cancel", cPrimary, v -> onCancel.run()));

        Button saveBtn = textButton("Save", cOnPrimary, v -> onSave.run());
        saveBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(withAlpha(cOnPrimary, 0.2f)),
                rounded(cPrimary, 20), null));
        saveBtn.setPadding(dp(24), 0, dp(24), 0);
        bar.addView(saveBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)));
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
        Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dlg.setContentView(content);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new InsetDrawable(
                    rounded(withAlpha(cSurface, 0.94f), 28), dp(8)));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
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
        tv.setTypeface(Typeface.create(Typeface.DEFAULT, 700, false));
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

    private Button textButton(String title, int color, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(title);
        b.setAllCaps(false);
        b.setTextSize(15.0f);
        b.setTextColor(color);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setBackground(ripple());
        b.setStateListAnimator(null);
        b.setOnClickListener(listener);
        return b;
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
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
