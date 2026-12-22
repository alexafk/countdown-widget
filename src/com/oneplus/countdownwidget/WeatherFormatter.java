package com.oneplus.countdownwidget;

/**
 * 纯 Java 天气状态码（WMO）映射与桌面展示文案格式化工具（无 Android 依赖，便于单元测试）。
 */
public final class WeatherFormatter {

    public static final int UNKNOWN_CODE = -1;
    public static final double UNKNOWN_TEMP = Double.NaN;

    public static final class CityPreset {
        public final String name;
        public final double lat;
        public final double lon;

        public CityPreset(String name, double lat, double lon) {
            this.name = name;
            this.lat = lat;
            this.lon = lon;
        }
    }

    public static final CityPreset[] HOT_CITIES = new CityPreset[] {
            new CityPreset("北京", 39.9042, 116.4074),
            new CityPreset("上海", 31.2304, 121.4737),
            new CityPreset("广州", 23.1291, 113.2644),
            new CityPreset("深圳", 22.5431, 114.0579),
            new CityPreset("杭州", 30.2741, 120.1551),
            new CityPreset("成都", 30.5728, 104.0668)
    };

    private WeatherFormatter() {
    }

    /**
     * 将 Open-Meteo 返回的 WMO 天气码转换为简洁中文描述。
     */
    public static String describeWmoCode(int code) {
        if (code == 0) {
            return "晴";
        }
        if (code == 1) {
            return "大部晴";
        }
        if (code == 2) {
            return "多云";
        }
        if (code == 3) {
            return "阴";
        }
        if (code == 45 || code == 48) {
            return "雾";
        }
        if (code == 51 || code == 53 || code == 55) {
            return "毛毛雨";
        }
        if (code == 56 || code == 57) {
            return "冻雨";
        }
        if (code == 61) {
            return "小雨";
        }
        if (code == 63) {
            return "中雨";
        }
        if (code == 65) {
            return "大雨";
        }
        if (code == 66 || code == 67) {
            return "冻雨";
        }
        if (code == 71) {
            return "小雪";
        }
        if (code == 73) {
            return "中雪";
        }
        if (code == 75) {
            return "大雪";
        }
        if (code == 77) {
            return "雪粒";
        }
        if (code == 80 || code == 81 || code == 82) {
            return "阵雨";
        }
        if (code == 85 || code == 86) {
            return "阵雪";
        }
        if (code == 95) {
            return "雷阵雨";
        }
        if (code == 96 || code == 99) {
            return "雷雨冰雹";
        }
        return "未知";
    }

    /**
     * 根据 WMO 天气码与白天/黑夜返回紧凑天气符号。
     */
    public static String iconForWmoCode(int code, boolean isDay) {
        if (code == 0 || code == 1) {
            return isDay ? "☀" : "🌙";
        }
        if (code == 2) {
            return isDay ? "⛅" : "☁";
        }
        if (code == 3) {
            return "☁";
        }
        if (code == 45 || code == 48) {
            return "🌫";
        }
        if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) {
            return "🌧";
        }
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) {
            return "❄";
        }
        if (code >= 95) {
            return "⛈";
        }
        return "🌡";
    }

    public static String formatTemp(double tempC) {
        if (Double.isNaN(tempC) || Double.isInfinite(tempC)) {
            return "--°";
        }
        return Math.round(tempC) + "°";
    }

    public static String formatHighLow(double minC, double maxC) {
        if (Double.isNaN(minC) || Double.isNaN(maxC)) {
            return "";
        }
        return Math.round(minC) + "°/" + Math.round(maxC) + "°";
    }

    /**
     * 组装小组件主天气行文本，例如："☀ 晴 18°" 或未加载时 "点击刷新天气"。
     */
    public static String formatWeatherSummary(double tempC, int weatherCode, boolean isDay) {
        if (Double.isNaN(tempC) || weatherCode == UNKNOWN_CODE) {
            return "点击刷新天气";
        }
        return iconForWmoCode(weatherCode, isDay) + " "
                + describeWmoCode(weatherCode) + " " + formatTemp(tempC);
    }

    /**
     * 组装最高/最低温展示文本（作为点击进入设置的独立热区）；
     * 若开启高低温且数据可用返回如 "7°/14°"，否则回退显示城市名保证始终可点击。
     */
    public static String formatHighLowOrCity(String cityName, double minC, double maxC, boolean showHighLow) {
        String city = (cityName == null || cityName.trim().isEmpty()) ? "设置" : cityName.trim();
        if (showHighLow) {
            String range = formatHighLow(minC, maxC);
            if (!range.isEmpty()) {
                return range;
            }
        }
        return city;
    }

    /**
     * 组装天气详情副行，例如："深圳 · 12°/21°" 或仅 "深圳"。
     */
    public static String formatWeatherDetail(String cityName, double minC, double maxC, boolean showHighLow) {
        String city = (cityName == null || cityName.trim().isEmpty()) ? "北京" : cityName.trim();
        if (!showHighLow) {
            return city;
        }
        String range = formatHighLow(minC, maxC);
        return range.isEmpty() ? city : (city + " · " + range);
    }
}
