package com.oneplus.countdownwidget;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.UUID;

/**
 * 吉利星愿账号凭证（仅存本机私有存储，绝不上传/写日志）、车辆缓存与续航小组件样式配置。
 */
public final class GeelyPreferences {

    private static final String PREF_NAME = "geely_car_prefs";

    private static final String KEY_DEVICE_SN = "device_sn";
    private static final String KEY_PHONE = "phone";
    private static final String KEY_TOKEN = "token";
    private static final String KEY_REFRESH_TOKEN = "refresh_token";
    private static final String KEY_EXPIRE_AT = "token_expire_at";
    private static final String KEY_USER_ID = "user_id";
    private static final String KEY_VIN = "vin";
    private static final String KEY_VEHICLE_NAME = "vehicle_name";
    private static final String KEY_USE_XCHANGER = "use_xchanger";
    private static final String KEY_XCHANGER_JWT = "xchanger_jwt";
    private static final String KEY_XCHANGER_UID = "xchanger_uid";
    private static final String KEY_XCHANGER_EXPIRE_AT = "xchanger_expire_at";

    private static final String KEY_RANGE_KM = "range_km";
    private static final String KEY_BATTERY_PERCENT = "battery_percent";
    private static final String KEY_MINUTES_TO_FULL = "minutes_to_full";
    private static final String KEY_ODOMETER_KM = "odometer_km";
    private static final String KEY_UPDATED_AT = "updated_at";
    private static final String KEY_LAST_ERROR = "last_error";

    private static final String KEY_REFRESH_INTERVAL = "refresh_interval_min";
    private static final String KEY_REFRESH_INTERVAL_V2 = "refresh_interval_min_v2";

    private static final String W_PREFIX = "cw_";

    public static final int DEFAULT_REFRESH_MINUTES = 1;
    public static final int DEFAULT_THEME = WidgetConfig.THEME_TRANSPARENT;
    public static final int DEFAULT_BG_ALPHA = 55;
    public static final int DEFAULT_ACCENT_INDEX = 4; // 纯白
    public static final int DEFAULT_FONT_SCALE = 100;

    private GeelyPreferences() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    /**
     * 获取或生成本 App 专用的稳定 deviceSN（避免与主号设备冲突）。
     */
    public static String getOrCreateDeviceSn(Context context) {
        SharedPreferences sp = prefs(context);
        String sn = sp.getString(KEY_DEVICE_SN, "");
        if (sn == null || sn.trim().isEmpty()) {
            sn = UUID.randomUUID().toString().replace("-", "");
            sp.edit().putString(KEY_DEVICE_SN, sn).apply();
        }
        return sn;
    }

    public static void saveDeviceSn(Context context, String deviceSn) {
        if (deviceSn != null && !deviceSn.trim().isEmpty()) {
            prefs(context).edit().putString(KEY_DEVICE_SN, deviceSn.trim()).apply();
        }
    }

    public static void saveAuth(Context context, String phone, String token,
                                String refreshToken, long expireAtMillis) {
        prefs(context).edit()
                .putString(KEY_PHONE, phone == null ? "" : phone.trim())
                .putString(KEY_TOKEN, token == null ? "" : token.trim())
                .putString(KEY_REFRESH_TOKEN, refreshToken == null ? "" : refreshToken.trim())
                .putLong(KEY_EXPIRE_AT, expireAtMillis)
                .putString(KEY_LAST_ERROR, "")
                .apply();
    }

    public static void saveTokenOnly(Context context, String token,
                                     String refreshToken, long expireAtMillis) {
        SharedPreferences.Editor ed = prefs(context).edit()
                .putString(KEY_TOKEN, token == null ? "" : token.trim())
                .putLong(KEY_EXPIRE_AT, expireAtMillis);
        if (refreshToken != null && !refreshToken.trim().isEmpty()) {
            ed.putString(KEY_REFRESH_TOKEN, refreshToken.trim());
        }
        ed.apply();
    }

    public static void saveVehicle(Context context, String vin, String vehicleName) {
        prefs(context).edit()
                .putString(KEY_VIN, vin == null ? "" : vin.trim())
                .putString(KEY_VEHICLE_NAME, vehicleName == null ? "吉利星愿" : vehicleName.trim())
                .apply();
    }

    public static void saveUserId(Context context, String userId) {
        if (userId != null && !userId.trim().isEmpty()) {
            prefs(context).edit().putString(KEY_USER_ID, userId.trim()).apply();
        }
    }

    public static String getUserId(Context context) {
        return prefs(context).getString(KEY_USER_ID, "");
    }

    public static void saveStatusCache(Context context, GeelyFormatter.VehicleStatus status) {
        prefs(context).edit()
                .putInt(KEY_RANGE_KM, status.rangeKm)
                .putInt(KEY_BATTERY_PERCENT, status.batteryPercent)
                .putInt(KEY_MINUTES_TO_FULL, status.minutesToFull)
                .putInt(KEY_ODOMETER_KM, status.odometerKm)
                .putLong(KEY_UPDATED_AT, status.fetchedAt)
                .putString(KEY_LAST_ERROR, "")
                .apply();
    }

    public static void saveLastError(Context context, String error) {
        prefs(context).edit().putString(KEY_LAST_ERROR, error == null ? "" : error).apply();
    }

    public static void clearAccount(Context context) {
        prefs(context).edit()
                .remove(KEY_PHONE)
                .remove(KEY_TOKEN)
                .remove(KEY_REFRESH_TOKEN)
                .remove(KEY_EXPIRE_AT)
                .remove(KEY_USER_ID)
                .remove(KEY_VIN)
                .remove(KEY_VEHICLE_NAME)
                .remove(KEY_USE_XCHANGER)
                .remove(KEY_XCHANGER_JWT)
                .remove(KEY_XCHANGER_UID)
                .remove(KEY_XCHANGER_EXPIRE_AT)
                .remove(KEY_RANGE_KM)
                .remove(KEY_BATTERY_PERCENT)
                .remove(KEY_MINUTES_TO_FULL)
                .remove(KEY_ODOMETER_KM)
                .remove(KEY_UPDATED_AT)
                .remove(KEY_LAST_ERROR)
                .apply();
    }

    public static boolean isUseXchanger(Context context) {
        return prefs(context).getBoolean(KEY_USE_XCHANGER, false);
    }

    public static void setUseXchanger(Context context, boolean useXchanger) {
        prefs(context).edit().putBoolean(KEY_USE_XCHANGER, useXchanger).apply();
    }

    public static String getXchangerJwt(Context context) {
        return prefs(context).getString(KEY_XCHANGER_JWT, "");
    }

    public static String getXchangerUserId(Context context) {
        return prefs(context).getString(KEY_XCHANGER_UID, "");
    }

    public static long getXchangerExpireAt(Context context) {
        return prefs(context).getLong(KEY_XCHANGER_EXPIRE_AT, 0L);
    }

    public static void saveXchangerSession(Context context, String jwt, String userId, long expireAtMillis) {
        prefs(context).edit()
                .putString(KEY_XCHANGER_JWT, jwt == null ? "" : jwt.trim())
                .putString(KEY_XCHANGER_UID, userId == null ? "" : userId.trim())
                .putLong(KEY_XCHANGER_EXPIRE_AT, expireAtMillis)
                .apply();
    }

    public static void clearXchangerSession(Context context) {
        prefs(context).edit()
                .remove(KEY_XCHANGER_JWT)
                .remove(KEY_XCHANGER_UID)
                .remove(KEY_XCHANGER_EXPIRE_AT)
                .apply();
    }

    public static boolean isLoggedIn(Context context) {
        String rt = getRefreshToken(context);
        return rt != null && !rt.isEmpty();
    }

    public static String getPhone(Context context) {
        return prefs(context).getString(KEY_PHONE, "");
    }

    public static String getToken(Context context) {
        return prefs(context).getString(KEY_TOKEN, "");
    }

    public static String getRefreshToken(Context context) {
        return prefs(context).getString(KEY_REFRESH_TOKEN, "");
    }

    public static long getExpireAt(Context context) {
        return prefs(context).getLong(KEY_EXPIRE_AT, 0L);
    }

    public static String getVin(Context context) {
        return prefs(context).getString(KEY_VIN, "");
    }

    public static String getVehicleName(Context context) {
        return prefs(context).getString(KEY_VEHICLE_NAME, "吉利星愿");
    }

    public static int getRangeKm(Context context) {
        return prefs(context).getInt(KEY_RANGE_KM, GeelyFormatter.UNKNOWN_INT);
    }

    public static int getBatteryPercent(Context context) {
        return prefs(context).getInt(KEY_BATTERY_PERCENT, GeelyFormatter.UNKNOWN_INT);
    }

    public static int getMinutesToFull(Context context) {
        return prefs(context).getInt(KEY_MINUTES_TO_FULL, 0);
    }

    public static int getOdometerKm(Context context) {
        return prefs(context).getInt(KEY_ODOMETER_KM, GeelyFormatter.UNKNOWN_INT);
    }

    public static long getUpdatedAt(Context context) {
        return prefs(context).getLong(KEY_UPDATED_AT, 0L);
    }

    public static String getLastError(Context context) {
        return prefs(context).getString(KEY_LAST_ERROR, "");
    }

    public static int getRefreshIntervalMinutes(Context context) {
        return Math.max(1, prefs(context).getInt(KEY_REFRESH_INTERVAL_V2, DEFAULT_REFRESH_MINUTES));
    }

    public static void setRefreshIntervalMinutes(Context context, int minutes) {
        prefs(context).edit().putInt(KEY_REFRESH_INTERVAL_V2, Math.max(1, minutes)).apply();
    }

    public static boolean isStale(Context context, long nowMillis) {
        return isStale(context, nowMillis, 1);
    }

    public static boolean isStale(Context context, long nowMillis, int minMinutesFloor) {
        long updatedAt = getUpdatedAt(context);
        if (updatedAt <= 0L) {
            return true;
        }
        int effectiveMin = Math.max(getRefreshIntervalMinutes(context), Math.max(1, minMinutesFloor));
        long intervalMs = effectiveMin * 60_000L;
        return (nowMillis - updatedAt) >= intervalMs;
    }

    public static void saveWidgetStyle(Context context, int widgetId,
                                       int themeMode, int bgAlpha, int accentIndex, int fontScale) {
        String p = W_PREFIX + widgetId + "_";
        prefs(context).edit()
                .putInt(p + "theme", themeMode)
                .putInt(p + "alpha", bgAlpha)
                .putInt(p + "accent", accentIndex)
                .putInt(p + "scale", fontScale)
                .apply();
    }

    public static WidgetConfig loadWidgetStyle(Context context, int widgetId) {
        SharedPreferences sp = prefs(context);
        String p = W_PREFIX + widgetId + "_";
        int theme = sp.getInt(p + "theme", DEFAULT_THEME);
        int alpha = sp.getInt(p + "alpha", DEFAULT_BG_ALPHA);
        int accent = sp.getInt(p + "accent", DEFAULT_ACCENT_INDEX);
        int scale = sp.getInt(p + "scale", DEFAULT_FONT_SCALE);
        return new WidgetConfig(widgetId, "吉利星愿", WidgetConfig.DEFAULT_DATE,
                theme, alpha, accent, true, scale, WidgetConfig.DEFAULT_FONT_FAMILY_INDEX);
    }

    public static void deleteWidgetStyle(Context context, int widgetId) {
        String p = W_PREFIX + widgetId + "_";
        prefs(context).edit()
                .remove(p + "theme")
                .remove(p + "alpha")
                .remove(p + "accent")
                .remove(p + "scale")
                .apply();
    }
}
