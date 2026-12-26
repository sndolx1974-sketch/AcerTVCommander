package com.smarttvpilot.tv;

import android.app.Activity;
import android.content.Intent;
import android.content.ComponentName;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.TextClock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class MainActivity extends Activity {
    private static final int BG = Color.rgb(8, 15, 29);
    private static final int PANEL = Color.rgb(20, 32, 52);
    private static final int ACCENT = Color.rgb(89, 218, 207);
    private static final String PREFS = "stimulus_home";
    private final List<AppEntry> apps = new ArrayList<>();
    private final List<String> recent = new ArrayList<>();
    private LinearLayout content;
    private SharedPreferences preferences;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private TextView weatherText;
    private ScrollView pageView;

    private static final class AppEntry {
        final String label, packageName, activityName, launchCategory;
        final android.graphics.drawable.Drawable icon;
        AppEntry(String label, String packageName, String activityName, String launchCategory,
                 android.graphics.drawable.Drawable icon) {
            this.label = label; this.packageName = packageName; this.activityName = activityName;
            this.launchCategory = launchCategory; this.icon = icon;
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        preferences = getSharedPreferences(PREFS, MODE_PRIVATE);
        String saved = preferences.getString("recent", "");
        if (!saved.isEmpty()) Collections.addAll(recent, saved.split("\\|"));
        loadApps();
        render();
    }

    @Override protected void onResume() {
        super.onResume();
        if (preferences != null) { loadApps(); render(); }
    }

    private void loadApps() {
        apps.clear();
        PackageManager pm = getPackageManager();
        Set<String> seen = new HashSet<>();
        Intent leanback = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        addResolved(pm, leanback, seen);
        Intent mobile = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        addResolved(pm, mobile, seen);
        apps.sort(Comparator.comparing(a -> a.label.toLowerCase()));
    }

    private void addResolved(PackageManager pm, Intent query, Set<String> seen) {
        for (ResolveInfo ri : pm.queryIntentActivities(query, 0)) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || !seen.add(pkg)) continue;
            CharSequence label = ri.loadLabel(pm);
            apps.add(new AppEntry(label == null ? pkg : label.toString(), pkg,
                    ri.activityInfo.name, query.hasCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                    ? Intent.CATEGORY_LEANBACK_LAUNCHER : Intent.CATEGORY_LAUNCHER, ri.loadIcon(pm)));
        }
    }

    private void render() {
        ScrollView page = new ScrollView(this);
        page.setFillViewport(true);
        GradientDrawable scenicBackdrop = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(13, 38, 57), Color.rgb(9, 22, 40), BG});
        page.setBackground(scenicBackdrop);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(42), dp(26), dp(42), dp(38));
        page.addView(content);
        pageView = page;
        setContentView(page);
        loadCachedWallpaper();
        refreshWallpaperAndWeather();

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout clockBlock = new LinearLayout(this);
        clockBlock.setOrientation(LinearLayout.VERTICAL);
        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("h:mm");
        clock.setFormat24Hour("HH:mm");
        clock.setTextSize(34);
        clock.setTextColor(Color.WHITE);
        clock.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEEE, d MMMM");
        date.setFormat24Hour("EEEE, d MMMM");
        date.setTextSize(12);
        date.setTextColor(Color.rgb(185, 204, 218));
        clockBlock.addView(clock);
        clockBlock.addView(date);
        weatherText = text("Checking weather…", 12, Color.rgb(35, 43, 55), false);
        clockBlock.addView(weatherText);
        header.addView(clockBlock, new LinearLayout.LayoutParams(0, dp(64), 1));
        LinearLayout topActions = new LinearLayout(this);
        topActions.setGravity(Gravity.CENTER_VERTICAL);
        String[] glyphs = {"⌁", "↪", "▦", "⚙", "☷"};
        String[] names = {"Wi-Fi settings", "Return to previous Home", "All apps", "Android settings", "Display adjustments"};
        for (int i = 0; i < glyphs.length; i++) {
            final int action = i;
            TextView control = text(glyphs[i], 21, Color.WHITE, true);
            control.setGravity(Gravity.CENTER);
            control.setFocusable(true);
            control.setContentDescription(names[i]);
            control.setBackground(card(Color.argb(45, 10, 20, 32)));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dp(40), dp(40));
            cp.setMargins(dp(4), 0, 0, 0);
            topActions.addView(control, cp);
            control.setOnFocusChangeListener((v, focused) -> {
                v.setBackground(card(focused ? ACCENT : Color.argb(45, 10, 20, 32)));
                ((TextView) v).setTextColor(focused ? BG : Color.WHITE);
            });
            control.setOnClickListener(v -> handleTopAction(action));
        }
        header.addView(topActions);
        content.addView(header);



        List<AppEntry> favourites = getFavourites();
        if (!favourites.isEmpty()) section("FAVOURITES", favourites);

        List<AppEntry> recents = entriesFor(recent, 8);
        List<AppEntry> streaming = new ArrayList<>();
        for (AppEntry a : apps) if (isStreaming(a.packageName)) streaming.add(a);
        if (!recents.isEmpty()) section("RECENTLY OPENED", recents);
        if (!streaming.isEmpty()) section("CONTINUE WATCHING", recents.isEmpty() ? streaming : mergeUnique(recents, streaming));
        section("ALL APPS", apps);
        TextView footer = text("OK: open   •   Long-press an app: add or remove favourite", 11,
                Color.rgb(180, 194, 210), false);
        footer.setPadding(0, dp(26), 0, 0);
        content.addView(footer);
    }

    private List<AppEntry> mergeUnique(List<AppEntry> a, List<AppEntry> b) {
        List<AppEntry> out = new ArrayList<>(a);
        for (AppEntry e : b) if (!contains(out, e.packageName)) out.add(e);
        return out;
    }
    private boolean contains(List<AppEntry> list, String pkg) {
        for (AppEntry e : list) if (e.packageName.equals(pkg)) return true;
        return false;
    }
    private List<AppEntry> entriesFor(List<String> packages, int limit) {
        List<AppEntry> out = new ArrayList<>();
        for (String pkg : packages) { AppEntry e = find(pkg); if (e != null) out.add(e); if (out.size() == limit) break; }
        return out;
    }
    private AppEntry find(String pkg) {
        for (AppEntry a : apps) if (a.packageName.equals(pkg)) return a;
        return null;
    }
    private boolean isStreaming(String p) {
        String s = p.toLowerCase();
        return s.contains("youtube") || s.contains("netflix") || s.contains("primevideo")
                || s.contains("amazonvideo") || s.contains("disney") || s.contains("hotstar")
                || s.contains("zee5") || s.contains("sonyliv") || s.contains("jiotv")
                || s.contains("spotify") || s.contains("plex") || s.contains("kodi");
    }

    private void section(String title, List<AppEntry> entries) {
        if (entries.isEmpty()) return;
        TextView heading = text(title, 13, ACCENT, true);
        heading.setLetterSpacing(0.12f);
        heading.setPadding(0, dp(28), 0, dp(11));
        content.addView(heading);
        HorizontalScrollView horizontal = new HorizontalScrollView(this);
        horizontal.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (AppEntry entry : entries) row.addView(appTile(entry, true));
        row.setPadding(0, 0, dp(24), 0);
        horizontal.addView(row);
        content.addView(horizontal);
    }

    private View appTile(AppEntry app, boolean compact) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setFocusable(true);
        tile.setFocusableInTouchMode(true);
        tile.setPadding(dp(9), dp(12), dp(9), dp(10));
        tile.setBackground(card(PANEL));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(compact ? dp(132) : dp(142),
                compact ? dp(118) : dp(128));
        lp.setMargins(0, 0, dp(12), 0);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(app.icon);
        tile.addView(icon, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView label = text(app.label, 12, Color.WHITE, true);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(2);
        label.setPadding(0, dp(7), 0, 0);
        tile.addView(label);
        tile.setOnFocusChangeListener((v, focused) -> {
            v.animate().scaleX(focused ? 1.07f : 1f).scaleY(focused ? 1.07f : 1f).setDuration(120).start();
            v.setBackground(card(focused ? Color.rgb(38, 65, 83) : PANEL));
        });
        tile.setOnClickListener(v -> launch(app));
        tile.setOnLongClickListener(v -> { toggleFavourite(app); return true; });
        return tile;
    }


    private String readResponse(java.io.InputStream stream) {
        return new java.util.Scanner(stream, "UTF-8").useDelimiter("\\A").next();
    }


    private void handleTopAction(int action) {
        try {
            if (action == 0) {
                startActivity(new Intent(android.provider.Settings.ACTION_WIFI_SETTINGS));
            } else if (action == 1) {
                Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
                home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(home);
            } else if (action == 2) {
                pageView.smoothScrollTo(0, content.getHeight());
            } else if (action == 3) {
                showStimulusSettings();
            } else {
                startActivity(new Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS));
            }
        } catch (Exception e) {
            android.widget.Toast.makeText(this, "This control is unavailable on this TV.",
                    android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private void loadCachedWallpaper() {
        File file = new File(getFilesDir(), "stimulus-wallpaper.jpg");
        if (!file.exists()) return;
        io.execute(() -> {
            try (FileInputStream in = new FileInputStream(file)) {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = 2;
                Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
                if (bitmap != null) runOnUiThread(() -> applyWallpaper(bitmap));
            } catch (Exception ignored) { }
        });
    }

    private void refreshWallpaperAndWeather() {
        io.execute(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(
                        "https://www.bing.com/HPImageArchive.aspx?format=js&idx=0&n=1&mkt=en-US").openConnection();
                c.setConnectTimeout(5000); c.setReadTimeout(5000);
                JSONObject root = new JSONObject(readResponse(c.getInputStream()));
                c.disconnect();
                JSONArray images = root.optJSONArray("images");
                if (images != null && images.length() > 0) {
                    String imageUrl = "https://www.bing.com" + images.getJSONObject(0).optString("url");
                    HttpURLConnection img = (HttpURLConnection) new URL(imageUrl).openConnection();
                    img.setConnectTimeout(7000); img.setReadTimeout(7000);
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inSampleSize = 2;
                    Bitmap bitmap = BitmapFactory.decodeStream(img.getInputStream(), null, opts);
                    img.disconnect();
                    if (bitmap != null) {
                        File file = new File(getFilesDir(), "stimulus-wallpaper.jpg");
                        try (FileOutputStream out = new FileOutputStream(file)) {
                            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out);
                        }
                        runOnUiThread(() -> applyWallpaper(bitmap));
                    }
                }
            } catch (Exception ignored) { }
            refreshWeather();
        });
    }

    private void applyWallpaper(Bitmap bitmap) {
        if (pageView == null || bitmap == null) return;
        pageView.setBackground(new BitmapDrawable(getResources(), bitmap));
        content.setBackgroundColor(Color.argb(62, 5, 12, 25));
    }

    private void refreshWeather() {
        try {
            HttpURLConnection loc = (HttpURLConnection) new URL("https://ipwho.is/").openConnection();
            loc.setConnectTimeout(5000); loc.setReadTimeout(5000);
            JSONObject place = new JSONObject(readResponse(loc.getInputStream()));
            loc.disconnect();
            double lat = place.optDouble("latitude", Double.NaN);
            double lon = place.optDouble("longitude", Double.NaN);
            String city = place.optString("city", "");
            if (Double.isNaN(lat) || Double.isNaN(lon)) return;
            String endpoint = "https://api.open-meteo.com/v1/forecast?latitude=" + lat
                    + "&longitude=" + lon + "&current=temperature_2m,weather_code&timezone=auto";
            HttpURLConnection weather = (HttpURLConnection) new URL(endpoint).openConnection();
            weather.setConnectTimeout(5000); weather.setReadTimeout(5000);
            JSONObject current = new JSONObject(readResponse(weather.getInputStream())).optJSONObject("current");
            weather.disconnect();
            if (current != null) {
                int code = current.optInt("weather_code", -1);
                String condition = weatherDescription(code);
                String value = (city.isEmpty() ? "" : city + "  •  ")
                        + Math.round(current.optDouble("temperature_2m")) + "°"
                        + (condition.isEmpty() ? "" : "  •  " + condition);
                runOnUiThread(() -> { if (weatherText != null) weatherText.setText(value); });
            }
        } catch (Exception ignored) {
            runOnUiThread(() -> { if (weatherText != null) weatherText.setText("Weather unavailable"); });
        }
    }

    private String weatherDescription(int code) {
        if (code == 0) return "Clear";
        if (code == 1 || code == 2) return "Partly cloudy";
        if (code == 3) return "Cloudy";
        if (code == 45 || code == 48) return "Fog";
        if (code >= 51 && code <= 67) return "Drizzle / rain";
        if (code >= 71 && code <= 77) return "Snow";
        if (code >= 80 && code <= 82) return "Showers";
        if (code >= 95) return "Thunderstorm";
        return "";
    }

    private List<AppEntry> getFavourites() {
        List<String> saved = new ArrayList<>();
        String raw = preferences.getString("favourites", "");
        if (!raw.isEmpty()) Collections.addAll(saved, raw.split("\\|"));
        List<AppEntry> result = entriesFor(saved, 4);
        if (result.isEmpty() && !apps.isEmpty()) {
            String[] preferred = {"youtube", "netflix", "primevideo", "amazonvideo", "disney", "hotstar", "zee5", "sonyliv"};
            for (String hint : preferred) {
                for (AppEntry app : apps) {
                    if (app.packageName.toLowerCase().contains(hint) && !contains(result, app.packageName)) result.add(app);
                    if (result.size() == 4) break;
                }
                if (result.size() == 4) break;
            }
            for (AppEntry app : apps) {
                if (result.size() == 4) break;
                if (!contains(result, app.packageName)) result.add(app);
            }
            List<String> packages = new ArrayList<>();
            for (AppEntry app : result) packages.add(app.packageName);
            preferences.edit().putString("favourites", join(packages)).apply();
        }
        return result;
    }

    private void showStimulusSettings() {
        String[] options = {"Refresh scenic wallpaper", "Refresh weather and location",
                "Open Android TV settings", "Open display settings"};
        new android.app.AlertDialog.Builder(this)
                .setTitle("Stimulus Settings")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) refreshWallpaperAndWeather();
                    else if (which == 1) io.execute(this::refreshWeather);
                    else if (which == 2) startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));
                    else startActivity(new Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS));
                })
                .setNegativeButton("Close", null)
                .show();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }

    private void launch(AppEntry app) {
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(app.launchCategory);
        intent.setComponent(new ComponentName(app.packageName, app.activityName));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(intent);
        } catch (Exception explicitLaunchFailure) {
            // Some TV apps expose a package launch intent that differs from the
            // activity returned by launcher discovery. Try Android's package fallback.
            Intent fallback = getPackageManager().getLaunchIntentForPackage(app.packageName);
            if (fallback == null) {
                android.widget.Toast.makeText(this, "This app does not expose a launch activity.",
                        android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(fallback);
            } catch (Exception fallbackFailure) {
                android.widget.Toast.makeText(this, "Unable to open " + app.label,
                        android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
        }
        recent.remove(app.packageName);
        recent.add(0, app.packageName);
        while (recent.size() > 12) recent.remove(recent.size() - 1);
        preferences.edit().putString("recent", join(recent)).apply();
    }

    private void toggleFavourite(AppEntry app) {
        List<String> fav = new ArrayList<>();
        String saved = preferences.getString("favourites", "");
        if (!saved.isEmpty()) Collections.addAll(fav, saved.split("\\|"));
        if (fav.contains(app.packageName)) fav.remove(app.packageName);
        else if (fav.size() < 8) fav.add(app.packageName);
        preferences.edit().putString("favourites", join(fav)).apply();
        render();
    }
    private String join(List<String> values) {
        StringBuilder out = new StringBuilder();
        for (String value : values) { if (out.length() > 0) out.append('|'); out.append(value); }
        return out.toString();
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(value); v.setTextSize(size); v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return v;
    }
    private GradientDrawable card(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(15));
        d.setStroke(dp(1), Color.argb(30, 210, 230, 255));
        return d;
    }
    private int dp(float value) { return (int)(value * getResources().getDisplayMetrics().density + 0.5f); }
}
