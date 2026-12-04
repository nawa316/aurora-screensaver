import com.aurora.screensaver.Weather;
import com.aurora.screensaver.WeatherCodes;
import com.aurora.screensaver.WeatherService;

import java.util.concurrent.CountDownLatch;

/** Desktop smoke test for the Open-Meteo client (not packaged in the APK). */
public final class WeatherTest {
    public static void main(String[] args) throws Exception {
        final CountDownLatch geoDone = new CountDownLatch(1);
        final double[] coords = new double[2];

        WeatherService.geocode("Jakarta", new WeatherService.LocationCallback() {
            @Override
            public void onResult(String place, double lat, double lon, String error) {
                System.out.println("geocode -> " + place + " @ " + lat + "," + lon
                        + " error=" + error);
                coords[0] = lat;
                coords[1] = lon;
                geoDone.countDown();
            }
        });
        geoDone.await();

        final CountDownLatch weatherDone = new CountDownLatch(1);
        WeatherService.fetch(coords[0], coords[1], new WeatherService.WeatherCallback() {
            @Override
            public void onResult(Weather weather, String error) {
                if (weather == null) {
                    System.out.println("weather -> error=" + error);
                } else {
                    System.out.printf(
                            "weather -> %.1f°C (feels %.1f), humidity %d%%, wind %.1f km/h, "
                                    + "code %d = %s %s, day=%s, sunrise=%s, sunset=%s%n",
                            weather.temperature, weather.apparent, weather.humidity,
                            weather.wind, weather.code, WeatherCodes.label(weather.code),
                            WeatherCodes.emoji(weather.code, weather.isDay), weather.isDay,
                            weather.sunrise, weather.sunset);
                }
                weatherDone.countDown();
            }
        });
        weatherDone.await();
    }
}
