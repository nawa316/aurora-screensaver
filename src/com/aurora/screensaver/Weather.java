package com.aurora.screensaver;

/** Snapshot of the current weather for a location. */
public final class Weather {
    public double temperature;
    public double apparent;
    public int humidity = -1;
    public double wind;
    public int code = -1;
    public boolean isDay = true;
    public String time = "";
    public long fetchedAt;
}
