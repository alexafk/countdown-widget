package com.oneplus.countdownwidget;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 基于 Open-Meteo 免费开源接口的城市搜索与实时天气抓取客户端（免 API Key，零第三方依赖）。
 */
public final class WeatherFetcher {

    private static final int CONNECT_TIMEOUT_MS = 8_000;
    private static final int READ_TIMEOUT_MS = 10_000;

    public static final class CityOption {
        public final String name;
        public final String admin;
        public final String country;
        public final double latitude;
        public final double longitude;

        public CityOption(String name, String admin, String country, double latitude, double longitude) {
            this.name = name;
            this.admin = admin;
            this.country = country;
            this.latitude = latitude;
            this.longitude = longitude;
        }

        public String getDisplayLabel() {
            StringBuilder sb = new StringBuilder(name);
            if (admin != null && !admin.isEmpty() && !admin.equals(name)) {
                sb.append(" · ").append(admin);
            }
            if (country != null && !country.isEmpty()) {
                sb.append(" (").append(country).append(')');
            }
            return sb.toString();
        }
    }

    public static final class WeatherData {
        public final double tempC;
        public final int weatherCode;
        public final boolean isDay;
        public final double minTempC;
        public final double maxTempC;
        public final long fetchedAt;

        public WeatherData(double tempC, int weatherCode, boolean isDay,
                           double minTempC, double maxTempC, long fetchedAt) {
            this.tempC = tempC;
            this.weatherCode = weatherCode;
            this.isDay = isDay;
            this.minTempC = minTempC;
            this.maxTempC = maxTempC;
            this.fetchedAt = fetchedAt;
        }
    }

    private WeatherFetcher() {
    }

    /**
     * 按中文或拼音搜索城市，返回最多 6 个候选结果。
     */
    public static List<CityOption> searchCities(String keyword) throws Exception {
        List<CityOption> list = new ArrayList<>();
        if (keyword == null || keyword.trim().isEmpty()) {
            return list;
        }
        String q = URLEncoder.encode(keyword.trim(), "UTF-8");
        String url = "https://geocoding-api.open-meteo.com/v1/search?name=" + q
                + "&count=6&language=zh&format=json";
        String body = httpGet(url);
        JSONObject root = new JSONObject(body);
        JSONArray results = root.optJSONArray("results");
        if (results == null) {
            return list;
        }
        for (int i = 0; i < results.length(); i++) {
            JSONObject item = results.optJSONObject(i);
            if (item == null) {
                continue;
            }
            String name = item.optString("name", "").trim();
            if (name.isEmpty()) {
                continue;
            }
            list.add(new CityOption(
                    name,
                    item.optString("admin1", "").trim(),
                    item.optString("country", "").trim(),
                    item.optDouble("latitude", 0.0),
                    item.optDouble("longitude", 0.0)
            ));
        }
        return list;
    }

    /**
     * 根据经纬度抓取当前温度、WMO 天气码、白天/黑夜及今日最高/最低温。
     */
    public static WeatherData fetchWeather(double latitude, double longitude) throws Exception {
        String url = String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                        + "&current=temperature_2m,weather_code,is_day"
                        + "&daily=temperature_2m_max,temperature_2m_min"
                        + "&timezone=auto&forecast_days=1",
                latitude, longitude
        );
        String body = httpGet(url);
        JSONObject root = new JSONObject(body);
        JSONObject current = root.optJSONObject("current");
        if (current == null) {
            throw new Exception("天气数据缺少 current 字段");
        }
        double temp = current.optDouble("temperature_2m", WeatherFormatter.UNKNOWN_TEMP);
        int code = current.optInt("weather_code", WeatherFormatter.UNKNOWN_CODE);
        boolean isDay = current.optInt("is_day", 1) == 1;

        double minT = WeatherFormatter.UNKNOWN_TEMP;
        double maxT = WeatherFormatter.UNKNOWN_TEMP;
        JSONObject daily = root.optJSONObject("daily");
        if (daily != null) {
            JSONArray minArr = daily.optJSONArray("temperature_2m_min");
            JSONArray maxArr = daily.optJSONArray("temperature_2m_max");
            if (minArr != null && minArr.length() > 0) {
                minT = minArr.optDouble(0, WeatherFormatter.UNKNOWN_TEMP);
            }
            if (maxArr != null && maxArr.length() > 0) {
                maxT = maxArr.optDouble(0, WeatherFormatter.UNKNOWN_TEMP);
            }
        }
        return new WeatherData(temp, code, isDay, minT, maxT, System.currentTimeMillis());
    }

    private static String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
        conn.setReadTimeout(READ_TIMEOUT_MS);
        conn.setRequestMethod("GET");
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("User-Agent", "BCountdownWidget/1.9");
        try {
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new Exception("HTTP " + code);
            }
            try (InputStream is = conn.getInputStream();
                 ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = is.read(buf)) != -1) {
                    bos.write(buf, 0, n);
                }
                return new String(bos.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            conn.disconnect();
        }
    }
}
