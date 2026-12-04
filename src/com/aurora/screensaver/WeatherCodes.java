package com.aurora.screensaver;

/** Maps WMO weather codes used by Open-Meteo to Indonesian labels and emoji. */
public final class WeatherCodes {
    private WeatherCodes() {
    }

    public static String label(int code) {
        switch (code) {
            case 0: return "Cerah";
            case 1: return "Sebagian besar cerah";
            case 2: return "Sebagian berawan";
            case 3: return "Mendung";
            case 45: return "Berkabut";
            case 48: return "Kabut tebal";
            case 51: return "Gerimis ringan";
            case 53: return "Gerimis";
            case 55: return "Gerimis lebat";
            case 56: return "Gerimis beku ringan";
            case 57: return "Gerimis beku";
            case 61: return "Hujan ringan";
            case 63: return "Hujan";
            case 65: return "Hujan lebat";
            case 66: return "Hujan beku ringan";
            case 67: return "Hujan beku";
            case 71: return "Salju ringan";
            case 73: return "Salju";
            case 75: return "Salju lebat";
            case 77: return "Butiran salju";
            case 80: return "Hujan lokal ringan";
            case 81: return "Hujan lokal";
            case 82: return "Hujan lokal lebat";
            case 85: return "Salju lokal";
            case 86: return "Salju lokal lebat";
            case 95: return "Badai petir";
            case 96: return "Badai petir & hujan es";
            case 99: return "Badai petir & hujan es lebat";
            default: return "Cuaca tidak diketahui";
        }
    }

    public static String emoji(int code, boolean day) {
        switch (code) {
            case 0: return day ? "\u2600\uFE0F" : "\uD83C\uDF19";
            case 1: return day ? "\uD83C\uDF24\uFE0F" : "\uD83C\uDF19";
            case 2: return day ? "\u26C5" : "\u2601\uFE0F";
            case 3: return "\u2601\uFE0F";
            case 45:
            case 48: return "\uD83C\uDF2B\uFE0F";
            case 51:
            case 53:
            case 55:
            case 56:
            case 57: return "\uD83C\uDF26\uFE0F";
            case 61:
            case 63:
            case 65:
            case 66:
            case 67: return "\uD83C\uDF27\uFE0F";
            case 71:
            case 73:
            case 75:
            case 77: return "\uD83C\uDF28\uFE0F";
            case 80:
            case 81:
            case 82: return "\uD83C\uDF26\uFE0F";
            case 85:
            case 86: return "\uD83C\uDF28\uFE0F";
            case 95:
            case 96:
            case 99: return "\u26C8\uFE0F";
            default: return "\uD83C\uDF21\uFE0F";
        }
    }
}
