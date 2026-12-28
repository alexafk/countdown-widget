package com.oneplus.countdownwidget;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 按 appWidgetId 持久化时钟天气小工具配置与天气缓存。
 */
public final class WeatherPreferences {

    private static final String PREF_NAME = "weather_widgets";
    private static final String PREFIX = "w_";

    private WeatherPreferences() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static void saveConfig(Context context, WeatherConfig c) {
        String p = PREFIX + c.widgetId + "_";
        prefs(context).edit()
                .putString(p + "city", c.cityName)
                .putString(p + "lat", Double.toString(c.latitude))
                .putString(p + "lon", Double.toString(c.longitude))
                .putInt(p + "theme", c.themeMode)
                .putInt(p + "alpha", c.bgAlpha)
                .putInt(p + "accent", c.accentIndex)
                .putInt(p + "scale", c.fontScalePercent)
                .putInt(p + "font", c.fontFamilyIndex)
                .putInt(p + "interval", c.refreshIntervalMinutes)
                .putBoolean(p + "hl", c.showHighLow)
                .putInt(p + "align", c.textAlign)
                .apply();
    }

    public static void saveWeatherCache(Context context, int widgetId,
                                        double temp, int code, boolean isDay,
                                        double minTemp, double maxTemp, long updatedAt) {
        String p = PREFIX + widgetId + "_";
        prefs(context).edit()
                .putString(p + "temp", Double.toString(temp))
                .putInt(p + "code", code)
                .putBoolean(p + "is_day", isDay)
                .putString(p + "min_t", Double.toString(minTemp))
                .putString(p + "max_t", Double.toString(maxTemp))
                .putLong(p + "updated_at", updatedAt)
                .apply();
    }

    public static boolean exists(Context context, int widgetId) {
        return prefs(context).contains(PREFIX + widgetId + "_city");
    }

    public static WeatherConfig load(Context context, int widgetId) {
        SharedPreferences sp = prefs(context);
        String p = PREFIX + widgetId + "_";
        String city = sp.getString(p + "city", WeatherConfig.DEFAULT_CITY);
        double lat = parseDouble(sp.getString(p + "lat", null), WeatherConfig.DEFAULT_LAT);
        double lon = parseDouble(sp.getString(p + "lon", null), WeatherConfig.DEFAULT_LON);
        int theme = sp.getInt(p + "theme", WeatherConfig.DEFAULT_THEME);
        int alpha = sp.getInt(p + "alpha", WeatherConfig.DEFAULT_BG_ALPHA);
        int accent = sp.getInt(p + "accent", WeatherConfig.DEFAULT_ACCENT_INDEX);
        int scale = sp.getInt(p + "scale", WeatherConfig.DEFAULT_FONT_SCALE);
        int font = sp.getInt(p + "font", WeatherConfig.DEFAULT_FONT_FAMILY);
        int interval = sp.getInt(p + "interval", WeatherConfig.DEFAULT_REFRESH_MINUTES);
        boolean hl = sp.getBoolean(p + "hl", WeatherConfig.DEFAULT_SHOW_HIGH_LOW);
        int align = sp.getInt(p + "align", WeatherConfig.DEFAULT_TEXT_ALIGN);

        double temp = parseDouble(sp.getString(p + "temp", null), WeatherFormatter.UNKNOWN_TEMP);
        int code = sp.getInt(p + "code", WeatherFormatter.UNKNOWN_CODE);
        boolean isDay = sp.getBoolean(p + "is_day", true);
        double minT = parseDouble(sp.getString(p + "min_t", null), WeatherFormatter.UNKNOWN_TEMP);
        double maxT = parseDouble(sp.getString(p + "max_t", null), WeatherFormatter.UNKNOWN_TEMP);
        long updatedAt = sp.getLong(p + "updated_at", 0L);

        return new WeatherConfig(widgetId, city, lat, lon, theme, alpha, accent,
                scale, font, interval, hl, align, temp, code, isDay, minT, maxT, updatedAt);
    }

    public static void delete(Context context, int widgetId) {
        String p = PREFIX + widgetId + "_";
        prefs(context).edit()
                .remove(p + "city")
                .remove(p + "lat")
                .remove(p + "lon")
                .remove(p + "theme")
                .remove(p + "alpha")
                .remove(p + "accent")
                .remove(p + "scale")
                .remove(p + "font")
                .remove(p + "interval")
                .remove(p + "hl")
                .remove(p + "align")
                .remove(p + "temp")
                .remove(p + "code")
                .remove(p + "is_day")
                .remove(p + "min_t")
                .remove(p + "max_t")
                .remove(p + "updated_at")
                .apply();
    }

    private static double parseDouble(String s, double fallback) {
        if (s == null || s.trim().isEmpty()) {
            return fallback;
        }
        try {
            return Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
