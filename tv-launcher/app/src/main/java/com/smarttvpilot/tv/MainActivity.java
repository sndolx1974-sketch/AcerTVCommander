package com.smarttvpilot.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Stimulus 0.2.0 — Independent, lightweight Android TV & Google TV launcher.
 * Visual architecture inspired by calm glass-first home screens (Plume Launcher):
 * full-bleed scenic wallpaper with adaptive ink contrast, airy clock + single-line
 * weather header, compact glass top-bar pill cluster, elevated bottom-dock app row
 * with banner/monochrome/colour styles, configurable tile sizes, on-down recents
 * row, All Apps drawer, HDMI/Inputs picker, and a right-hand glass settings panel.
 *
 * Zero third-party dependencies. Keeps com.smarttvpilot.tv (versionCode 4, 0.2.0).
 */
public final class MainActivity extends Activity {

    private static final String PREFS = "stimulus_home";
    private static final String WALLPAPER_FILE = "stimulus-wallpaper.jpg";
    private static final long WALLPAPER_TTL_MS = 6L * 60L * 60L * 1000L; // 6 hours
    private static final long WEATHER_TTL_MS = 30L * 60L * 1000L;       // 30 minutes

    // Preference keys
    private static final String KEY_FAVS = "favourites";
    private static final String KEY_FAVS_INIT = "favourites_initialized";
    private static final String KEY_RECENT = "recent";
    private static final String KEY_HIDDEN = "hidden_apps";
    private static final String KEY_GLASS = "glass_style";          // frosted | clear | solid
    private static final String KEY_THEME = "theme_mode";           // auto | dark | light
    private static final String KEY_FADE = "wallpaper_fade";        // off | low | medium
    private static final String KEY_TILE_SIZE = "tile_size";        // compact | medium | large
    private static final String KEY_ICON_STYLE = "icon_style";      // banner | mono_banner | colour
    private static final String KEY_APP_NAMES = "app_names_mode";   // focus | always | never
    private static final String KEY_SHOWS_ROW = "shows_row_mode";   // on_down | always | hidden
    private static final String KEY_CLOCK_24H = "clock_24h";        // bool
    private static final String KEY_SHOW_MOBILE = "show_mobile";    // bool
    private static final String KEY_WEATHER_CITY = "weather_city";
    private static final String KEY_WEATHER_CACHE = "weather_cache_text";
    private static final String KEY_WEATHER_TIME = "weather_cache_time";
    private static final String KEY_WALLPAPER_TIME = "wallpaper_cache_time";

    private static final DecelerateInterpolator FOCUS_EASE = new DecelerateInterpolator(1.8f);

    private SharedPreferences preferences;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final List<AppEntry> allApps = new ArrayList<>();
    private final List<AppEntry> tvOnlyApps = new ArrayList<>();
    private final List<String> recentPackages = new ArrayList<>();

    // Root layered views
    private FrameLayout rootFrame;
    private ImageView wallpaperView;
    private View topFadeView;
    private View bottomFadeView;
    private ScrollView homeScroll;
    private LinearLayout homeColumn;
    private TextView weatherLineView;
    private TextView focusedBannerCaption;
    private View secondarySectionContainer;
    private FrameLayout overlayContainer;

    // Live wallpaper state
    private Bitmap currentWallpaper;
    private boolean wallpaperIsBright = false;
    private boolean showingOverlay = false;
    private boolean secondRowRevealed = false;
    private boolean skipNextResumeRender = false;
    private String lastFocusedPkg;
    private volatile boolean destroyed = false;

    private static final class AppEntry {
        final String label;
        final String packageName;
        final String activityName;
        final String launchCategory;
        final boolean isLeanback;
        final Drawable icon;
        final Drawable banner;
        final int accentColor;

        AppEntry(String label, String packageName, String activityName, String launchCategory,
                 boolean isLeanback, Drawable icon, Drawable banner, int accentColor) {
            this.label = label;
            this.packageName = packageName;
            this.activityName = activityName;
            this.launchCategory = launchCategory;
            this.isLeanback = isLeanback;
            this.icon = icon;
            this.banner = banner;
            this.accentColor = accentColor;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        applyImmersiveMode();
        preferences = getSharedPreferences(PREFS, MODE_PRIVATE);
        loadRecentList();
        loadApps();
        buildRootShell();
        renderHome();
        skipNextResumeRender = true;
        loadCachedWallpaperAsync();
        maybeRefreshRemoteData(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyImmersiveMode();
        if (skipNextResumeRender) {
            skipNextResumeRender = false;
            return;
        }
        if (preferences != null) {
            loadRecentList();
            loadApps();
            if (!showingOverlay) {
                renderHome();
            }
            maybeRefreshRemoteData(false);
        }
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        io.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (showingOverlay) {
            dismissOverlay();
            return;
        }
        if (secondRowRevealed && "on_down".equals(getShowsRowMode())) {
            secondRowRevealed = false;
            updateSecondRowVisibility(true);
            return;
        }
        // As a TV launcher HOME screen, Back stays on Home.
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            int code = event.getKeyCode();
            if (!showingOverlay && code == KeyEvent.KEYCODE_MENU) {
                openSettingsPanel();
                return true;
            }
            if (!showingOverlay && code == KeyEvent.KEYCODE_DPAD_DOWN
                    && "on_down".equals(getShowsRowMode()) && !secondRowRevealed) {
                View focused = getCurrentFocus();
                Object tag = focused != null ? focused.getTag() : null;
                boolean onPrimaryRow = tag instanceof String && ((String) tag).startsWith("tile:");
                if (onPrimaryRow) {
                    secondRowRevealed = true;
                    updateSecondRowVisibility(true);
                    homeScroll.post(() -> {
                        if (secondarySectionContainer != null) {
                            secondarySectionContainer.requestFocus();
                        }
                        homeScroll.smoothScrollTo(0, dp(220));
                    });
                    return true;
                }
            }
            if (!showingOverlay && code == KeyEvent.KEYCODE_DPAD_UP
                    && "on_down".equals(getShowsRowMode()) && secondRowRevealed
                    && isDescendantOf(secondarySectionContainer, getCurrentFocus())) {
                secondRowRevealed = false;
                updateSecondRowVisibility(true);
                homeScroll.smoothScrollTo(0, 0);
                View target = lastFocusedPkg != null
                        ? homeColumn.findViewWithTag("tile:" + lastFocusedPkg)
                        : homeColumn.findViewWithTag("first_home_tile");
                if (target != null) target.post(target::requestFocus);
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private boolean isDescendantOf(View parent, View child) {
        if (parent == null || child == null) return false;
        View cur = child;
        while (cur != null) {
            if (cur == parent) return true;
            if (cur.getParent() instanceof View) cur = (View) cur.getParent();
            else break;
        }
        return false;
    }

    @SuppressWarnings("deprecation")
    private void applyImmersiveMode() {
        try {
            getWindow().setStatusBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                getWindow().setDecorFitsSystemWindows(false);
                WindowInsetsController c = getWindow().getInsetsController();
                if (c != null) {
                    c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                    c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            } else {
                getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                );
            }
        } catch (Throwable ignored) {
        }
    }

    // =========================================================================
    // Preferences helpers
    // =========================================================================

    private String getGlassStyle() {
        return preferences.getString(KEY_GLASS, "frosted");
    }

    private String getThemeMode() {
        return preferences.getString(KEY_THEME, "auto");
    }

    private String getFadeMode() {
        return preferences.getString(KEY_FADE, "low");
    }

    private String getTileSize() {
        return preferences.getString(KEY_TILE_SIZE, "medium");
    }

    private String getIconStyle() {
        return preferences.getString(KEY_ICON_STYLE, "banner");
    }

    private String getAppNamesMode() {
        return preferences.getString(KEY_APP_NAMES, "focus");
    }

    private String getShowsRowMode() {
        return preferences.getString(KEY_SHOWS_ROW, "on_down");
    }

    private boolean isClock24h() {
        return preferences.getBoolean(KEY_CLOCK_24H, false);
    }

    private boolean showMobileInAllApps() {
        return preferences.getBoolean(KEY_SHOW_MOBILE, false);
    }

    private boolean useLightInk() {
        String theme = getThemeMode();
        if ("dark".equals(theme)) return true;
        if ("light".equals(theme)) return false;
        // Auto adapts to wallpaper luminance
        return !wallpaperIsBright;
    }

    private Set<String> getHiddenPackages() {
        Set<String> set = new HashSet<>();
        String raw = preferences.getString(KEY_HIDDEN, "");
        if (!raw.isEmpty()) {
            for (String p : raw.split("\\|")) {
                if (!p.isEmpty()) set.add(p);
            }
        }
        return set;
    }

    private void saveHiddenPackages(Set<String> set) {
        preferences.edit().putString(KEY_HIDDEN, join(new ArrayList<>(set))).apply();
    }

    private void loadRecentList() {
        recentPackages.clear();
        String saved = preferences.getString(KEY_RECENT, "");
        if (!saved.isEmpty()) {
            for (String pkg : saved.split("\\|")) {
                if (!pkg.isEmpty() && !recentPackages.contains(pkg)) {
                    recentPackages.add(pkg);
                }
            }
        }
    }

    private List<String> getFavouritePackages() {
        List<String> list = new ArrayList<>();
        boolean initialized = preferences.getBoolean(KEY_FAVS_INIT, false);
        String raw = preferences.getString(KEY_FAVS, "");
        if (!raw.isEmpty()) {
            for (String pkg : raw.split("\\|")) {
                if (!pkg.isEmpty() && !list.contains(pkg)) {
                    list.add(pkg);
                }
            }
        }
        // Only seed default favourites on the very first run so users can intentionally empty them.
        if (!initialized && list.isEmpty() && !allApps.isEmpty()) {
            String[] preferred = {
                    "youtube", "netflix", "primevideo", "amazonvideo",
                    "hotstar", "disney", "zee5", "sonyliv", "jiocinema", "spotify", "plex", "kodi"
            };
            for (String hint : preferred) {
                for (AppEntry app : allApps) {
                    if (app.packageName.toLowerCase(Locale.ROOT).contains(hint)
                            && !list.contains(app.packageName)) {
                        list.add(app.packageName);
                        if (list.size() == 6) break;
                    }
                }
                if (list.size() == 6) break;
            }
            for (AppEntry app : tvOnlyApps) {
                if (list.size() == 6) break;
                if (!list.contains(app.packageName)) list.add(app.packageName);
            }
            preferences.edit()
                    .putString(KEY_FAVS, join(list))
                    .putBoolean(KEY_FAVS_INIT, true)
                    .apply();
        }
        return list;
    }

    private void saveFavouritePackages(List<String> list) {
        preferences.edit()
                .putString(KEY_FAVS, join(list))
                .putBoolean(KEY_FAVS_INIT, true)
                .apply();
    }

    // =========================================================================
    // App discovery
    // =========================================================================

    private void loadApps() {
        allApps.clear();
        tvOnlyApps.clear();
        PackageManager pm = getPackageManager();
        Set<String> seen = new HashSet<>();

        Intent leanback = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        addResolvedApps(pm, leanback, true, seen);

        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        addResolvedApps(pm, launcher, false, seen);

        Comparator<AppEntry> byName = Comparator.comparing(a -> a.label.toLowerCase(Locale.ROOT));
        allApps.sort(byName);
        tvOnlyApps.sort(byName);
    }

    private void addResolvedApps(PackageManager pm, Intent query, boolean isLeanback, Set<String> seen) {
        List<ResolveInfo> resolved = pm.queryIntentActivities(query, 0);
        for (ResolveInfo ri : resolved) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (pkg == null || pkg.equals(getPackageName()) || !seen.add(pkg)) continue;

            CharSequence rawLabel = ri.loadLabel(pm);
            String label = rawLabel == null ? pkg : rawLabel.toString().trim();
            Drawable icon = null;
            try {
                icon = ri.loadIcon(pm);
            } catch (Throwable ignored) {
            }

            Drawable banner = null;
            try {
                banner = ri.activityInfo.loadBanner(pm);
                if (banner == null) {
                    banner = pm.getApplicationBanner(pkg);
                }
            } catch (Throwable ignored) {
            }

            int accent = sampleBrandAccent(pkg, icon);
            AppEntry entry = new AppEntry(
                    label,
                    pkg,
                    ri.activityInfo.name,
                    isLeanback ? Intent.CATEGORY_LEANBACK_LAUNCHER : Intent.CATEGORY_LAUNCHER,
                    isLeanback,
                    icon,
                    banner,
                    accent
            );
            allApps.add(entry);
            if (isLeanback) tvOnlyApps.add(entry);
        }
    }

    private int sampleBrandAccent(String pkg, Drawable icon) {
        String lower = pkg.toLowerCase(Locale.ROOT);
        if (lower.contains("netflix")) return Color.rgb(185, 22, 32);
        if (lower.contains("youtube")) return Color.rgb(200, 32, 32);
        if (lower.contains("primevideo") || lower.contains("amazonvideo")) return Color.rgb(16, 125, 194);
        if (lower.contains("hotstar") || lower.contains("disney")) return Color.rgb(20, 74, 152);
        if (lower.contains("spotify")) return Color.rgb(28, 166, 84);
        if (lower.contains("sonyliv")) return Color.rgb(92, 60, 170);
        if (lower.contains("zee5")) return Color.rgb(112, 42, 160);
        if (lower.contains("plex")) return Color.rgb(194, 134, 24);
        if (lower.contains("kodi")) return Color.rgb(24, 130, 172);
        if (lower.contains("vlc")) return Color.rgb(208, 102, 24);

        if (icon != null) {
            try {
                Bitmap bmp = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(bmp);
                Drawable copy = icon.getConstantState() != null ? icon.getConstantState().newDrawable() : icon;
                copy.setBounds(0, 0, 12, 12);
                copy.draw(c);
                long r = 0, g = 0, b = 0, n = 0;
                for (int x = 2; x < 10; x++) {
                    for (int y = 2; y < 10; y++) {
                        int px = bmp.getPixel(x, y);
                        int a = Color.alpha(px);
                        if (a > 120) {
                            r += Color.red(px);
                            g += Color.green(px);
                            b += Color.blue(px);
                            n++;
                        }
                    }
                }
                bmp.recycle();
                if (n > 0) {
                    int avgR = (int) Math.min(200, Math.max(28, r / n));
                    int avgG = (int) Math.min(200, Math.max(32, g / n));
                    int avgB = (int) Math.min(210, Math.max(40, b / n));
                    return Color.rgb(avgR, avgG, avgB);
                }
            } catch (Throwable ignored) {
            }
        }
        int hash = Math.abs(pkg.hashCode());
        return Color.HSVToColor(new float[]{hash % 360, 0.52f, 0.48f});
    }

    // =========================================================================
    // Layered root shell & wallpaper fades
    // =========================================================================

    private void buildRootShell() {
        rootFrame = new FrameLayout(this);

        // Ambient fallback gradient (calm slate-teal horizon inspired by Plume)
        GradientDrawable base = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(18, 30, 44), Color.rgb(10, 18, 28), Color.rgb(6, 10, 16)}
        );
        rootFrame.setBackground(base);

        // Full-bleed scenic wallpaper layer
        wallpaperView = new ImageView(this);
        wallpaperView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        rootFrame.addView(wallpaperView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Configurable top & bottom scrim fades (subtle by default so wallpapers shine)
        topFadeView = new View(this);
        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(190), Gravity.TOP);
        rootFrame.addView(topFadeView, topLp);

        bottomFadeView = new View(this);
        FrameLayout.LayoutParams bottomLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(300), Gravity.BOTTOM);
        rootFrame.addView(bottomFadeView, bottomLp);

        // Scrollable home surface
        homeScroll = new ScrollView(this);
        homeScroll.setFillViewport(true);
        homeScroll.setVerticalScrollBarEnabled(false);
        homeScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        homeScroll.setClipChildren(false);
        homeScroll.setClipToPadding(false);

        homeColumn = new LinearLayout(this);
        homeColumn.setOrientation(LinearLayout.VERTICAL);
        homeColumn.setPadding(dp(44), dp(28), dp(44), dp(34));
        homeColumn.setClipChildren(false);
        homeColumn.setClipToPadding(false);

        homeScroll.addView(homeColumn, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        rootFrame.addView(homeScroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Overlay slot for Settings panel, All Apps drawer, Inputs picker, Context menu
        overlayContainer = new FrameLayout(this);
        overlayContainer.setVisibility(View.GONE);
        rootFrame.addView(overlayContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(rootFrame);
        applyBackdropFades();
    }

    private void applyBackdropFades() {
        String glass = getGlassStyle();
        if ("solid".equals(glass) && currentWallpaper == null) {
            rootFrame.setBackgroundColor("light".equals(getThemeMode()) ? Color.rgb(236, 239, 244) : Color.BLACK);
        }

        String fade = getFadeMode();
        boolean lightInk = useLightInk();
        int edgeColor = lightInk ? Color.rgb(0, 0, 0) : Color.rgb(245, 247, 250);
        int topAlpha;
        int bottomAlpha;
        if ("off".equals(fade)) {
            topAlpha = 0;
            bottomAlpha = 0;
        } else if ("medium".equals(fade)) {
            topAlpha = 140;
            bottomAlpha = 185;
        } else {
            topAlpha = 68;
            bottomAlpha = 115;
        }

        topFadeView.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{withAlpha(edgeColor, topAlpha), Color.TRANSPARENT}
        ));
        bottomFadeView.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{withAlpha(edgeColor, bottomAlpha), Color.TRANSPARENT}
        ));
    }

    // =========================================================================
    // Home Screen Rendering (Plume-style glass hierarchy)
    // =========================================================================

    private void renderHome() {
        if (homeColumn == null) return;
        applyBackdropFades();
        homeColumn.removeAllViews();

        boolean lightInk = useLightInk();
        int primaryInk = lightInk ? Color.rgb(250, 252, 255) : Color.rgb(18, 22, 28);
        int secondaryInk = lightInk ? Color.argb(215, 235, 241, 248) : Color.argb(215, 32, 38, 46);
        int subtleInk = lightInk ? Color.argb(175, 218, 228, 240) : Color.argb(170, 52, 60, 72);
        int shadowColor = lightInk ? Color.argb(120, 0, 0, 0) : Color.argb(55, 255, 255, 255);

        // 1. Top bar: Calm Clock + single-line Date & Weather on left | Glass Pill Icons on right
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.TOP);
        topBar.setClipChildren(false);
        topBar.setClipToPadding(false);

        LinearLayout clockColumn = new LinearLayout(this);
        clockColumn.setOrientation(LinearLayout.VERTICAL);

        TextClock clock = new TextClock(this);
        boolean force24 = isClock24h();
        clock.setFormat12Hour(force24 ? "HH:mm" : "h:mm");
        clock.setFormat24Hour("HH:mm");
        clock.setTextSize(50);
        clock.setTextColor(primaryInk);
        clock.setIncludeFontPadding(false);
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        clock.setShadowLayer(dp(8), 0, dp(2), shadowColor);
        clockColumn.addView(clock, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Single calm line: "Sunday, 27 December  •  ☀ 24° Clear · City"
        LinearLayout metaRow = new LinearLayout(this);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaLp.topMargin = dp(4);

        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEEE, d MMMM");
        date.setFormat24Hour("EEEE, d MMMM");
        date.setTextSize(14);
        date.setTextColor(secondaryInk);
        date.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        date.setShadowLayer(dp(5), 0, dp(1), shadowColor);
        metaRow.addView(date);

        weatherLineView = new TextView(this);
        weatherLineView.setTextSize(14);
        weatherLineView.setTextColor(secondaryInk);
        weatherLineView.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        weatherLineView.setShadowLayer(dp(5), 0, dp(1), shadowColor);
        weatherLineView.setSingleLine(true);
        weatherLineView.setEllipsize(TextUtils.TruncateAt.END);
        String cachedWeather = preferences.getString(KEY_WEATHER_CACHE, "");
        if (!cachedWeather.isEmpty()) {
            weatherLineView.setText("   •   " + cachedWeather);
        } else {
            weatherLineView.setText("");
        }
        metaRow.addView(weatherLineView);
        clockColumn.addView(metaRow, metaLp);

        topBar.addView(clockColumn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Right-aligned glass pill bar
        LinearLayout pillCluster = new LinearLayout(this);
        pillCluster.setOrientation(LinearLayout.HORIZONTAL);
        pillCluster.setGravity(Gravity.CENTER_VERTICAL);
        pillCluster.setPadding(dp(6), dp(5), dp(6), dp(5));
        pillCluster.setBackground(glassPanelDrawable(dp(24), false, lightInk));

        pillCluster.addView(makeTopBarIcon("inputs", "Sources & HDMI", lightInk, () -> openInputsDialog()));
        pillCluster.addView(makeTopBarIcon("wifi", "Wi-Fi", lightInk, () -> safeStartSettings(Settings.ACTION_WIFI_SETTINGS)));
        pillCluster.addView(makeTopBarIcon("apps", "All Apps", lightInk, () -> openAllAppsDrawer()));
        pillCluster.addView(makeTopBarIcon("display", "Display", lightInk, () -> safeStartSettings(Settings.ACTION_DISPLAY_SETTINGS)));
        pillCluster.addView(makeTopBarIcon("settings", "Stimulus Settings", lightInk, () -> openSettingsPanel()));

        topBar.addView(pillCluster, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        homeColumn.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 2. Generous wallpaper breathing space (anchors app dock toward lower third like Plume)
        int screenH = getResources().getDisplayMetrics().heightPixels;
        int tileH = getTileHeightPx();
        int showsReserved = "always".equals(getShowsRowMode()) ? dp(148) : dp(34);
        int breathingSpace = Math.max(dp(110), screenH - dp(215) - tileH - showsReserved);
        View spacer = new View(this);
        homeColumn.addView(spacer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, breathingSpace));

        // 3. Signature focused-app caption strip (clean & airy)
        focusedBannerCaption = new TextView(this);
        focusedBannerCaption.setTextSize(13);
        focusedBannerCaption.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        focusedBannerCaption.setTextColor(subtleInk);
        focusedBannerCaption.setShadowLayer(dp(6), 0, dp(1), shadowColor);
        focusedBannerCaption.setSingleLine(true);
        focusedBannerCaption.setPadding(dp(4), 0, 0, dp(8));
        focusedBannerCaption.setText("HOME APPS");
        homeColumn.addView(focusedBannerCaption, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 4. Primary floating glass Apps Row (favourites ordered by user)
        Set<String> hidden = getHiddenPackages();
        List<AppEntry> homeRowApps = resolveApps(getFavouritePackages(), hidden);
        if (homeRowApps.isEmpty() && !preferences.getBoolean(KEY_FAVS_INIT, false)) {
            homeRowApps = filterVisible(tvOnlyApps.isEmpty() ? allApps : tvOnlyApps, hidden, 8);
        }

        View primaryRow = buildAppsRow(homeRowApps, true, true, lightInk);
        homeColumn.addView(primaryRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 5. Optional secondary row: Continue Watching / Recent & Streaming + All Apps trigger
        LinearLayout secondary = new LinearLayout(this);
        secondary.setOrientation(LinearLayout.VERTICAL);
        secondary.setClipChildren(false);
        secondary.setClipToPadding(false);

        String showsMode = getShowsRowMode();
        if (!"hidden".equals(showsMode)) {
            List<AppEntry> recents = resolveApps(recentPackages, hidden);
            List<AppEntry> streaming = new ArrayList<>();
            for (AppEntry app : allApps) {
                if (!hidden.contains(app.packageName) && isStreamingPackage(app.packageName)) {
                    streaming.add(app);
                }
            }
            List<AppEntry> continueList = mergeUnique(recents, streaming, 12);
            if (!continueList.isEmpty()) {
                TextView secLabel = new TextView(this);
                secLabel.setText("RECENT & STREAMING");
                secLabel.setTextSize(11);
                secLabel.setLetterSpacing(0.14f);
                secLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                secLabel.setTextColor(subtleInk);
                secLabel.setShadowLayer(dp(4), 0, dp(1), shadowColor);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                slp.topMargin = dp(24);
                slp.bottomMargin = dp(10);
                slp.leftMargin = dp(4);
                secondary.addView(secLabel, slp);

                View recRow = buildAppsRow(continueList, false, false, lightInk);
                secondary.addView(recRow, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        }

        secondarySectionContainer = secondary;
        homeColumn.addView(secondary, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        updateSecondRowVisibility(false);

        // Minimal hint footer
        TextView hint = new TextView(this);
        String showsHint = "on_down".equals(showsMode) ? "  •  Down: Recent & Streaming" : "";
        hint.setText("OK: Open  •  Hold OK: Options  •  Menu: Settings" + showsHint);
        hint.setTextSize(11);
        hint.setTextColor(withAlpha(subtleInk, 150));
        hint.setShadowLayer(dp(4), 0, dp(1), shadowColor);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(18);
        hlp.leftMargin = dp(4);
        homeColumn.addView(hint, hlp);

        // Restore focus to previously selected tile cleanly
        if (lastFocusedPkg != null) {
            View target = homeColumn.findViewWithTag("tile:" + lastFocusedPkg);
            if (target != null) {
                target.post(target::requestFocus);
                return;
            }
        }
        View firstTile = homeColumn.findViewWithTag("first_home_tile");
        if (firstTile != null) {
            firstTile.post(firstTile::requestFocus);
        }
    }

    private void updateSecondRowVisibility(boolean animate) {
        if (secondarySectionContainer == null) return;
        String mode = getShowsRowMode();
        boolean show = "always".equals(mode) || ("on_down".equals(mode) && secondRowRevealed);
        if ("hidden".equals(mode)) {
            secondarySectionContainer.setVisibility(View.GONE);
            return;
        }
        if (animate) {
            if (show) {
                secondarySectionContainer.setVisibility(View.VISIBLE);
                secondarySectionContainer.setAlpha(0f);
                secondarySectionContainer.setTranslationY(dp(18));
                secondarySectionContainer.animate()
                        .alpha(1f).translationY(0f).setDuration(220).setInterpolator(FOCUS_EASE).start();
            } else {
                secondarySectionContainer.animate()
                        .alpha(0f).translationY(dp(16)).setDuration(180)
                        .withEndAction(() -> secondarySectionContainer.setVisibility(View.GONE))
                        .start();
            }
        } else {
            secondarySectionContainer.setVisibility(show ? View.VISIBLE : View.GONE);
            secondarySectionContainer.setAlpha(show ? 1f : 0f);
            secondarySectionContainer.setTranslationY(0f);
        }
    }

    private int getTileWidthPx() {
        String size = getTileSize();
        String style = getIconStyle();
        boolean square = "colour".equals(style);
        if ("compact".equals(size)) return dp(square ? 92 : 144);
        if ("large".equals(size)) return dp(square ? 128 : 208);
        return dp(square ? 108 : 174);
    }

    private int getTileHeightPx() {
        String size = getTileSize();
        String style = getIconStyle();
        boolean square = "colour".equals(style);
        if ("compact".equals(size)) return dp(square ? 92 : 84);
        if ("large".equals(size)) return dp(square ? 128 : 116);
        return dp(square ? 108 : 98);
    }

    private View buildAppsRow(List<AppEntry> entries, boolean isPrimary, boolean appendAllAppsCard, boolean lightInk) {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(14), dp(28), dp(12));
        row.setClipChildren(false);
        row.setClipToPadding(false);

        int tileW = isPrimary ? getTileWidthPx() : Math.round(getTileWidthPx() * 0.88f);
        int tileH = isPrimary ? getTileHeightPx() : Math.round(getTileHeightPx() * 0.88f);
        int gap = dp(14);

        List<View> createdTiles = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            AppEntry app = entries.get(i);
            View tile = createAppTile(app, tileW, tileH, isPrimary, lightInk);
            if (isPrimary && i == 0) {
                tile.setTag("first_home_tile");
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(tileW, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = gap;
            row.addView(tile, lp);
            createdTiles.add(tile);
        }

        if (appendAllAppsCard) {
            View allCard = createAllAppsTile(tileW, tileH, lightInk);
            if (entries.isEmpty()) {
                allCard.setTag("first_home_tile");
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(tileW, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = gap;
            row.addView(allCard, lp);
            createdTiles.add(allCard);
        }

        // Smooth horizontal wrap-around (Plume 1.7 style)
        int count = createdTiles.size();
        for (int i = 0; i < count; i++) {
            View v = createdTiles.get(i);
            v.setId(View.generateViewId());
        }
        for (int i = 0; i < count; i++) {
            View cur = createdTiles.get(i);
            View prev = createdTiles.get((i - 1 + count) % count);
            View next = createdTiles.get((i + 1) % count);
            cur.setNextFocusLeftId(prev.getId());
            cur.setNextFocusRightId(next.getId());
        }

        scroll.addView(row, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private View createAppTile(AppEntry app, int tileW, int tileH, boolean isPrimary, boolean lightInk) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setGravity(Gravity.CENTER_HORIZONTAL);
        wrapper.setFocusable(true);
        wrapper.setClickable(true);
        wrapper.setLongClickable(true);
        wrapper.setClipChildren(false);
        wrapper.setClipToPadding(false);
        wrapper.setTag("tile:" + app.packageName);

        String style = getIconStyle();
        boolean useBanner = ("banner".equals(style) || "mono_banner".equals(style)) && app.banner != null;
        boolean monochrome = "mono_banner".equals(style);
        int radius = dp(16);

        FrameLayout card = new FrameLayout(this);
        card.setClipToOutline(true);
        card.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        card.setBackground(tileSurfaceDrawable(radius, false, lightInk, app.accentColor, useBanner));

        final ImageView artView = new ImageView(this);
        if (useBanner) {
            artView.setImageDrawable(app.banner);
            artView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(artView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            artView.setImageDrawable(app.icon);
            artView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            int iconSize = Math.min(tileH - dp(24), dp(52));
            FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER);
            card.addView(artView, iconLp);
        }

        ColorMatrix monoMatrix = new ColorMatrix();
        monoMatrix.setSaturation(0f);
        ColorFilter monoFilter = new ColorMatrixColorFilter(monoMatrix);
        if (monochrome) {
            artView.setColorFilter(monoFilter);
            artView.setAlpha(0.84f);
        }

        // Specular rim-light overlay on focus
        final View rimView = new View(this);
        rimView.setBackground(rimBorderDrawable(radius, lightInk));
        rimView.setAlpha(0f);
        card.addView(rimView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        wrapper.addView(card, new LinearLayout.LayoutParams(tileW, tileH));

        // App name label underneath (Always / On focus / Never)
        String nameMode = getAppNamesMode();
        final TextView label = new TextView(this);
        label.setText(app.label);
        label.setTextSize(12);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        label.setMarqueeRepeatLimit(-1);
        label.setGravity(Gravity.CENTER);
        label.setTextColor(lightInk ? Color.WHITE : Color.rgb(20, 24, 30));
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        label.setShadowLayer(dp(5), 0, dp(1), lightInk ? Color.argb(140, 0, 0, 0) : Color.argb(80, 255, 255, 255));
        LinearLayout.LayoutParams lblLp = new LinearLayout.LayoutParams(tileW, ViewGroup.LayoutParams.WRAP_CONTENT);
        lblLp.topMargin = dp(7);
        if ("never".equals(nameMode)) {
            label.setVisibility(View.GONE);
        } else if ("focus".equals(nameMode)) {
            label.setAlpha(0f);
        } else {
            label.setAlpha(0.88f);
        }
        wrapper.addView(label, lblLp);

        wrapper.setOnFocusChangeListener((v, focused) -> {
            float rise = focused ? -dp(7) : 0f;
            float scale = focused ? 1.07f : 1f;
            v.animate()
                    .translationY(rise)
                    .scaleX(scale)
                    .scaleY(scale)
                    .setDuration(150)
                    .setInterpolator(FOCUS_EASE)
                    .start();
            card.setElevation(focused ? dp(16) : dp(2));
            card.setBackground(tileSurfaceDrawable(radius, focused, lightInk, app.accentColor, useBanner));
            rimView.animate().alpha(focused ? 1f : 0f).setDuration(140).start();
            if (monochrome) {
                artView.setColorFilter(focused ? null : monoFilter);
                artView.setAlpha(focused ? 1f : 0.84f);
            }
            if ("focus".equals(nameMode)) {
                label.animate().alpha(focused ? 1f : 0f).setDuration(140).start();
            } else if ("always".equals(nameMode)) {
                label.setAlpha(focused ? 1f : 0.80f);
            }
            label.setSelected(focused);
            if (focused) {
                lastFocusedPkg = app.packageName;
                if (isPrimary && focusedBannerCaption != null) {
                    focusedBannerCaption.setText(app.label.toUpperCase(Locale.ROOT));
                }
            }
        });

        wrapper.setOnClickListener(v -> launchApp(app));
        wrapper.setOnLongClickListener(v -> {
            openTileContextMenu(app);
            return true;
        });
        return wrapper;
    }

    private View createAllAppsTile(int tileW, int tileH, boolean lightInk) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setGravity(Gravity.CENTER_HORIZONTAL);
        wrapper.setFocusable(true);
        wrapper.setClickable(true);
        wrapper.setClipChildren(false);
        wrapper.setTag("tile:__all_apps__");

        int radius = dp(16);
        FrameLayout card = new FrameLayout(this);
        card.setBackground(glassPanelDrawable(radius, false, lightInk));

        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setGravity(Gravity.CENTER);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(makeGlyphDrawable("apps", lightInk ? Color.WHITE : Color.rgb(20, 24, 30)));
        inner.addView(icon, new LinearLayout.LayoutParams(dp(26), dp(26)));
        TextView txt = new TextView(this);
        txt.setText("All Apps");
        txt.setTextSize(12);
        txt.setTextColor(lightInk ? Color.WHITE : Color.rgb(20, 24, 30));
        txt.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(6);
        inner.addView(txt, tlp);
        card.addView(inner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final View rimView = new View(this);
        rimView.setBackground(rimBorderDrawable(radius, lightInk));
        rimView.setAlpha(0f);
        card.addView(rimView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        wrapper.addView(card, new LinearLayout.LayoutParams(tileW, tileH));

        wrapper.setOnFocusChangeListener((v, focused) -> {
            v.animate()
                    .translationY(focused ? -dp(7) : 0f)
                    .scaleX(focused ? 1.07f : 1f)
                    .scaleY(focused ? 1.07f : 1f)
                    .setDuration(150)
                    .setInterpolator(FOCUS_EASE)
                    .start();
            card.setElevation(focused ? dp(16) : dp(2));
            card.setBackground(glassPanelDrawable(radius, focused, lightInk));
            rimView.animate().alpha(focused ? 1f : 0f).setDuration(140).start();
            if (focused && focusedBannerCaption != null) {
                focusedBannerCaption.setText("ALL APPS");
            }
        });
        wrapper.setOnClickListener(v -> openAllAppsDrawer());
        return wrapper;
    }

    private View makeTopBarIcon(String glyph, String contentDesc, boolean lightInk, Runnable onClick) {
        FrameLayout btn = new FrameLayout(this);
        btn.setFocusable(true);
        btn.setClickable(true);
        btn.setContentDescription(contentDesc);
        int size = dp(40);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        lp.leftMargin = dp(2);
        lp.rightMargin = dp(2);
        btn.setLayoutParams(lp);

        int normalInk = lightInk ? Color.argb(230, 255, 255, 255) : Color.argb(230, 20, 24, 30);
        int focusBg = lightInk ? Color.argb(235, 255, 255, 255) : Color.rgb(20, 26, 34);
        int focusInk = lightInk ? Color.rgb(12, 18, 26) : Color.WHITE;

        final ImageView iv = new ImageView(this);
        iv.setImageDrawable(makeGlyphDrawable(glyph, normalInk));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        btn.addView(iv, new FrameLayout.LayoutParams(dp(19), dp(19), Gravity.CENTER));

        btn.setOnFocusChangeListener((v, focused) -> {
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(focused ? focusBg : Color.TRANSPARENT);
            v.setBackground(bg);
            iv.setImageDrawable(makeGlyphDrawable(glyph, focused ? focusInk : normalInk));
            v.animate().scaleX(focused ? 1.08f : 1f).scaleY(focused ? 1.08f : 1f).setDuration(120).start();
        });
        btn.setOnClickListener(v -> onClick.run());
        return btn;
    }

    // =========================================================================
    // Glass Surface Drawables (Frosted / Clear / Solid)
    // =========================================================================

    private Drawable glassPanelDrawable(int radiusPx, boolean focused, boolean lightInk) {
        String style = getGlassStyle();
        GradientDrawable fill = new GradientDrawable();
        fill.setShape(GradientDrawable.RECTANGLE);
        fill.setCornerRadius(radiusPx);

        int bg;
        int stroke;
        if ("solid".equals(style)) {
            bg = lightInk
                    ? (focused ? Color.rgb(34, 38, 44) : Color.rgb(18, 20, 24))
                    : (focused ? Color.rgb(255, 255, 255) : Color.rgb(238, 241, 245));
            stroke = lightInk
                    ? Color.argb(focused ? 180 : 48, 255, 255, 255)
                    : Color.argb(focused ? 150 : 40, 20, 24, 30);
        } else if ("clear".equals(style)) {
            bg = lightInk
                    ? Color.argb(focused ? 84 : 42, 255, 255, 255)
                    : Color.argb(focused ? 115 : 68, 255, 255, 255);
            stroke = lightInk
                    ? Color.argb(focused ? 210 : 80, 255, 255, 255)
                    : Color.argb(focused ? 170 : 75, 255, 255, 255);
        } else {
            // Frosted (default)
            bg = lightInk
                    ? Color.argb(focused ? 145 : 108, 20, 28, 40)
                    : Color.argb(focused ? 210 : 172, 245, 248, 252);
            stroke = lightInk
                    ? Color.argb(focused ? 190 : 70, 255, 255, 255)
                    : Color.argb(focused ? 190 : 105, 255, 255, 255);
        }

        fill.setColor(bg);
        fill.setStroke(dp(focused ? 1.5f : 1f), stroke);
        return fill;
    }

    private Drawable tileSurfaceDrawable(int radiusPx, boolean focused, boolean lightInk, int accentColor, boolean hasBanner) {
        if (hasBanner) {
            GradientDrawable base = new GradientDrawable();
            base.setCornerRadius(radiusPx);
            base.setColor(Color.rgb(16, 20, 28));
            return base;
        }
        String style = getGlassStyle();
        int topColor;
        int bottomColor;
        if ("solid".equals(style)) {
            topColor = adjustBrightness(accentColor, focused ? 1.18f : 0.92f);
            bottomColor = adjustBrightness(accentColor, focused ? 0.85f : 0.65f);
        } else if ("clear".equals(style)) {
            topColor = withAlpha(accentColor, focused ? 185 : 115);
            bottomColor = withAlpha(adjustBrightness(accentColor, 0.7f), focused ? 150 : 88);
        } else {
            topColor = withAlpha(accentColor, focused ? 225 : 178);
            bottomColor = withAlpha(adjustBrightness(accentColor, 0.68f), focused ? 215 : 162);
        }
        GradientDrawable grad = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{topColor, bottomColor});
        grad.setCornerRadius(radiusPx);
        grad.setStroke(dp(1), Color.argb(lightInk ? 65 : 85, 255, 255, 255));
        return grad;
    }

    private Drawable rimBorderDrawable(int radiusPx, boolean lightInk) {
        GradientDrawable rim = new GradientDrawable();
        rim.setShape(GradientDrawable.RECTANGLE);
        rim.setCornerRadius(radiusPx);
        rim.setColor(Color.TRANSPARENT);
        rim.setStroke(dp(2.2f), lightInk ? Color.argb(235, 255, 255, 255) : Color.argb(215, 22, 30, 42));

        GradientDrawable sheen = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.argb(45, 255, 255, 255), Color.TRANSPARENT}
        );
        sheen.setCornerRadius(radiusPx);
        return new LayerDrawable(new Drawable[]{sheen, rim});
    }

    // Crisp vector-style Canvas icons (no emoji/font variance across TV ROMs)
    private Drawable makeGlyphDrawable(final String name, final int color) {
        return new Drawable() {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            public void draw(Canvas c) {
                float w = getBounds().width();
                float h = getBounds().height();
                if (w <= 0 || h <= 0) return;
                float s = Math.min(w, h);
                float sw = Math.max(1.8f, s * 0.095f);
                p.setColor(color);
                p.setStrokeWidth(sw);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);

                switch (name) {
                    case "wifi": {
                        p.setStyle(Paint.Style.STROKE);
                        c.drawArc(s * 0.08f, s * 0.22f, s * 0.92f, s * 1.06f, 225, 90, false, p);
                        c.drawArc(s * 0.24f, s * 0.38f, s * 0.76f, s * 0.90f, 225, 90, false, p);
                        p.setStyle(Paint.Style.FILL);
                        c.drawCircle(s * 0.50f, s * 0.74f, s * 0.08f, p);
                        break;
                    }
                    case "inputs": {
                        p.setStyle(Paint.Style.STROKE);
                        c.drawRoundRect(s * 0.14f, s * 0.22f, s * 0.86f, s * 0.72f, s * 0.1f, s * 0.1f, p);
                        Path arrow = new Path();
                        arrow.moveTo(s * 0.30f, s * 0.47f);
                        arrow.lineTo(s * 0.64f, s * 0.47f);
                        arrow.moveTo(s * 0.52f, s * 0.36f);
                        arrow.lineTo(s * 0.64f, s * 0.47f);
                        arrow.lineTo(s * 0.52f, s * 0.58f);
                        c.drawPath(arrow, p);
                        c.drawLine(s * 0.34f, s * 0.84f, s * 0.66f, s * 0.84f, p);
                        break;
                    }
                    case "apps": {
                        p.setStyle(Paint.Style.FILL);
                        float d = s * 0.17f;
                        float r = s * 0.04f;
                        float[] pts = {0.22f, 0.50f, 0.78f};
                        for (float px : pts) {
                            for (float py : pts) {
                                c.drawRoundRect(s * px - d / 2, s * py - d / 2,
                                        s * px + d / 2, s * py + d / 2, r, r, p);
                            }
                        }
                        break;
                    }
                    case "display": {
                        p.setStyle(Paint.Style.STROKE);
                        c.drawCircle(s * 0.5f, s * 0.5f, s * 0.20f, p);
                        for (int i = 0; i < 8; i++) {
                            double a = Math.toRadians(i * 45);
                            c.drawLine(
                                    (float) (s * 0.5 + Math.cos(a) * s * 0.30),
                                    (float) (s * 0.5 + Math.sin(a) * s * 0.30),
                                    (float) (s * 0.5 + Math.cos(a) * s * 0.42),
                                    (float) (s * 0.5 + Math.sin(a) * s * 0.42),
                                    p
                            );
                        }
                        break;
                    }
                    case "settings":
                    default: {
                        p.setStyle(Paint.Style.STROKE);
                        c.drawLine(s * 0.18f, s * 0.30f, s * 0.82f, s * 0.30f, p);
                        c.drawLine(s * 0.18f, s * 0.52f, s * 0.82f, s * 0.52f, p);
                        c.drawLine(s * 0.18f, s * 0.74f, s * 0.82f, s * 0.74f, p);
                        p.setStyle(Paint.Style.FILL);
                        c.drawCircle(s * 0.36f, s * 0.30f, s * 0.085f, p);
                        c.drawCircle(s * 0.64f, s * 0.52f, s * 0.085f, p);
                        c.drawCircle(s * 0.44f, s * 0.74f, s * 0.085f, p);
                        break;
                    }
                }
            }

            @Override public void setAlpha(int alpha) { p.setAlpha(alpha); }
            @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    // =========================================================================
    // Overlays: Glass Settings Panel, All Apps Drawer, Inputs, Tile Menu
    // =========================================================================

    private void showOverlay(View panel, int gravity) {
        showingOverlay = true;
        overlayContainer.removeAllViews();
        overlayContainer.setBackgroundColor(Color.argb(120, 0, 0, 0));
        overlayContainer.setVisibility(View.VISIBLE);
        overlayContainer.setAlpha(0f);
        overlayContainer.setOnClickListener(v -> dismissOverlay());

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                panel.getLayoutParams() != null ? panel.getLayoutParams().width : ViewGroup.LayoutParams.WRAP_CONTENT,
                panel.getLayoutParams() != null ? panel.getLayoutParams().height : ViewGroup.LayoutParams.WRAP_CONTENT,
                gravity
        );
        if (gravity == (Gravity.END | Gravity.CENTER_VERTICAL)) {
            lp.rightMargin = dp(24);
            lp.topMargin = dp(24);
            lp.bottomMargin = dp(24);
        }
        overlayContainer.addView(panel, lp);
        overlayContainer.animate().alpha(1f).setDuration(180).start();
    }

    private void dismissOverlay() {
        showingOverlay = false;
        overlayContainer.animate().alpha(0f).setDuration(140).withEndAction(() -> {
            overlayContainer.removeAllViews();
            overlayContainer.setVisibility(View.GONE);
            renderHome();
        }).start();
    }

    private void openSettingsPanel() {
        boolean lightInk = useLightInk();
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(22), dp(22), dp(22), dp(20));
        panel.setBackground(glassSheetDrawable(dp(22), lightInk));
        panel.setClickable(true);
        panel.setLayoutParams(new FrameLayout.LayoutParams(dp(380), ViewGroup.LayoutParams.MATCH_PARENT));

        int titleInk = lightInk ? Color.WHITE : Color.rgb(16, 20, 26);
        int subInk = lightInk ? Color.argb(180, 210, 222, 236) : Color.argb(180, 50, 58, 70);
        int sectionInk = lightInk ? Color.rgb(122, 228, 220) : Color.rgb(18, 128, 122);

        TextView title = makeText("Stimulus Settings", 22, titleInk, true);
        panel.addView(title);
        TextView subtitle = makeText("Changes apply immediately to your Home screen", 12, subInk, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(2);
        slp.bottomMargin = dp(12);
        panel.addView(subtitle, slp);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);

        // STYLE
        list.addView(settingsSectionLabel("STYLE", sectionInk));
        list.addView(settingsRow("Glass finish", formatGlass(getGlassStyle()), lightInk, () -> {
            String next = cycle(getGlassStyle(), "frosted", "clear", "solid");
            preferences.edit().putString(KEY_GLASS, next).apply();
            renderHome();
            openSettingsPanel();
        }));
        list.addView(settingsRow("Theme", formatTheme(getThemeMode()), lightInk, () -> {
            String next = cycle(getThemeMode(), "auto", "dark", "light");
            preferences.edit().putString(KEY_THEME, next).apply();
            renderHome();
            openSettingsPanel();
        }));
        list.addView(settingsRow("Wallpaper fade", formatFade(getFadeMode()), lightInk, () -> {
            String next = cycle(getFadeMode(), "low", "medium", "off");
            preferences.edit().putString(KEY_FADE, next).apply();
            applyBackdropFades();
            openSettingsPanel();
        }));

        // CLOCK & WEATHER
        list.addView(settingsSectionLabel("CLOCK & WEATHER", sectionInk));
        list.addView(settingsRow("Clock format", isClock24h() ? "24-hour" : "12-hour", lightInk, () -> {
            preferences.edit().putBoolean(KEY_CLOCK_24H, !isClock24h()).apply();
            renderHome();
            openSettingsPanel();
        }));
        String city = preferences.getString(KEY_WEATHER_CITY, "");
        list.addView(settingsRow("Weather city", city.isEmpty() ? "Automatic" : city, lightInk, this::promptWeatherCity));
        list.addView(settingsRow("Refresh wallpaper & weather", "Daily Bing photo", lightInk, () -> {
            Toast.makeText(this, "Refreshing wallpaper and weather…", Toast.LENGTH_SHORT).show();
            maybeRefreshRemoteData(true);
        }));

        // APPS ROW
        list.addView(settingsSectionLabel("APPS ROW", sectionInk));
        list.addView(settingsRow("Tile size", formatSize(getTileSize()), lightInk, () -> {
            String next = cycle(getTileSize(), "compact", "medium", "large");
            preferences.edit().putString(KEY_TILE_SIZE, next).apply();
            renderHome();
            openSettingsPanel();
        }));
        list.addView(settingsRow("Icon style", formatIconStyle(getIconStyle()), lightInk, () -> {
            String next = cycle(getIconStyle(), "banner", "mono_banner", "colour");
            preferences.edit().putString(KEY_ICON_STYLE, next).apply();
            renderHome();
            openSettingsPanel();
        }));
        list.addView(settingsRow("App names", formatAppNames(getAppNamesMode()), lightInk, () -> {
            String next = cycle(getAppNamesMode(), "focus", "always", "never");
            preferences.edit().putString(KEY_APP_NAMES, next).apply();
            renderHome();
            openSettingsPanel();
        }));
        list.addView(settingsRow("Recent & Streaming row", formatShowsRow(getShowsRowMode()), lightInk, () -> {
            String next = cycle(getShowsRowMode(), "on_down", "always", "hidden");
            preferences.edit().putString(KEY_SHOWS_ROW, next).apply();
            secondRowRevealed = "always".equals(next);
            renderHome();
            openSettingsPanel();
        }));
        list.addView(settingsRow("Mobile apps in All Apps", showMobileInAllApps() ? "Shown" : "Hidden", lightInk, () -> {
            preferences.edit().putBoolean(KEY_SHOW_MOBILE, !showMobileInAllApps()).apply();
            openSettingsPanel();
        }));
        Set<String> hidden = getHiddenPackages();
        if (!hidden.isEmpty()) {
            list.addView(settingsRow("Hidden apps", hidden.size() + " hidden (restore)", lightInk, this::openHiddenAppsDialog));
        }

        // TV & SYSTEM
        list.addView(settingsSectionLabel("TV & SYSTEM", sectionInk));
        list.addView(settingsRow("Sources & HDMI inputs", "Switch input", lightInk, this::openInputsDialog));
        list.addView(settingsRow("Default Home app", "Change launcher", lightInk, this::openHomeSettings));
        list.addView(settingsRow("Wi-Fi settings", "Network", lightInk, () -> safeStartSettings(Settings.ACTION_WIFI_SETTINGS)));
        list.addView(settingsRow("Display settings", "Picture", lightInk, () -> safeStartSettings(Settings.ACTION_DISPLAY_SETTINGS)));
        list.addView(settingsRow("Android TV settings", "System", lightInk, () -> safeStartSettings(Settings.ACTION_SETTINGS)));

        scroll.addView(list);
        panel.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView closeBtn = settingsRow("Done", "Back", lightInk, this::dismissOverlay);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(10);
        panel.addView(closeBtn, clp);

        showOverlay(panel, Gravity.END | Gravity.CENTER_VERTICAL);
        list.post(() -> {
            if (list.getChildCount() > 1) list.getChildAt(1).requestFocus();
        });
    }

    private TextView settingsSectionLabel(String text, int color) {
        TextView tv = makeText(text, 10, color, true);
        tv.setLetterSpacing(0.15f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        lp.bottomMargin = dp(5);
        lp.leftMargin = dp(4);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView settingsRow(String label, String value, boolean lightInk, Runnable onClick) {
        TextView row = new TextView(this);
        row.setText(label + "   —   " + value);
        row.setTextSize(13);
        row.setSingleLine(true);
        row.setEllipsize(TextUtils.TruncateAt.END);
        row.setFocusable(true);
        row.setClickable(true);
        row.setPadding(dp(14), dp(11), dp(14), dp(11));

        int normalInk = lightInk ? Color.argb(235, 240, 245, 252) : Color.rgb(20, 24, 30);
        int normalBg = lightInk ? Color.argb(36, 255, 255, 255) : Color.argb(30, 20, 26, 36);
        int focusBg = lightInk ? Color.rgb(245, 248, 252) : Color.rgb(18, 24, 34);
        int focusInk = lightInk ? Color.rgb(14, 20, 28) : Color.WHITE;

        row.setTextColor(normalInk);
        row.setBackground(pillDrawable(dp(12), normalBg, Color.TRANSPARENT));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(5);
        row.setLayoutParams(lp);

        row.setOnFocusChangeListener((v, focused) -> {
            row.setBackground(pillDrawable(dp(12), focused ? focusBg : normalBg, Color.TRANSPARENT));
            row.setTextColor(focused ? focusInk : normalInk);
            row.setTypeface(Typeface.DEFAULT, focused ? Typeface.BOLD : Typeface.NORMAL);
        });
        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    private void openAllAppsDrawer() {
        boolean lightInk = useLightInk();
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(36), dp(26), dp(36), dp(24));
        sheet.setBackground(glassSheetDrawable(dp(0), lightInk));
        sheet.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        sheet.setClickable(true);

        int titleInk = lightInk ? Color.WHITE : Color.rgb(16, 20, 26);
        int subInk = lightInk ? Color.argb(190, 215, 226, 238) : Color.argb(190, 48, 56, 68);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.addView(makeText("All Apps", 24, titleInk, true));
        List<AppEntry> source = showMobileInAllApps() ? allApps : (tvOnlyApps.isEmpty() ? allApps : tvOnlyApps);
        titleCol.addView(makeText(source.size() + " apps  •  OK: Open  •  Hold OK: Options", 12, subInk, false));
        header.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView close = settingsRow("Close", "Back", lightInk, this::dismissOverlay);
        header.addView(close, new LinearLayout.LayoutParams(dp(150), ViewGroup.LayoutParams.WRAP_CONTENT));
        sheet.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);

        int cols = "colour".equals(getIconStyle()) ? 6 : 4;
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(cols);
        grid.setPadding(dp(4), dp(18), dp(4), dp(24));
        grid.setClipChildren(false);
        grid.setClipToPadding(false);

        int screenW = getResources().getDisplayMetrics().widthPixels - dp(84);
        int gap = dp(14);
        int tileW = Math.max(dp(110), (screenW - gap * (cols - 1)) / cols);
        int tileH = "colour".equals(getIconStyle()) ? Math.min(tileW, dp(104)) : Math.round(tileW * 0.56f);

        View first = null;
        for (AppEntry app : source) {
            View tile = createAppTile(app, tileW, tileH, false, lightInk);
            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = tileW;
            glp.setMargins(0, 0, gap, dp(18));
            grid.addView(tile, glp);
            if (first == null) first = tile;
        }

        scroll.addView(grid);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        showOverlay(sheet, Gravity.FILL);
        final View target = first;
        if (target != null) {
            target.post(target::requestFocus);
        }
    }

    private void openTileContextMenu(AppEntry app) {
        List<String> favs = getFavouritePackages();
        boolean isFav = favs.contains(app.packageName);
        int idx = favs.indexOf(app.packageName);
        Set<String> hidden = getHiddenPackages();
        boolean isHidden = hidden.contains(app.packageName);

        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();

        labels.add("Open " + app.label);
        actions.add(() -> launchApp(app));

        labels.add(isFav ? "Remove from Home row" : "Add to Home row");
        actions.add(() -> {
            if (isFav) {
                favs.remove(app.packageName);
            } else {
                favs.add(app.packageName);
            }
            saveFavouritePackages(favs);
            if (!showingOverlay) renderHome();
        });

        if (isFav && idx > 0) {
            labels.add("Move left");
            actions.add(() -> {
                Collections.swap(favs, idx, idx - 1);
                saveFavouritePackages(favs);
                if (!showingOverlay) renderHome();
            });
        }
        if (isFav && idx >= 0 && idx < favs.size() - 1) {
            labels.add("Move right");
            actions.add(() -> {
                Collections.swap(favs, idx, idx + 1);
                saveFavouritePackages(favs);
                if (!showingOverlay) renderHome();
            });
        }

        labels.add(isHidden ? "Unhide app" : "Hide from Home row");
        actions.add(() -> {
            if (isHidden) hidden.remove(app.packageName);
            else hidden.add(app.packageName);
            saveHiddenPackages(hidden);
            if (!showingOverlay) renderHome();
        });

        labels.add("App info");
        actions.add(() -> {
            try {
                Intent info = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + app.packageName));
                startActivity(info);
            } catch (Throwable t) {
                Toast.makeText(this, "App info unavailable", Toast.LENGTH_SHORT).show();
            }
        });

        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(app.label)
                .setItems(labels.toArray(new String[0]), (d, which) -> actions.get(which).run())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openHiddenAppsDialog() {
        Set<String> hidden = getHiddenPackages();
        if (hidden.isEmpty()) return;
        List<String> list = new ArrayList<>(hidden);
        String[] names = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            AppEntry e = findApp(list.get(i));
            names[i] = e != null ? e.label : list.get(i);
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Restore Hidden App")
                .setItems(names, (d, which) -> {
                    hidden.remove(list.get(which));
                    saveHiddenPackages(hidden);
                    Toast.makeText(this, "Restored " + names[which], Toast.LENGTH_SHORT).show();
                    if (showingOverlay) openSettingsPanel();
                    else renderHome();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void openInputsDialog() {
        List<String> labels = new ArrayList<>();
        List<String> inputIds = new ArrayList<>();
        try {
            TvInputManager tim = (TvInputManager) getSystemService(Context.TV_INPUT_SERVICE);
            if (tim != null) {
                for (TvInputInfo info : tim.getTvInputList()) {
                    if (info.isPassthroughInput()) {
                        CharSequence l = info.loadLabel(this);
                        String custom = info.loadCustomLabel(this) != null
                                ? info.loadCustomLabel(this).toString() : "";
                        String display = !custom.isEmpty() ? custom : (l != null ? l.toString() : info.getId());
                        labels.add(display);
                        inputIds.add(info.getId());
                    }
                }
            }
        } catch (Throwable ignored) {
        }

        if (labels.isEmpty()) {
            safeStartSettings(Settings.ACTION_SETTINGS);
            Toast.makeText(this, "No switchable HDMI/TV inputs exposed by firmware", Toast.LENGTH_SHORT).show();
            return;
        }

        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Sources & HDMI Inputs")
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    try {
                        Uri uri = TvContract.buildChannelUriForPassthroughInput(inputIds.get(which));
                        Intent i = new Intent(Intent.ACTION_VIEW, uri);
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(i);
                    } catch (Throwable t) {
                        Toast.makeText(this, "Unable to switch to " + labels.get(which), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void openHomeSettings() {
        String[] candidates = {
                Settings.ACTION_HOME_SETTINGS,
                Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,
                Settings.ACTION_SETTINGS
        };
        for (String action : candidates) {
            try {
                Intent i = new Intent(action);
                startActivity(i);
                return;
            } catch (Throwable ignored) {
            }
        }
        Toast.makeText(this, "Home app settings unavailable on this TV", Toast.LENGTH_SHORT).show();
    }

    private void promptWeatherCity() {
        EditText input = new EditText(this);
        input.setHint("e.g. Mumbai, Delhi, London (blank = auto)");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setText(preferences.getString(KEY_WEATHER_CITY, ""));
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Weather City")
                .setView(input)
                .setPositiveButton("Save", (d, w) -> {
                    String city = input.getText().toString().trim();
                    preferences.edit()
                            .putString(KEY_WEATHER_CITY, city)
                            .putLong(KEY_WEATHER_TIME, 0L)
                            .apply();
                    maybeRefreshRemoteData(true);
                    if (showingOverlay) openSettingsPanel();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private Drawable glassSheetDrawable(int radiusPx, boolean lightInk) {
        String style = getGlassStyle();
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(radiusPx);
        int bg;
        if ("solid".equals(style)) {
            bg = lightInk ? Color.rgb(12, 14, 18) : Color.rgb(245, 247, 250);
        } else if ("clear".equals(style)) {
            bg = lightInk ? Color.argb(195, 14, 20, 30) : Color.argb(215, 244, 248, 252);
        } else {
            bg = lightInk ? Color.argb(228, 16, 23, 34) : Color.argb(232, 244, 247, 252);
        }
        d.setColor(bg);
        d.setStroke(dp(1), Color.argb(lightInk ? 58 : 80, 255, 255, 255));
        return d;
    }

    private Drawable pillDrawable(int radiusPx, int fill, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(radiusPx);
        d.setColor(fill);
        if (stroke != Color.TRANSPARENT) d.setStroke(dp(1), stroke);
        return d;
    }

    // =========================================================================
    // Wallpaper & Weather (TTL cached, safe streams, adaptive luminance)
    // =========================================================================

    private void loadCachedWallpaperAsync() {
        File file = new File(getFilesDir(), WALLPAPER_FILE);
        if (!file.exists()) return;
        io.execute(() -> {
            try (FileInputStream in = new FileInputStream(file)) {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = 1;
                opts.inPreferredConfig = Bitmap.Config.RGB_565;
                Bitmap bmp = BitmapFactory.decodeStream(in, null, opts);
                if (bmp != null && !destroyed) {
                    boolean bright = isTopRegionBright(bmp);
                    runOnUiThread(() -> applyWallpaperBitmap(bmp, bright));
                }
            } catch (Throwable ignored) {
            }
        });
    }

    private void maybeRefreshRemoteData(boolean force) {
        long now = System.currentTimeMillis();
        long wpAge = now - preferences.getLong(KEY_WALLPAPER_TIME, 0L);
        long wxAge = now - preferences.getLong(KEY_WEATHER_TIME, 0L);
        File wpFile = new File(getFilesDir(), WALLPAPER_FILE);
        boolean needWallpaper = force || !wpFile.exists() || wpAge > WALLPAPER_TTL_MS;
        boolean needWeather = force || wxAge > WEATHER_TTL_MS;
        if (!needWallpaper && !needWeather) return;

        io.execute(() -> {
            if (needWallpaper && !destroyed) fetchDailyWallpaper();
            if (needWeather && !destroyed) fetchWeather();
        });
    }

    private void fetchDailyWallpaper() {
        HttpURLConnection conn = null;
        HttpURLConnection imgConn = null;
        try {
            URL metaUrl = new URL("https://www.bing.com/HPImageArchive.aspx?format=js&idx=0&n=1&mkt=en-US");
            conn = (HttpURLConnection) metaUrl.openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            if (conn.getResponseCode() < 200 || conn.getResponseCode() >= 300) return;

            String jsonText;
            try (InputStream in = conn.getInputStream()) {
                jsonText = readStreamSafely(in);
            }
            if (jsonText.isEmpty()) return;

            JSONObject root = new JSONObject(jsonText);
            JSONArray images = root.optJSONArray("images");
            if (images == null || images.length() == 0) return;

            String relUrl = images.getJSONObject(0).optString("url", "");
            if (relUrl.isEmpty()) return;
            String fullUrl = relUrl.startsWith("http") ? relUrl : "https://www.bing.com" + relUrl;

            imgConn = (HttpURLConnection) new URL(fullUrl).openConnection();
            imgConn.setConnectTimeout(8000);
            imgConn.setReadTimeout(8000);
            if (imgConn.getResponseCode() < 200 || imgConn.getResponseCode() >= 300) return;

            Bitmap bmp;
            try (InputStream imgIn = imgConn.getInputStream()) {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inPreferredConfig = Bitmap.Config.RGB_565;
                bmp = BitmapFactory.decodeStream(imgIn, null, opts);
            }
            if (bmp == null) return;

            File outFile = new File(getFilesDir(), WALLPAPER_FILE);
            try (FileOutputStream out = new FileOutputStream(outFile)) {
                bmp.compress(Bitmap.CompressFormat.JPEG, 88, out);
            }
            preferences.edit().putLong(KEY_WALLPAPER_TIME, System.currentTimeMillis()).apply();

            boolean bright = isTopRegionBright(bmp);
            if (!destroyed) {
                runOnUiThread(() -> applyWallpaperBitmap(bmp, bright));
            }
        } catch (Throwable ignored) {
        } finally {
            if (imgConn != null) imgConn.disconnect();
            if (conn != null) conn.disconnect();
        }
    }

    private void applyWallpaperBitmap(Bitmap bmp, boolean bright) {
        if (destroyed || isFinishing() || isDestroyed() || wallpaperView == null) return;
        boolean luminanceChanged = (bright != wallpaperIsBright);
        wallpaperIsBright = bright;
        currentWallpaper = bmp;
        wallpaperView.setImageBitmap(bmp);
        applyBackdropFades();
        if (luminanceChanged && "auto".equals(getThemeMode()) && !showingOverlay) {
            renderHome();
        }
    }

    private boolean isTopRegionBright(Bitmap bmp) {
        try {
            int w = bmp.getWidth();
            int h = Math.max(1, bmp.getHeight() / 3);
            int stepX = Math.max(1, w / 20);
            int stepY = Math.max(1, h / 12);
            double sum = 0;
            int count = 0;
            for (int y = 0; y < h; y += stepY) {
                for (int x = 0; x < w; x += stepX) {
                    int px = bmp.getPixel(x, y);
                    double lum = 0.2126 * Color.red(px) + 0.7152 * Color.green(px) + 0.0722 * Color.blue(px);
                    sum += lum;
                    count++;
                }
            }
            return count > 0 && (sum / count) > 165.0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void fetchWeather() {
        try {
            String customCity = preferences.getString(KEY_WEATHER_CITY, "").trim();
            double lat = Double.NaN;
            double lon = Double.NaN;
            String city = customCity;

            if (!customCity.isEmpty()) {
                String geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name="
                        + URLEncoder.encode(customCity, "UTF-8") + "&count=1";
                String geoBody = httpGet(geoUrl);
                if (!geoBody.isEmpty()) {
                    JSONArray results = new JSONObject(geoBody).optJSONArray("results");
                    if (results != null && results.length() > 0) {
                        JSONObject first = results.getJSONObject(0);
                        lat = first.optDouble("latitude", Double.NaN);
                        lon = first.optDouble("longitude", Double.NaN);
                        city = first.optString("name", customCity);
                    }
                }
            } else {
                String locBody = httpGet("https://ipwho.is/");
                if (!locBody.isEmpty()) {
                    JSONObject place = new JSONObject(locBody);
                    lat = place.optDouble("latitude", Double.NaN);
                    lon = place.optDouble("longitude", Double.NaN);
                    city = place.optString("city", "");
                }
            }

            if (Double.isNaN(lat) || Double.isNaN(lon)) return;

            String wxUrl = "https://api.open-meteo.com/v1/forecast?latitude=" + lat
                    + "&longitude=" + lon + "&current=temperature_2m,weather_code&timezone=auto";
            String wxBody = httpGet(wxUrl);
            if (wxBody.isEmpty()) return;

            JSONObject current = new JSONObject(wxBody).optJSONObject("current");
            if (current == null) return;

            int code = current.optInt("weather_code", -1);
            long temp = Math.round(current.optDouble("temperature_2m", 0));
            String condition = weatherDescription(code);
            String glyph = weatherGlyph(code);
            String summary = glyph + " " + temp + "°"
                    + (condition.isEmpty() ? "" : " " + condition)
                    + (city.isEmpty() ? "" : " · " + city);

            preferences.edit()
                    .putString(KEY_WEATHER_CACHE, summary)
                    .putLong(KEY_WEATHER_TIME, System.currentTimeMillis())
                    .apply();

            if (!destroyed) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed() && weatherLineView != null) {
                        weatherLineView.setText("   •   " + summary);
                    }
                });
            }
        } catch (Throwable ignored) {
            // Keep previously cached weather text instead of blanking or flashing errors.
        }
    }

    private String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return "";
            try (InputStream in = conn.getInputStream()) {
                return readStreamSafely(in);
            }
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private String readStreamSafely(InputStream stream) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int read;
        while ((read = stream.read(buf)) != -1) {
            out.write(buf, 0, read);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private String weatherGlyph(int code) {
        if (code == 0) return "☀";
        if (code == 1 || code == 2) return "⛅";
        if (code == 3) return "☁";
        if (code == 45 || code == 48) return "〰";
        if (code >= 51 && code <= 67) return "🌧";
        if (code >= 71 && code <= 77) return "❄";
        if (code >= 80 && code <= 82) return "🌦";
        if (code >= 95) return "⛈";
        return "°";
    }

    private String weatherDescription(int code) {
        if (code == 0) return "Clear";
        if (code == 1 || code == 2) return "Partly cloudy";
        if (code == 3) return "Cloudy";
        if (code == 45 || code == 48) return "Fog";
        if (code >= 51 && code <= 67) return "Rain";
        if (code >= 71 && code <= 77) return "Snow";
        if (code >= 80 && code <= 82) return "Showers";
        if (code >= 95) return "Storm";
        return "";
    }

    // =========================================================================
    // Launching & Utilities
    // =========================================================================

    private void launchApp(AppEntry app) {
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(app.launchCategory);
        intent.setComponent(new ComponentName(app.packageName, app.activityName));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(intent);
        } catch (Throwable explicitFailure) {
            Intent fallback = getPackageManager().getLaunchIntentForPackage(app.packageName);
            if (fallback == null) {
                Toast.makeText(this, "No launch activity for " + app.label, Toast.LENGTH_SHORT).show();
                return;
            }
            fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(fallback);
            } catch (Throwable fallbackFailure) {
                Toast.makeText(this, "Unable to open " + app.label, Toast.LENGTH_SHORT).show();
                return;
            }
        }
        recentPackages.remove(app.packageName);
        recentPackages.add(0, app.packageName);
        while (recentPackages.size() > 12) recentPackages.remove(recentPackages.size() - 1);
        preferences.edit().putString(KEY_RECENT, join(recentPackages)).apply();
    }

    private void safeStartSettings(String action) {
        try {
            startActivity(new Intent(action));
        } catch (Throwable t) {
            Toast.makeText(this, "This setting is unavailable on this TV.", Toast.LENGTH_SHORT).show();
        }
    }

    private List<AppEntry> resolveApps(List<String> pkgs, Set<String> hidden) {
        Map<String, AppEntry> map = new HashMap<>();
        for (AppEntry a : allApps) map.put(a.packageName, a);
        List<AppEntry> out = new ArrayList<>();
        for (String pkg : pkgs) {
            if (hidden.contains(pkg)) continue;
            AppEntry e = map.get(pkg);
            if (e != null) out.add(e);
        }
        return out;
    }

    private List<AppEntry> filterVisible(List<AppEntry> source, Set<String> hidden, int limit) {
        List<AppEntry> out = new ArrayList<>();
        for (AppEntry a : source) {
            if (!hidden.contains(a.packageName)) out.add(a);
            if (out.size() >= limit) break;
        }
        return out;
    }

    private List<AppEntry> mergeUnique(List<AppEntry> a, List<AppEntry> b, int limit) {
        List<AppEntry> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (AppEntry e : a) {
            if (seen.add(e.packageName)) out.add(e);
            if (out.size() >= limit) return out;
        }
        for (AppEntry e : b) {
            if (seen.add(e.packageName)) out.add(e);
            if (out.size() >= limit) return out;
        }
        return out;
    }

    private AppEntry findApp(String pkg) {
        for (AppEntry a : allApps) if (a.packageName.equals(pkg)) return a;
        return null;
    }

    private boolean isStreamingPackage(String p) {
        String s = p.toLowerCase(Locale.ROOT);
        return s.contains("youtube") || s.contains("netflix") || s.contains("primevideo")
                || s.contains("amazonvideo") || s.contains("disney") || s.contains("hotstar")
                || s.contains("zee5") || s.contains("sonyliv") || s.contains("jiotv")
                || s.contains("jiocinema") || s.contains("spotify") || s.contains("plex")
                || s.contains("kodi") || s.contains("stremio");
    }

    private TextView makeText(String value, int sp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(value);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return tv;
    }

    private String join(List<String> items) {
        StringBuilder sb = new StringBuilder();
        for (String s : items) {
            if (sb.length() > 0) sb.append('|');
            sb.append(s);
        }
        return sb.toString();
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private int withAlpha(int color, int alpha) {
        return Color.argb(Math.max(0, Math.min(255, alpha)),
                Color.red(color), Color.green(color), Color.blue(color));
    }

    private int adjustBrightness(int color, float factor) {
        int r = Math.min(255, Math.round(Color.red(color) * factor));
        int g = Math.min(255, Math.round(Color.green(color) * factor));
        int b = Math.min(255, Math.round(Color.blue(color) * factor));
        return Color.rgb(r, g, b);
    }

    private String cycle(String current, String... values) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(current)) return values[(i + 1) % values.length];
        }
        return values[0];
    }

    private String formatGlass(String s) {
        if ("clear".equals(s)) return "Clear Glass";
        if ("solid".equals(s)) return "Solid";
        return "Frosted Glass";
    }

    private String formatTheme(String s) {
        if ("dark".equals(s)) return "Dark";
        if ("light".equals(s)) return "Light";
        return "Auto (wallpaper)";
    }

    private String formatFade(String s) {
        if ("off".equals(s)) return "Off";
        if ("medium".equals(s)) return "Medium";
        return "Low";
    }

    private String formatSize(String s) {
        if ("compact".equals(s)) return "Compact";
        if ("large".equals(s)) return "Large";
        return "Medium";
    }

    private String formatIconStyle(String s) {
        if ("mono_banner".equals(s)) return "Monochrome Banner";
        if ("colour".equals(s)) return "Colour Icons";
        return "Banner";
    }

    private String formatAppNames(String s) {
        if ("always".equals(s)) return "Always";
        if ("never".equals(s)) return "Never";
        return "On focus";
    }

    private String formatShowsRow(String s) {
        if ("always".equals(s)) return "Always";
        if ("hidden".equals(s)) return "Hidden";
        return "On Down";
    }
}
