package com.aurora.screensaver;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Tiny Open-Meteo client. No API key required.
 *
 * Geocoding : https://geocoding-api.open-meteo.com/v1/search
 * Forecast  : https://api.open-meteo.com/v1/forecast
 */
public final class WeatherService {

    public interface WeatherCallback {
        void onResult(Weather weather, String error);
    }

    public interface LocationCallback {
        void onResult(String place, double lat, double lon, String error);
    }

    private static final String USER_AGENT = "AuroraScreensaver/1.0 (Android)";
    private static final int TIMEOUT_MS = 15000;

    private WeatherService() {
    }

    public static void geocode(final String query, final LocationCallback callback) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String url = "https://geocoding-api.open-meteo.com/v1/search?name="
                            + URLEncoder.encode(query, "UTF-8")
                            + "&count=1&language=id&format=json";
                    JSONObject json = new JSONObject(download(url));
                    JSONArray results = json.optJSONArray("results");
                    if (results == null || results.length() == 0) {
                        callback.onResult(null, 0, 0, "Kota tidak ditemukan");
                        return;
                    }
                    JSONObject result = results.getJSONObject(0);
                    String name = result.optString("name", query);
                    String admin = result.optString("admin1", "");
                    String country = result.optString("country", "");
                    String place;
                    if (admin.length() > 0 && !admin.equalsIgnoreCase(name)) {
                        place = name + ", " + admin;
                    } else if (country.length() > 0) {
                        place = name + ", " + country;
                    } else {
                        place = name;
                    }
                    callback.onResult(place,
                            result.getDouble("latitude"),
                            result.getDouble("longitude"),
                            null);
                } catch (Exception e) {
                    callback.onResult(null, 0, 0, friendly(e));
                }
            }
        }, "aurora-geocode").start();
    }

    public static void fetch(final double lat, final double lon, final WeatherCallback callback) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String url = String.format(Locale.US,
                            "https://api.open-meteo.com/v1/forecast?"
                                    + "latitude=%.4f&longitude=%.4f"
                                    + "&current=temperature_2m,relative_humidity_2m,"
                                    + "apparent_temperature,is_day,weather_code,wind_speed_10m"
                                    + "&daily=sunrise,sunset&forecast_days=1"
                                    + "&timezone=auto",
                            lat, lon);
                    JSONObject root = new JSONObject(download(url));
                    JSONObject current = root.getJSONObject("current");

                    Weather weather = new Weather();
                    weather.temperature = current.getDouble("temperature_2m");
                    weather.apparent = current.optDouble("apparent_temperature", weather.temperature);
                    weather.humidity = current.optInt("relative_humidity_2m", -1);
                    weather.wind = current.optDouble("wind_speed_10m", 0);
                    weather.code = current.optInt("weather_code", -1);
                    weather.isDay = current.optInt("is_day", 1) == 1;
                    weather.time = current.optString("time", "");
                    weather.fetchedAt = System.currentTimeMillis();

                    JSONObject daily = root.optJSONObject("daily");
                    if (daily != null) {
                        JSONArray sunrise = daily.optJSONArray("sunrise");
                        JSONArray sunset = daily.optJSONArray("sunset");
                        if (sunrise != null && sunrise.length() > 0) {
                            weather.sunrise = sunrise.optString(0, "");
                        }
                        if (sunset != null && sunset.length() > 0) {
                            weather.sunset = sunset.optString(0, "");
                        }
                    }

                    callback.onResult(weather, null);
                } catch (Exception e) {
                    callback.onResult(null, friendly(e));
                }
            }
        }, "aurora-weather").start();
    }

    private static String download(String url) throws IOException {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Accept-Language", "id,en;q=0.7");

            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                throw new IOException("HTTP " + status);
            }

            InputStream input = connection.getInputStream();
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(input, StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
            reader.close();
            return builder.toString();
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String friendly(Exception e) {
        if (e instanceof java.net.UnknownHostException
                || e instanceof java.net.ConnectException
                || e instanceof java.net.SocketTimeoutException) {
            return "Tidak ada koneksi internet";
        }
        if (e instanceof JSONException) {
            return "Data cuaca tidak valid";
        }
        if (e instanceof UnsupportedEncodingException) {
            return "Nama kota tidak valid";
        }
        if (e instanceof IOException) {
            String message = e.getMessage();
            if (message != null && message.startsWith("HTTP ")) {
                return "Server cuaca menolak (" + message + ")";
            }
            return "Koneksi bermasalah";
        }
        return "Gagal memuat data";
    }
}
