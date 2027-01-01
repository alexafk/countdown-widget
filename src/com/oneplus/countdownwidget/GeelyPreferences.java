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
    private static final String KEY_UNLOCKED_SINCE_MS = "unlocked_since_ms";
    private static final String KEY_UNCLOSED_SINCE_MS = "unclosed_since_ms";
    private static final String KEY_LAST_PARKED_OFF = "last_parked_off";
    private static final String KEY_LAST_UNLOCKED = "last_unlocked";
    private static final String KEY_LAST_UNCLOSED = "last_unclosed";
    private static final String KEY_LAST_WIN_OPEN = "last_win_open";
    private static final String KEY_LAST_TRUNK_OPEN = "last_trunk_open";
    private static final String KEY_LAST_HOOD_OPEN = "last_hood_open";
    private static final String KEY_SAFETY_SUMMARY = "safety_summary";
    private static final String KEY_LAST_UNLOCKED_NORMAL_MS = "last_unlocked_normal_ms";
    private static final String KEY_LAST_UNCLOSED_NORMAL_MS = "last_unclosed_normal_ms";
    private static final String KEY_CAR_BT_ADDRESS = "car_bt_address";
    private static final String KEY_CAR_BT_NAME = "car_bt_name";
    private static final String KEY_BT_IN_CAR = "bt_in_car";
    private static final String KEY_BT_LEFT_CAR_AT_MS = "bt_left_car_at_ms";

    private static final String KEY_REFRESH_INTERVAL = "refresh_interval_min";
    private static final String KEY_REFRESH_INTERVAL_V2 = "refresh_interval_min_v2";

    private static final String W_PREFIX = "cw_";

    public static final int DEFAULT_REFRESH_MINUTES = 1;
    public static final int DEFAULT_THEME = WidgetConfig.THEME_TRANSPARENT;
    public static final int DEFAULT_BG_ALPHA = 55;
    public static final int DEFAULT_ACCENT_INDEX = 4; // 纯白
    public static final int DEFAULT_FONT_SCALE = 100;
    public static final int DEFAULT_TEXT_ALIGN = WidgetConfig.ALIGN_CENTER;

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
        SharedPreferences sp = prefs(context);
        String oldRefresh = sp.getString(KEY_REFRESH_TOKEN, "");
        String newRefresh = refreshToken == null ? "" : refreshToken.trim();
        SharedPreferences.Editor ed = sp.edit()
                .putString(KEY_TOKEN, token == null ? "" : token.trim())
                .putLong(KEY_EXPIRE_AT, expireAtMillis);
        boolean refreshChanged = !newRefresh.isEmpty() && !newRefresh.equals(oldRefresh);
        if (!newRefresh.isEmpty()) {
            ed.putString(KEY_REFRESH_TOKEN, newRefresh);
        }
        ed.apply();
        if (refreshChanged) {
            WebDavBackupManager.autoBackupIfEnabledAsync(context, "Token滚动续期");
        }
    }

    /**
     * 从加密云备份原子恢复吉利全部核心配置（不触发反向自动备份）。
     */
    public static void restoreFullConfig(
            Context context,
            String phone, String deviceSn, String token, String refreshToken, long expireAtMillis,
            String userId, String vin, String vehicleName,
            boolean useXchanger, String xchangerJwt, String xchangerUid, long xchangerExpireAt,
            int refreshIntervalMin, String carBtAddress, String carBtName) {
        SharedPreferences.Editor ed = prefs(context).edit()
                .putString(KEY_PHONE, phone == null ? "" : phone.trim())
                .putString(KEY_TOKEN, token == null ? "" : token.trim())
                .putString(KEY_REFRESH_TOKEN, refreshToken == null ? "" : refreshToken.trim())
                .putLong(KEY_EXPIRE_AT, expireAtMillis)
                .putString(KEY_USER_ID, userId == null ? "" : userId.trim())
                .putString(KEY_VIN, vin == null ? "" : vin.trim())
                .putString(KEY_VEHICLE_NAME,
                        (vehicleName == null || vehicleName.trim().isEmpty()) ? "吉利星愿" : vehicleName.trim())
                .putBoolean(KEY_USE_XCHANGER, useXchanger)
                .putString(KEY_XCHANGER_JWT, xchangerJwt == null ? "" : xchangerJwt.trim())
                .putString(KEY_XCHANGER_UID, xchangerUid == null ? "" : xchangerUid.trim())
                .putLong(KEY_XCHANGER_EXPIRE_AT, xchangerExpireAt)
                .putInt(KEY_REFRESH_INTERVAL_V2, Math.max(1, refreshIntervalMin))
                .putString(KEY_CAR_BT_ADDRESS, carBtAddress == null ? "" : carBtAddress.trim())
                .putString(KEY_CAR_BT_NAME, carBtName == null ? "" : carBtName.trim())
                .putString(KEY_LAST_ERROR, "");
        if (deviceSn != null && !deviceSn.trim().isEmpty()) {
            ed.putString(KEY_DEVICE_SN, deviceSn.trim());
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
        SharedPreferences sp = prefs(context);
        long now = status.fetchedAt > 0L ? status.fetchedAt : System.currentTimeMillis();
        int prevOdo = sp.getInt(KEY_ODOMETER_KM, GeelyFormatter.UNKNOWN_INT);
        long prevUnlockedSince = sp.getLong(KEY_UNLOCKED_SINCE_MS, 0L);
        long prevUnclosedSince = sp.getLong(KEY_UNCLOSED_SINCE_MS, 0L);
        if (status.odometerKm > 0 && prevOdo > 0 && status.odometerKm > prevOdo) {
            // 里程增长说明车辆发生过移动，清空旧告警起点避免跨行程累计
            prevUnlockedSince = 0L;
            prevUnclosedSince = 0L;
        }
        boolean btBound = isCarBtBound(context);
        boolean inCar = btBound && sp.getBoolean(KEY_BT_IN_CAR, false);
        long leftCarAt = btBound ? sp.getLong(KEY_BT_LEFT_CAR_AT_MS, 0L) : 0L;
        long lastUnlockedNormal = sp.getLong(KEY_LAST_UNLOCKED_NORMAL_MS, 0L);
        long lastUnclosedNormal = sp.getLong(KEY_LAST_UNCLOSED_NORMAL_MS, 0L);

        boolean unlockedActive = !inCar && status.parkedOff && status.unlocked;
        boolean unclosedActive = !inCar && status.parkedOff && status.unclosed;
        long nextUnlockedSince = GeelyFormatter.resolveAlertSince(
                unlockedActive, prevUnlockedSince, leftCarAt, lastUnlockedNormal, now);
        long nextUnclosedSince = GeelyFormatter.resolveAlertSince(
                unclosedActive, prevUnclosedSince, leftCarAt, lastUnclosedNormal, now);

        SharedPreferences.Editor ed = sp.edit()
                .putInt(KEY_RANGE_KM, status.rangeKm)
                .putInt(KEY_BATTERY_PERCENT, status.batteryPercent)
                .putInt(KEY_MINUTES_TO_FULL, status.minutesToFull)
                .putInt(KEY_ODOMETER_KM, status.odometerKm)
                .putLong(KEY_UPDATED_AT, status.fetchedAt)
                .putBoolean(KEY_LAST_PARKED_OFF, status.parkedOff)
                .putBoolean(KEY_LAST_UNLOCKED, status.unlocked)
                .putBoolean(KEY_LAST_UNCLOSED, status.unclosed)
                .putBoolean(KEY_LAST_WIN_OPEN, status.winOpen)
                .putBoolean(KEY_LAST_TRUNK_OPEN, status.trunkOpen)
                .putBoolean(KEY_LAST_HOOD_OPEN, status.hoodOpen)
                .putLong(KEY_UNLOCKED_SINCE_MS, nextUnlockedSince)
                .putLong(KEY_UNCLOSED_SINCE_MS, nextUnclosedSince)
                .putString(KEY_SAFETY_SUMMARY, status.safetySummary == null ? "" : status.safetySummary)
                .putString(KEY_LAST_ERROR, "");
        if (!status.unlocked || !status.parkedOff) {
            ed.putLong(KEY_LAST_UNLOCKED_NORMAL_MS, now);
        }
        if (!status.unclosed || !status.parkedOff) {
            ed.putLong(KEY_LAST_UNCLOSED_NORMAL_MS, now);
        }
        ed.apply();
    }

    public static String getSafetySummary(Context context) {
        return prefs(context).getString(KEY_SAFETY_SUMMARY, "");
    }

    public static long getUnlockedSinceMs(Context context) {
        return prefs(context).getLong(KEY_UNLOCKED_SINCE_MS, 0L);
    }

    public static long getUnclosedSinceMs(Context context) {
        return prefs(context).getLong(KEY_UNCLOSED_SINCE_MS, 0L);
    }

    public static boolean hasPendingAlertTimer(Context context) {
        SharedPreferences sp = prefs(context);
        return sp.getLong(KEY_UNLOCKED_SINCE_MS, 0L) > 0L
                || sp.getLong(KEY_UNCLOSED_SINCE_MS, 0L) > 0L;
    }

    public static String getCarBtAddress(Context context) {
        return prefs(context).getString(KEY_CAR_BT_ADDRESS, "");
    }

    public static String getCarBtName(Context context) {
        return prefs(context).getString(KEY_CAR_BT_NAME, "");
    }

    public static boolean isCarBtBound(Context context) {
        String addr = getCarBtAddress(context);
        return addr != null && !addr.trim().isEmpty();
    }

    public static void saveCarBtDevice(Context context, String address, String name) {
        prefs(context).edit()
                .putString(KEY_CAR_BT_ADDRESS, address == null ? "" : address.trim())
                .putString(KEY_CAR_BT_NAME, name == null ? "" : name.trim())
                .apply();
    }

    public static void clearCarBtDevice(Context context) {
        prefs(context).edit()
                .remove(KEY_CAR_BT_ADDRESS)
                .remove(KEY_CAR_BT_NAME)
                .remove(KEY_BT_IN_CAR)
                .remove(KEY_BT_LEFT_CAR_AT_MS)
                .apply();
    }

    public static boolean isBtInCar(Context context) {
        return prefs(context).getBoolean(KEY_BT_IN_CAR, false);
    }

    public static long getBtLeftCarAtMs(Context context) {
        return prefs(context).getLong(KEY_BT_LEFT_CAR_AT_MS, 0L);
    }

    /**
     * 检测到车载蓝牙连接（用户在车内），清空未锁车/未关窗计时与离车时间戳。
     */
    public static void onCarBtConnected(Context context) {
        prefs(context).edit()
                .putBoolean(KEY_BT_IN_CAR, true)
                .putLong(KEY_BT_LEFT_CAR_AT_MS, 0L)
                .putLong(KEY_UNLOCKED_SINCE_MS, 0L)
                .putLong(KEY_UNCLOSED_SINCE_MS, 0L)
                .apply();
    }

    /**
     * 检测到车载蓝牙断开（用户已离车），记录离车时间戳供下次状态刷新借用。
     */
    public static void onCarBtDisconnected(Context context, long nowMillis) {
        prefs(context).edit()
                .putBoolean(KEY_BT_IN_CAR, false)
                .putLong(KEY_BT_LEFT_CAR_AT_MS, nowMillis)
                .apply();
    }

    /**
     * 蓝牙 Profile 连接状态主动校准：仅在状态从在车内变为离线时补记离车时间，避免覆盖已有记录或凭空伪造时间。
     */
    public static void setBtInCarSynced(Context context, boolean inCar, long nowMillis) {
        if (inCar) {
            onCarBtConnected(context);
            return;
        }
        SharedPreferences sp = prefs(context);
        boolean wasInCar = sp.getBoolean(KEY_BT_IN_CAR, false);
        long prevLeft = sp.getLong(KEY_BT_LEFT_CAR_AT_MS, 0L);
        SharedPreferences.Editor ed = sp.edit().putBoolean(KEY_BT_IN_CAR, false);
        if (wasInCar && prevLeft == 0L) {
            ed.putLong(KEY_BT_LEFT_CAR_AT_MS, nowMillis);
        }
        ed.apply();
    }

    public static boolean isLastParkedOff(Context context) {
        return prefs(context).getBoolean(KEY_LAST_PARKED_OFF, false);
    }

    public static boolean isLastUnlocked(Context context) {
        return prefs(context).getBoolean(KEY_LAST_UNLOCKED, false);
    }

    public static boolean isLastUnclosed(Context context) {
        return prefs(context).getBoolean(KEY_LAST_UNCLOSED, false);
    }

    public static boolean isLastWinOpen(Context context) {
        return prefs(context).getBoolean(KEY_LAST_WIN_OPEN, false);
    }

    public static boolean isLastTrunkOpen(Context context) {
        return prefs(context).getBoolean(KEY_LAST_TRUNK_OPEN, false);
    }

    public static boolean isLastHoodOpen(Context context) {
        return prefs(context).getBoolean(KEY_LAST_HOOD_OPEN, false);
    }

    public static boolean isUnlockedAlertActive(Context context, long nowMillis) {
        if (isCarBtBound(context) && isBtInCar(context)) {
            return false;
        }
        long since = prefs(context).getLong(KEY_UNLOCKED_SINCE_MS, 0L);
        return GeelyFormatter.isAlertTriggered(since, nowMillis, GeelyFormatter.ALERT_DURATION_MS);
    }

    public static boolean isUnclosedAlertActive(Context context, long nowMillis) {
        if (isCarBtBound(context) && isBtInCar(context)) {
            return false;
        }
        long since = prefs(context).getLong(KEY_UNCLOSED_SINCE_MS, 0L);
        return GeelyFormatter.isAlertTriggered(since, nowMillis, GeelyFormatter.ALERT_DURATION_MS);
    }

    public static String getAlertTag(Context context, long nowMillis) {
        if (isCarBtBound(context) && isBtInCar(context)) {
            return "";
        }
        return GeelyFormatter.formatAlertTag(
                isUnlockedAlertActive(context, nowMillis),
                isUnclosedAlertActive(context, nowMillis));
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
                .remove(KEY_UNLOCKED_SINCE_MS)
                .remove(KEY_UNCLOSED_SINCE_MS)
                .remove(KEY_LAST_PARKED_OFF)
                .remove(KEY_LAST_UNLOCKED)
                .remove(KEY_LAST_UNCLOSED)
                .remove(KEY_LAST_WIN_OPEN)
                .remove(KEY_LAST_TRUNK_OPEN)
                .remove(KEY_LAST_HOOD_OPEN)
                .remove(KEY_SAFETY_SUMMARY)
                .remove(KEY_LAST_UNLOCKED_NORMAL_MS)
                .remove(KEY_LAST_UNCLOSED_NORMAL_MS)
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
        saveWidgetStyle(context, widgetId, themeMode, bgAlpha, accentIndex, fontScale, DEFAULT_TEXT_ALIGN);
    }

    public static void saveWidgetStyle(Context context, int widgetId,
                                       int themeMode, int bgAlpha, int accentIndex, int fontScale, int textAlign) {
        String p = W_PREFIX + widgetId + "_";
        prefs(context).edit()
                .putInt(p + "theme", themeMode)
                .putInt(p + "alpha", bgAlpha)
                .putInt(p + "accent", accentIndex)
                .putInt(p + "scale", fontScale)
                .putInt(p + "align", textAlign)
                .apply();
    }

    public static WidgetConfig loadWidgetStyle(Context context, int widgetId) {
        SharedPreferences sp = prefs(context);
        String p = W_PREFIX + widgetId + "_";
        int theme = sp.getInt(p + "theme", DEFAULT_THEME);
        int alpha = sp.getInt(p + "alpha", DEFAULT_BG_ALPHA);
        int accent = sp.getInt(p + "accent", DEFAULT_ACCENT_INDEX);
        int scale = sp.getInt(p + "scale", DEFAULT_FONT_SCALE);
        int align = sp.getInt(p + "align", DEFAULT_TEXT_ALIGN);
        return new WidgetConfig(widgetId, "吉利星愿", WidgetConfig.DEFAULT_DATE,
                theme, alpha, accent, true, scale, WidgetConfig.DEFAULT_FONT_FAMILY_INDEX, align);
    }

    public static void deleteWidgetStyle(Context context, int widgetId) {
        String p = W_PREFIX + widgetId + "_";
        prefs(context).edit()
                .remove(p + "theme")
                .remove(p + "alpha")
                .remove(p + "accent")
                .remove(p + "scale")
                .remove(p + "align")
                .apply();
    }
}
