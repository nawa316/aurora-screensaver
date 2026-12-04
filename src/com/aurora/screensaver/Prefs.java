package com.aurora.screensaver;

import android.content.Context;
import android.content.SharedPreferences;

/** Small helper around the app's SharedPreferences. */
public final class Prefs {
    private static final String FILE = "aurora_screensaver";

    public static final String KEY_CITY = "city";
    public static final String KEY_LAT = "lat";
    public static final String KEY_LON = "lon";
    public static final String KEY_PLACE = "place";
    public static final String KEY_TREE = "tree_uri";
    public static final String KEY_INTERVAL = "interval_seconds";
    public static final String KEY_LAST_WEATHER = "last_weather";
    public static final String KEY_SUNRISE = "sunrise_minutes";
    public static final String KEY_SUNSET = "sunset_minutes";

    private Prefs() {
    }

    public static SharedPreferences get(Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }
}
