package com.aurora.screensaver;

import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * The whole screensaver surface: clock, weather card and photo slideshow.
 *
 * It is shared by {@link MainActivity} (interactive) and
 * {@link AuroraDreamService} (Daydream / system screen saver, non-interactive).
 */
public final class ScreensaverView extends FrameLayout {

    public static final int REQUEST_FOLDER = 1001;

    private static final long WEATHER_REFRESH_MS = 15L * 60L * 1000L;
    private static final Locale INDONESIAN = new Locale("id", "ID");

    private static final int COLOR_TEXT = 0xFFF5F9FF;
    private static final int COLOR_MUTED = 0xFF93A4BA;
    private static final int COLOR_ACCENT = 0xFF7FB2FF;

    private final boolean interactive;
    private final SharedPreferences prefs;

    private FrameLayout overlay;
    private ImageView photoA;
    private ImageView photoB;
    private TextView clockView;
    private TextView secondsView;
    private TextView dateView;
    private TextView placeView;
    private TextView weatherIcon;
    private TextView weatherTemp;
    private TextView weatherCond;
    private TextView weatherDetail;
    private LinearLayout weatherCard;
    private TextView emptyHint;
    private CelestialView celestialView;

    private Slideshow slideshow;
    private boolean photosLoaded;

    private final Handler clockHandler = new Handler(Looper.getMainLooper());
    private final Handler weatherHandler = new Handler(Looper.getMainLooper());

    private final SimpleDateFormat clockFormat = new SimpleDateFormat("HH:mm", INDONESIAN);
    private final SimpleDateFormat secondsFormat = new SimpleDateFormat("ss", INDONESIAN);
    private final SimpleDateFormat dateFormat =
            new SimpleDateFormat("EEEE, d MMMM yyyy", INDONESIAN);
    private final SimpleDateFormat shortTimeFormat = new SimpleDateFormat("HH:mm", INDONESIAN);

    private int weatherGeneration;
    private long lastWeatherAttempt;

    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            Date now = new Date();
            clockView.setText(clockFormat.format(now));
            secondsView.setText(secondsFormat.format(now));
            dateView.setText(dateFormat.format(now));
            long delay = 1000L - (System.currentTimeMillis() % 1000L);
            clockHandler.postDelayed(this, delay);
        }
    };

    private final Runnable weatherRefresh = new Runnable() {
        @Override
        public void run() {
            refreshWeather(false);
        }
    };

    public ScreensaverView(Context context, boolean interactive) {
        super(context);
        this.interactive = interactive;
        this.prefs = Prefs.get(context);
        buildUi();
        applySizes();
    }

    // ------------------------------------------------------------ lifecycle

    /** Starts the clock, photo slideshow and (when stale) the weather refresh. */
    public void startScreen() {
        startClock();
        celestialView.startAnimation();
        if (!photosLoaded) {
            reloadPhotos(false);
        }
        if (slideshow.size() > 0) {
            slideshow.start();
        }

        long lastWeather = prefs.getLong(Prefs.KEY_LAST_WEATHER, 0L);
        long now = System.currentTimeMillis();
        if (now - lastWeather > WEATHER_REFRESH_MS - 60_000L
                && now - lastWeatherAttempt > 30_000L) {
            refreshWeather(!prefs.contains(Prefs.KEY_LAT));
        }
    }

    /** Pauses all timers and animations (screen off, activity paused, dream stopped). */
    public void stopScreen() {
        stopClock();
        celestialView.stopAnimation();
        weatherHandler.removeCallbacks(weatherRefresh);
        slideshow.stop();
    }

    /** Releases the slideshow thread; call once when the host is destroyed. */
    public void release() {
        stopScreen();
        slideshow.release();
        clockHandler.removeCallbacksAndMessages(null);
        weatherHandler.removeCallbacksAndMessages(null);
    }

    /** Recomputes text sizes after a configuration change (used by the dream). */
    public void refreshLayout() {
        applySizes();
    }

    public void handleActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_FOLDER) {
            return;
        }
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri tree = data.getData();
        try {
            getContext().getContentResolver().takePersistableUriPermission(
                    tree, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
            // Some providers do not support persistable grants; try anyway.
        }
        prefs.edit().putString(Prefs.KEY_TREE, tree.toString()).apply();
        reloadPhotos(true);
        Toast.makeText(getContext(), "Folder foto disimpan", Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------------ UI

    private void buildUi() {
        setBackgroundColor(0xFF05070C);
        if (interactive) {
            setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    showSettings();
                    return true;
                }
            });
        }

        photoA = new ImageView(getContext());
        photoA.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photoB = new ImageView(getContext());
        photoB.setScaleType(ImageView.ScaleType.CENTER_CROP);

        FrameLayout photoLayer = new FrameLayout(getContext());
        photoLayer.addView(photoA, matchParent());
        photoLayer.addView(photoB, matchParent());
        addView(photoLayer, matchParent());

        addView(new ScrimView(getContext()), matchParent());

        overlay = new FrameLayout(getContext());
        addView(overlay, matchParent());

        buildClock(overlay);
        buildWeatherCard(overlay);
        buildGear(overlay);

        slideshow = new Slideshow(getContext(), photoA, photoB, new Slideshow.Listener() {
            @Override
            public void onEmpty() {
                emptyHint.setVisibility(View.VISIBLE);
            }

            @Override
            public void onStarted(int count) {
                emptyHint.setVisibility(View.GONE);
            }
        });
    }

    private void buildClock(FrameLayout parent) {
        LinearLayout block = new LinearLayout(getContext());
        block.setOrientation(LinearLayout.VERTICAL);

        celestialView = new CelestialView(getContext());
        LinearLayout.LayoutParams celestialLp = new LinearLayout.LayoutParams(
                dp(240), dp(90));
        celestialLp.gravity = Gravity.CENTER_HORIZONTAL;
        celestialLp.bottomMargin = dp(2);
        block.addView(celestialView, celestialLp);

        dateView = new TextView(getContext());
        dateView.setTextColor(0xFFB9C7DB);
        dateView.setAllCaps(true);
        dateView.setLetterSpacing(0.16f);
        dateView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        dateView.setShadowLayer(dp(8), 0f, dp(2), 0xAA000000);

        clockView = new TextView(getContext());
        clockView.setTextColor(COLOR_TEXT);
        clockView.setTypeface(Typeface.create("sans-serif-thin", Typeface.NORMAL));
        clockView.setIncludeFontPadding(false);
        clockView.setLetterSpacing(-0.03f);
        clockView.setShadowLayer(dp(18), 0f, dp(4), 0x99000000);

        secondsView = new TextView(getContext());
        secondsView.setTextColor(COLOR_MUTED);
        secondsView.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        secondsView.setIncludeFontPadding(false);
        secondsView.setShadowLayer(dp(8), 0f, dp(2), 0xAA000000);

        LinearLayout clockRow = new LinearLayout(getContext());
        clockRow.setOrientation(LinearLayout.HORIZONTAL);
        clockRow.setGravity(Gravity.BOTTOM);
        clockRow.addView(clockView);
        clockRow.addView(secondsView);

        placeView = new TextView(getContext());
        placeView.setTextColor(COLOR_MUTED);
        placeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        placeView.setSingleLine(true);
        placeView.setEllipsize(TextUtils.TruncateAt.END);
        placeView.setShadowLayer(dp(8), 0f, dp(2), 0xAA000000);
        placeView.setText(prefs.getString(Prefs.KEY_PLACE,
                prefs.getString(Prefs.KEY_CITY, "Jakarta")));

        block.addView(dateView);
        block.addView(clockRow);
        block.addView(placeView);

        emptyHint = new TextView(getContext());
        emptyHint.setText(interactive
                ? "Ketuk \u2699 di kiri atas untuk memilih folder foto"
                : "Galeri belum diisi \u2014 buka aplikasi untuk memilih folder foto");
        emptyHint.setTextColor(COLOR_ACCENT);
        emptyHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        emptyHint.setPadding(0, dp(4), 0, 0);
        emptyHint.setShadowLayer(dp(8), 0f, dp(2), 0xAA000000);
        emptyHint.setVisibility(View.GONE);
        block.addView(emptyHint);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.START);
        lp.leftMargin = dp(26);
        lp.bottomMargin = dp(22);
        parent.addView(block, lp);
    }

    private void buildWeatherCard(FrameLayout parent) {
        weatherCard = new LinearLayout(getContext());
        weatherCard.setOrientation(LinearLayout.HORIZONTAL);
        weatherCard.setGravity(Gravity.CENTER_VERTICAL);
        weatherCard.setPadding(dp(14), dp(11), dp(16), dp(11));
        weatherCard.setBackground(rounded(0x7A0B111C, dp(20), 0x26FFFFFF));
        weatherCard.setClickable(interactive);
        if (interactive) {
            weatherCard.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Toast.makeText(getContext(), "Memperbarui cuaca\u2026",
                            Toast.LENGTH_SHORT).show();
                    refreshWeather(true);
                }
            });
        }

        weatherIcon = new TextView(getContext());
        weatherIcon.setText("\u23F3");
        weatherIcon.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f);
        weatherIcon.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        iconLp.rightMargin = dp(11);
        weatherCard.addView(weatherIcon, iconLp);

        LinearLayout text = new LinearLayout(getContext());
        text.setOrientation(LinearLayout.VERTICAL);

        weatherTemp = new TextView(getContext());
        weatherTemp.setText("--\u00B0");
        weatherTemp.setTextColor(0xFFFFFFFF);
        weatherTemp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 29f);
        weatherTemp.setIncludeFontPadding(false);

        weatherCond = new TextView(getContext());
        weatherCond.setText("Memuat cuaca\u2026");
        weatherCond.setTextColor(0xFFDCE6F5);
        weatherCond.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);

        weatherDetail = new TextView(getContext());
        weatherDetail.setText("Menghubungi Open-Meteo");
        weatherDetail.setTextColor(COLOR_MUTED);
        weatherDetail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);

        text.addView(weatherTemp);
        text.addView(weatherCond);
        text.addView(weatherDetail);
        weatherCard.addView(text);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        lp.topMargin = dp(16);
        lp.rightMargin = dp(16);
        parent.addView(weatherCard, lp);
    }

    private void buildGear(FrameLayout parent) {
        TextView gear = new TextView(getContext());
        gear.setText("\u2699");
        gear.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        gear.setTextColor(0xCCFFFFFF);
        gear.setGravity(Gravity.CENTER);
        gear.setContentDescription("Pengaturan");
        gear.setBackground(rounded(0x33000000, dp(21), 0x26FFFFFF));
        gear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSettings();
            }
        });
        gear.setVisibility(interactive ? View.VISIBLE : View.GONE);

        int size = dp(42);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                size, size, Gravity.TOP | Gravity.START);
        lp.topMargin = dp(14);
        lp.leftMargin = dp(14);
        parent.addView(gear, lp);
    }

    private void applySizes() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        float widthDp = dm.widthPixels / dm.density;
        float heightDp = dm.heightPixels / dm.density;

        float clockSp = Math.min(widthDp * 0.20f, heightDp * 0.34f);
        clockSp = Math.max(44f, Math.min(150f, clockSp));

        clockView.setTextSize(TypedValue.COMPLEX_UNIT_SP, clockSp);
        secondsView.setTextSize(TypedValue.COMPLEX_UNIT_SP, Math.max(14f, clockSp * 0.19f));
        secondsView.setPadding(dp(6), 0, 0, dp(Math.max(5f, clockSp * 0.12f)));

        placeView.setMaxWidth((int) (dm.widthPixels * 0.68f));
        dateView.setMaxWidth((int) (dm.widthPixels * 0.82f));

        int arcWidth = Math.min(dp(360), Math.max(dp(160), (int) (dm.widthPixels * 0.62f)));
        int arcHeight = Math.round(arcWidth * 0.34f) + dp(24);
        LinearLayout.LayoutParams arcLp =
                (LinearLayout.LayoutParams) celestialView.getLayoutParams();
        if (arcLp.width != arcWidth || arcLp.height != arcHeight) {
            arcLp.width = arcWidth;
            arcLp.height = arcHeight;
            celestialView.setLayoutParams(arcLp);
        }
    }

    // -------------------------------------------------------------- photos

    private void reloadPhotos(boolean startNow) {
        List<Uri> images = new ArrayList<Uri>();
        String tree = prefs.getString(Prefs.KEY_TREE, null);
        if (tree != null) {
            try {
                images = PhotoStore.listImages(getContext(), Uri.parse(tree));
            } catch (Exception ignored) {
                images = new ArrayList<Uri>();
            }
        }

        int seconds = prefs.getInt(Prefs.KEY_INTERVAL, 12);
        if (seconds < 3) {
            seconds = 3;
        }

        slideshow.stop();
        slideshow.setPhotos(images, seconds * 1000L);
        photosLoaded = true;
        emptyHint.setVisibility(images.isEmpty() ? View.VISIBLE : View.GONE);
        if (startNow && !images.isEmpty()) {
            slideshow.start();
        }
    }

    private void pickFolder() {
        Context context = getContext();
        if (!(context instanceof Activity)) {
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        try {
            ((Activity) context).startActivityForResult(intent, REQUEST_FOLDER);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, "Perangkat tidak punya pemilih folder",
                    Toast.LENGTH_LONG).show();
        }
    }

    // --------------------------------------------------------------- clock

    private void startClock() {
        clockHandler.removeCallbacks(clockTick);
        clockTick.run();
    }

    private void stopClock() {
        clockHandler.removeCallbacks(clockTick);
    }

    // ------------------------------------------------------------- weather

    private void refreshWeather(final boolean resolveLocation) {
        lastWeatherAttempt = System.currentTimeMillis();
        final String city = prefs.getString(Prefs.KEY_CITY, "Jakarta");
        final int generation = ++weatherGeneration;

        weatherHandler.removeCallbacks(weatherRefresh);
        weatherIcon.setText("\u23F3");
        weatherTemp.setText("--\u00B0");
        weatherCond.setText("Memuat cuaca\u2026");
        weatherDetail.setText("Menghubungi Open-Meteo");

        if (!resolveLocation && prefs.contains(Prefs.KEY_LAT) && prefs.contains(Prefs.KEY_LON)) {
            try {
                double lat = Double.parseDouble(prefs.getString(Prefs.KEY_LAT, "0"));
                double lon = Double.parseDouble(prefs.getString(Prefs.KEY_LON, "0"));
                fetchWeather(lat, lon, generation);
                return;
            } catch (NumberFormatException ignored) {
                // Fall back to geocoding below.
            }
        }

        WeatherService.geocode(city, new WeatherService.LocationCallback() {
            @Override
            public void onResult(final String place, final double lat, final double lon,
                                 final String error) {
                if (generation != weatherGeneration) {
                    return;
                }
                post(new Runnable() {
                    @Override
                    public void run() {
                        if (generation != weatherGeneration) {
                            return;
                        }
                        if (error != null) {
                            showWeatherError(error);
                            scheduleWeatherRetry();
                            return;
                        }
                        prefs.edit()
                                .putString(Prefs.KEY_LAT, String.valueOf(lat))
                                .putString(Prefs.KEY_LON, String.valueOf(lon))
                                .putString(Prefs.KEY_PLACE, place)
                                .apply();
                        fetchWeather(lat, lon, generation);
                    }
                });
            }
        });
    }

    private void fetchWeather(final double lat, final double lon, final int generation) {
        WeatherService.fetch(lat, lon, new WeatherService.WeatherCallback() {
            @Override
            public void onResult(final Weather weather, final String error) {
                if (generation != weatherGeneration) {
                    return;
                }
                post(new Runnable() {
                    @Override
                    public void run() {
                        if (generation != weatherGeneration) {
                            return;
                        }
                        if (weather == null) {
                            showWeatherError(error);
                            scheduleWeatherRetry();
                        } else {
                            bindWeather(weather);
                            scheduleWeatherRefresh();
                        }
                    }
                });
            }
        });
    }

    private void bindWeather(Weather weather) {
        weatherIcon.setText(WeatherCodes.emoji(weather.code, weather.isDay));
        weatherTemp.setText(Math.round(weather.temperature) + "\u00B0");
        weatherCond.setText(WeatherCodes.label(weather.code));

        StringBuilder detail = new StringBuilder();
        detail.append("Terasa ").append(Math.round(weather.apparent)).append("\u00B0");
        if (weather.humidity >= 0) {
            detail.append("  \u00B7  Lembap ").append(weather.humidity).append("%");
        }
        detail.append("  \u00B7  Angin ")
                .append(String.format(Locale.US, "%.0f", weather.wind))
                .append(" km/j");
        weatherDetail.setText(detail.toString());

        String place = prefs.getString(Prefs.KEY_PLACE,
                prefs.getString(Prefs.KEY_CITY, "Jakarta"));
        placeView.setText(place + "  \u00B7  diperbarui "
                + shortTimeFormat.format(new Date(weather.fetchedAt)));

        int sunrise = parseTimeOfDay(weather.sunrise,
                prefs.getInt(Prefs.KEY_SUNRISE, 6 * 60));
        int sunset = parseTimeOfDay(weather.sunset,
                prefs.getInt(Prefs.KEY_SUNSET, 18 * 60));

        SharedPreferences.Editor editor = prefs.edit()
                .putLong(Prefs.KEY_LAST_WEATHER, weather.fetchedAt);
        if (sunrise != sunset) {
            editor.putInt(Prefs.KEY_SUNRISE, sunrise)
                    .putInt(Prefs.KEY_SUNSET, sunset);
            celestialView.setSunTimes(sunrise, sunset);
        }
        editor.apply();
    }

    private void showWeatherError(String error) {
        weatherIcon.setText("\u26A0\uFE0F");
        weatherTemp.setText("--\u00B0");
        weatherCond.setText("Cuaca tidak tersedia");
        weatherDetail.setText(error == null ? "Coba lagi nanti" : error);
    }

    private void scheduleWeatherRefresh() {
        weatherHandler.removeCallbacks(weatherRefresh);
        weatherHandler.postDelayed(weatherRefresh, WEATHER_REFRESH_MS);
    }

    private void scheduleWeatherRetry() {
        weatherHandler.removeCallbacks(weatherRefresh);
        weatherHandler.postDelayed(weatherRefresh, 60_000L);
    }

    // ------------------------------------------------------------- settings

    private void showSettings() {
        Context context = getContext();
        if (!interactive || !(context instanceof Activity)) {
            return;
        }
        final Activity activity = (Activity) context;
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(22);
        box.setPadding(padding, padding, padding, padding);
        box.setBackground(rounded(0xF2101622, dp(22), 0x33FFFFFF));

        TextView title = new TextView(activity);
        title.setText("Pengaturan");
        title.setTextColor(0xFFF4F8FF);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        box.addView(title);

        TextView subtitle = new TextView(activity);
        subtitle.setText("Kota cuaca, jeda foto, dan folder galeri.");
        subtitle.setTextColor(COLOR_MUTED);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        subtitle.setPadding(0, dp(4), 0, dp(18));
        box.addView(subtitle);

        box.addView(label("Kota untuk cuaca"));
        final EditText cityInput = new EditText(activity);
        cityInput.setText(prefs.getString(Prefs.KEY_CITY, "Jakarta"));
        cityInput.setSingleLine(true);
        cityInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        styleInput(cityInput);

        LinearLayout.LayoutParams fieldLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fieldLp.bottomMargin = dp(14);
        box.addView(cityInput, fieldLp);

        box.addView(label("Ganti foto setiap (detik)"));
        final EditText intervalInput = new EditText(activity);
        intervalInput.setText(String.valueOf(prefs.getInt(Prefs.KEY_INTERVAL, 12)));
        intervalInput.setSingleLine(true);
        intervalInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        styleInput(intervalInput);
        box.addView(intervalInput, fieldLp);

        Button folderButton = new Button(activity);
        String tree = prefs.getString(Prefs.KEY_TREE, null);
        folderButton.setText(tree == null ? "Pilih folder foto" : "Ganti folder foto");
        styleGhost(folderButton);
        LinearLayout.LayoutParams folderLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        box.addView(folderButton, folderLp);

        TextView dreamLink = new TextView(activity);
        dreamLink.setText("Aktifkan di pengaturan screensaver tablet  \u2192");
        dreamLink.setTextColor(COLOR_ACCENT);
        dreamLink.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        dreamLink.setPadding(dp(4), dp(12), dp(4), 0);
        dreamLink.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openDreamSettings();
            }
        });
        box.addView(dreamLink);

        TextView note = new TextView(activity);
        note.setText("Foto dibaca langsung dari perangkat dan tidak diunggah. "
                + "Untuk screensaver otomatis: Pengaturan \u2192 Layar \u2192 Screensaver.");
        note.setTextColor(0xFF7E8EA3);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        note.setPadding(dp(4), dp(10), dp(4), 0);
        box.addView(note);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);
        row.setPadding(0, dp(20), 0, 0);

        Button cancel = new Button(activity);
        cancel.setText("Batal");
        styleGhost(cancel);

        Button save = new Button(activity);
        save.setText("Simpan");
        stylePrimary(save);

        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cancelLp.rightMargin = dp(8);
        row.addView(cancel, cancelLp);
        row.addView(save, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(row);

        folderButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                pickFolder();
            }
        });

        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });

        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String city = cityInput.getText().toString().trim();
                if (city.length() == 0) {
                    city = "Jakarta";
                }
                int seconds;
                try {
                    seconds = Integer.parseInt(intervalInput.getText().toString().trim());
                } catch (Exception e) {
                    seconds = 12;
                }
                if (seconds < 3) {
                    seconds = 3;
                }
                if (seconds > 600) {
                    seconds = 600;
                }

                prefs.edit()
                        .putString(Prefs.KEY_CITY, city)
                        .putInt(Prefs.KEY_INTERVAL, seconds)
                        .remove(Prefs.KEY_LAT)
                        .remove(Prefs.KEY_LON)
                        .apply();

                dialog.dismiss();
                reloadPhotos(true);
                refreshWeather(true);
                Toast.makeText(activity, "Pengaturan disimpan",
                        Toast.LENGTH_SHORT).show();
            }
        });

        dialog.setContentView(box);
        dialog.setCanceledOnTouchOutside(true);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        dialog.show();

        window = dialog.getWindow();
        if (window != null) {
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.90f);
            int maxWidth = dp(460);
            if (width > maxWidth) {
                width = maxWidth;
            }
            window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.65f);
        }
    }

    private void openDreamSettings() {
        Context context = getContext();
        if (!(context instanceof Activity)) {
            return;
        }
        Activity activity = (Activity) context;
        try {
            activity.startActivity(new Intent(Settings.ACTION_DREAM_SETTINGS));
        } catch (Exception first) {
            try {
                activity.startActivity(new Intent(Settings.ACTION_DISPLAY_SETTINGS));
            } catch (Exception second) {
                Toast.makeText(context,
                        "Buka Pengaturan \u2192 Layar \u2192 Screensaver",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    private TextView label(String text) {
        TextView label = new TextView(getContext());
        label.setText(text);
        label.setTextColor(0xFF8EA0B8);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        label.setPadding(0, 0, 0, dp(5));
        return label;
    }

    private void styleInput(EditText input) {
        input.setTextColor(0xFFF2F6FF);
        input.setHintTextColor(0xFF6B7A90);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        input.setBackground(rounded(0xFF1E2634, dp(12), 0x33FFFFFF));
        input.setPadding(dp(12), dp(10), dp(12), dp(10));
    }

    private void styleGhost(Button button) {
        button.setAllCaps(false);
        button.setTextColor(0xFFDCE6F5);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        button.setBackground(rounded(0x00000000, dp(14), 0x44FFFFFF));
        button.setPadding(dp(16), dp(10), dp(16), dp(10));
        button.setMinimumWidth(0);
        button.setMinWidth(0);
        button.setMinimumHeight(0);
    }

    private void stylePrimary(Button button) {
        button.setAllCaps(false);
        button.setTextColor(0xFF08111E);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setBackground(rounded(COLOR_ACCENT, dp(14), 0));
        button.setPadding(dp(18), dp(10), dp(18), dp(10));
        button.setMinimumWidth(0);
        button.setMinWidth(0);
        button.setMinimumHeight(0);
    }

    // -------------------------------------------------------------- helpers

    private static FrameLayout.LayoutParams matchParent() {
        return new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private GradientDrawable rounded(int color, int radius, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        if (strokeColor != 0) {
            drawable.setStroke(dp(1), strokeColor);
        }
        return drawable;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** Parses an Open-Meteo ISO local time ("2026-12-04T05:37") to minutes. */
    private static int parseTimeOfDay(String value, int fallback) {
        if (value == null) {
            return fallback;
        }
        int separator = value.indexOf('T');
        String time = separator >= 0 ? value.substring(separator + 1) : value;
        String[] parts = time.split(":");
        if (parts.length < 2) {
            return fallback;
        }
        try {
            int hour = Integer.parseInt(parts[0].trim());
            int minute = Integer.parseInt(parts[1].trim());
            if (hour < 0 || hour > 23 || minute < 0 || minute > 59) {
                return fallback;
            }
            return hour * 60 + minute;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
