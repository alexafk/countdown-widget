package com.oneplus.countdownwidget;

/**
 * 单个“时钟 + 实时天气”桌面小工具的配置与本地天气缓存模型。
 */
public final class WeatherConfig {

    public static final String DEFAULT_CITY = "北京";
    public static final double DEFAULT_LAT = 39.9042;
    public static final double DEFAULT_LON = 116.4074;
    public static final int DEFAULT_THEME = WidgetConfig.THEME_TRANSPARENT; // 默认纯透明，还原原生时钟风格
    public static final int DEFAULT_BG_ALPHA = 50;
    public static final int DEFAULT_ACCENT_INDEX = 4; // 默认纯白（0xFFFFFFFF）
    public static final int DEFAULT_FONT_SCALE = 100;
    public static final int DEFAULT_FONT_FAMILY = 0;
    public static final int DEFAULT_REFRESH_MINUTES = 30;
    public static final boolean DEFAULT_SHOW_HIGH_LOW = true;
    public static final int DEFAULT_TEXT_ALIGN = WidgetConfig.ALIGN_TOP_LEFT;

    public final int widgetId;
    public final String cityName;
    public final double latitude;
    public final double longitude;
    public final int themeMode;
    public final int bgAlpha;
    public final int accentIndex;
    public final int fontScalePercent;
    public final int fontFamilyIndex;
    public final int refreshIntervalMinutes;
    public final boolean showHighLow;
    public final int textAlign;

    // 最近一次成功获取的天气缓存
    public final double cachedTemp;
    public final int cachedWeatherCode;
    public final boolean cachedIsDay;
    public final double cachedMinTemp;
    public final double cachedMaxTemp;
    public final long cachedUpdatedAt;

    public WeatherConfig(int widgetId, String cityName, double latitude, double longitude,
                         int themeMode, int bgAlpha, int accentIndex,
                         int fontScalePercent, int fontFamilyIndex,
                         int refreshIntervalMinutes, boolean showHighLow,
                         double cachedTemp, int cachedWeatherCode, boolean cachedIsDay,
                         double cachedMinTemp, double cachedMaxTemp, long cachedUpdatedAt) {
        this(widgetId, cityName, latitude, longitude, themeMode, bgAlpha, accentIndex,
                fontScalePercent, fontFamilyIndex, refreshIntervalMinutes, showHighLow,
                DEFAULT_TEXT_ALIGN, cachedTemp, cachedWeatherCode, cachedIsDay,
                cachedMinTemp, cachedMaxTemp, cachedUpdatedAt);
    }

    public WeatherConfig(int widgetId, String cityName, double latitude, double longitude,
                         int themeMode, int bgAlpha, int accentIndex,
                         int fontScalePercent, int fontFamilyIndex,
                         int refreshIntervalMinutes, boolean showHighLow, int textAlign,
                         double cachedTemp, int cachedWeatherCode, boolean cachedIsDay,
                         double cachedMinTemp, double cachedMaxTemp, long cachedUpdatedAt) {
        this.widgetId = widgetId;
        this.cityName = (cityName == null || cityName.trim().isEmpty()) ? DEFAULT_CITY : cityName.trim();
        this.latitude = latitude;
        this.longitude = longitude;
        this.themeMode = clamp(themeMode, WidgetConfig.THEME_SYSTEM, WidgetConfig.THEME_TRANSPARENT);
        this.bgAlpha = clamp(bgAlpha, 0, 100);
        this.accentIndex = clamp(accentIndex, 0, WidgetConfig.ACCENT_COLORS.length - 1);
        this.fontScalePercent = clamp(fontScalePercent, 60, 160);
        this.fontFamilyIndex = clamp(fontFamilyIndex, 0, WidgetConfig.FONT_FAMILIES.length - 1);
        this.refreshIntervalMinutes = normalizeInterval(refreshIntervalMinutes);
        this.showHighLow = showHighLow;
        this.textAlign = clamp(textAlign, WidgetConfig.ALIGN_TOP_LEFT, WidgetConfig.ALIGN_BOTTOM_RIGHT);
        this.cachedTemp = cachedTemp;
        this.cachedWeatherCode = cachedWeatherCode;
        this.cachedIsDay = cachedIsDay;
        this.cachedMinTemp = cachedMinTemp;
        this.cachedMaxTemp = cachedMaxTemp;
        this.cachedUpdatedAt = cachedUpdatedAt;
    }

    public static WeatherConfig createDefault(int widgetId) {
        return new WeatherConfig(widgetId, DEFAULT_CITY, DEFAULT_LAT, DEFAULT_LON,
                DEFAULT_THEME, DEFAULT_BG_ALPHA, DEFAULT_ACCENT_INDEX,
                DEFAULT_FONT_SCALE, DEFAULT_FONT_FAMILY,
                DEFAULT_REFRESH_MINUTES, DEFAULT_SHOW_HIGH_LOW,
                WeatherFormatter.UNKNOWN_TEMP, WeatherFormatter.UNKNOWN_CODE, true,
                WeatherFormatter.UNKNOWN_TEMP, WeatherFormatter.UNKNOWN_TEMP, 0L);
    }

    public WidgetConfig toStyleConfig() {
        return new WidgetConfig(widgetId, cityName, WidgetConfig.DEFAULT_DATE,
                themeMode, bgAlpha, accentIndex, false, fontScalePercent, fontFamilyIndex, textAlign);
    }

    public boolean hasCachedWeather() {
        return !Double.isNaN(cachedTemp) && cachedWeatherCode != WeatherFormatter.UNKNOWN_CODE && cachedUpdatedAt > 0L;
    }

    public boolean isStale(long nowMillis) {
        if (!hasCachedWeather()) {
            return true;
        }
        long intervalMs = refreshIntervalMinutes * 60_000L;
        return (nowMillis - cachedUpdatedAt) >= intervalMs;
    }

    private static int normalizeInterval(int minutes) {
        if (minutes <= 15) {
            return 15;
        }
        if (minutes >= 60) {
            return 60;
        }
        return 30;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
