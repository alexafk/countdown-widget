package com.oneplus.countdownwidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 吉利星愿剩余续航桌面小组件渲染与按需静默刷新器。
 * - 显示格式：大号剩余续航数字 + 小字号 "KM"，副行 "82%"（充电中显示 "82% ⚡ 45分"）；
 * - 熄屏不刷新，亮屏且超过冷却间隔时异步拉取一次最新状态并自动滚动续期 Token。
 */
public final class CarRangeWidgetRenderer {

    private static final int REQUEST_CODE_CONFIG_BASE = 60000;
    private static final long TOKEN_REFRESH_BUFFER_MS = 5 * 60_000L;
    private static final long MIN_ATTEMPT_COOLDOWN_MS = 60_000L;
    private static final AtomicBoolean FETCHING = new AtomicBoolean(false);
    private static volatile long lastAttemptAtMs = 0L;

    private CarRangeWidgetRenderer() {
    }

    public static int[] getAllPlacedCarWidgetIds(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        return manager.getAppWidgetIds(new ComponentName(context, CarRangeWidgetProvider.class));
    }

    public static void updateWidget(Context context, AppWidgetManager manager, int widgetId) {
        WidgetConfig style = GeelyPreferences.loadWidgetStyle(context, widgetId);
        float density = context.getResources().getDisplayMetrics().density;

        Bundle options = manager.getAppWidgetOptions(widgetId);
        int widthDp = options != null ? options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) : 0;
        int heightDp = options != null ? options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) : 0;
        if (widthDp <= 0) {
            widthDp = 72;
        }
        if (heightDp <= 0) {
            heightDp = 72;
        }

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_car_range);
        WidgetRenderer.Palette palette = WidgetRenderer.resolvePalette(context, style);

        if (palette.transparent) {
            views.setViewVisibility(R.id.car_widget_bg, View.INVISIBLE);
        } else {
            views.setViewVisibility(R.id.car_widget_bg, View.VISIBLE);
            int bgW = Math.min(Math.round(Math.max(widthDp, 64) * density * 1.2f), 640);
            int bgH = Math.min(Math.round(Math.max(heightDp, 64) * density * 1.2f), 480);
            Bitmap card = WidgetRenderer.createCardBitmap(context, palette, bgW, bgH, 16f);
            views.setImageViewBitmap(R.id.car_widget_bg, card);
        }

        int rangeKm = GeelyPreferences.getRangeKm(context);
        int batteryPercent = GeelyPreferences.getBatteryPercent(context);
        int minutesToFull = GeelyPreferences.getMinutesToFull(context);

        float scale = Math.max(0.6f, Math.min(1.6f, style.fontScalePercent / 100f));
        float minDim = Math.min(widthDp, heightDp);
        String alertTag = GeelyPreferences.getAlertTag(context, System.currentTimeMillis());
        float rangeSp = clamp(minDim * 0.30f, 16f, 40f) * scale;
        if (!alertTag.isEmpty()) {
            // 有红字提醒时微缩主数字，保证 1×1 格子里「数字 + KM + 未锁车」同排完整展示
            rangeSp = Math.max(14f, rangeSp * 0.84f);
        }
        float unitSp = alertTag.isEmpty()
                ? clamp(rangeSp * 0.36f, 8.5f, 15f)
                : clamp(rangeSp * 0.36f, 8f, 14f);
        float subSp = clamp(minDim * 0.145f, 9f, 17f) * scale;

        int numColor = palette.valueColor;
        int unitColor = palette.transparent ? 0xE6FFFFFF : palette.subTextColor;
        int subColor = palette.transparent ? 0xE6FFFFFF : palette.subTextColor;

        views.setTextViewText(R.id.car_widget_range, GeelyFormatter.formatRangeNumber(rangeKm));
        views.setTextColor(R.id.car_widget_range, numColor);
        views.setTextViewTextSize(R.id.car_widget_range, TypedValue.COMPLEX_UNIT_SP, rangeSp);

        views.setTextViewText(R.id.car_widget_unit, "KM");
        views.setTextColor(R.id.car_widget_unit, unitColor);
        views.setTextViewTextSize(R.id.car_widget_unit, TypedValue.COMPLEX_UNIT_SP, unitSp);

        views.setInt(R.id.car_widget_content, "setGravity", WidgetRenderer.resolveGravity(style.textAlign));

        if (alertTag.isEmpty()) {
            views.setViewVisibility(R.id.car_widget_alert, View.GONE);
        } else {
            views.setViewVisibility(R.id.car_widget_alert, View.VISIBLE);
            views.setTextViewText(R.id.car_widget_alert, alertTag);
            views.setTextColor(R.id.car_widget_alert, 0xFFFF5252);
            views.setTextViewTextSize(R.id.car_widget_alert, TypedValue.COMPLEX_UNIT_SP,
                    clamp(unitSp * 0.92f, 8f, 12.5f));
        }

        views.setTextViewText(R.id.car_widget_sub, GeelyFormatter.formatSubLine(batteryPercent, minutesToFull));
        views.setTextColor(R.id.car_widget_sub, subColor);
        views.setTextViewTextSize(R.id.car_widget_sub, TypedValue.COMPLEX_UNIT_SP, subSp);

        Intent cfgIntent = new Intent(context, GeelyConfigActivity.class);
        cfgIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
        cfgIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent cfgPi = PendingIntent.getActivity(
                context,
                REQUEST_CODE_CONFIG_BASE + widgetId,
                cfgIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(R.id.car_widget_root, cfgPi);

        manager.updateAppWidget(widgetId, views);
    }

    public static void renderAllFromCache(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = getAllPlacedCarWidgetIds(context);
        for (int id : ids) {
            updateWidget(context, manager, id);
        }
    }

    public static void refreshAllIfStale(final Context context, final boolean force) {
        refreshAllIfStale(context, force, "AUTO", 1);
    }

    public static void refreshAllIfStale(final Context context, final boolean force,
                                         final String source, final int minIntervalMinutes) {
        final Context appCtx = context.getApplicationContext();
        if (!GeelyPreferences.isLoggedIn(appCtx)) {
            return;
        }
        if (getAllPlacedCarWidgetIds(appCtx).length == 0 && !force) {
            return;
        }
        long now = System.currentTimeMillis();
        if (!force) {
            if (!GeelyPreferences.isStale(appCtx, now, minIntervalMinutes)) {
                return;
            }
            if ((now - lastAttemptAtMs) < MIN_ATTEMPT_COOLDOWN_MS) {
                return;
            }
        }
        if (!FETCHING.compareAndSet(false, true)) {
            return;
        }
        lastAttemptAtMs = System.currentTimeMillis();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String err = fetchAndCacheBlocking(appCtx);
                    renderAllFromCache(appCtx);
                    if (err == null) {
                        int range = GeelyPreferences.getRangeKm(appCtx);
                        int soc = GeelyPreferences.getBatteryPercent(appCtx);
                        int mins = GeelyPreferences.getMinutesToFull(appCtx);
                        RefreshDiagnostics.recordEvent(appCtx, source,
                                "续航 -> " + GeelyFormatter.formatRangeNumber(range)
                                        + "KM " + GeelyFormatter.formatSubLine(soc, mins));
                    } else {
                        RefreshDiagnostics.recordEvent(appCtx, source, "续航刷新失败：" + err);
                    }
                } finally {
                    FETCHING.set(false);
                }
            }
        }).start();
    }

    /**
     * 阻塞拉取一次车辆状态并写入本地缓存；成功返回 null，失败返回错误文案。
     */
    public static String fetchAndCacheBlocking(Context context) {
        Context appCtx = context.getApplicationContext();
        if (!GeelyPreferences.isLoggedIn(appCtx)) {
            return "尚未登录副手机号";
        }
        String sn = GeelyPreferences.getOrCreateDeviceSn(appCtx);
        String token = GeelyPreferences.getToken(appCtx);
        String refreshToken = GeelyPreferences.getRefreshToken(appCtx);
        long expireAt = GeelyPreferences.getExpireAt(appCtx);

        try {
            if (token.isEmpty() || System.currentTimeMillis() + TOKEN_REFRESH_BUFFER_MS >= expireAt) {
                GeelyApiClient.TokenResult tr = GeelyApiClient.refreshAccessToken(sn, refreshToken, token);
                token = tr.token;
                refreshToken = tr.refreshToken;
                GeelyPreferences.saveTokenOnly(appCtx, tr.token, tr.refreshToken, tr.expireAtMillis);
                if (!tr.userId.isEmpty()) {
                    GeelyPreferences.saveUserId(appCtx, tr.userId);
                }
            }
            String vin = GeelyPreferences.getVin(appCtx);
            if (vin.isEmpty()) {
                GeelyApiClient.VehicleInfo car = GeelyApiClient.getPrimaryVehicle(sn, token);
                vin = car.vin;
                GeelyPreferences.saveVehicle(appCtx, car.vin, car.name);
            }
            String openUserId = GeelyPreferences.getUserId(appCtx);
            GeelyFormatter.VehicleStatus status;
            try {
                status = fetchStatusWithXchangerFallback(appCtx, sn, token, vin, openUserId);
            } catch (GeelyApiClient.GeelyApiException authEx) {
                if (!authEx.isAuthError()) {
                    throw authEx;
                }
                GeelyApiClient.TokenResult tr = GeelyApiClient.refreshAccessToken(sn, refreshToken, token);
                token = tr.token;
                GeelyPreferences.saveTokenOnly(appCtx, tr.token, tr.refreshToken, tr.expireAtMillis);
                if (!tr.userId.isEmpty()) {
                    GeelyPreferences.saveUserId(appCtx, tr.userId);
                    openUserId = tr.userId;
                }
                status = fetchStatusWithXchangerFallback(appCtx, sn, token, vin, openUserId);
            }
            GeelyPreferences.saveStatusCache(appCtx, status);
            return null;
        } catch (Exception e) {
            String msg = e.getMessage();
            if (msg == null || msg.trim().isEmpty()) {
                msg = e.getClass().getSimpleName();
            }
            GeelyPreferences.saveLastError(appCtx, msg.trim());
            return msg.trim();
        }
    }

    /**
     * 智能查询车辆状态：若已标记为 XCHANGER 车型则直接走 XCHANGER；
     * 否则先走 VC 接口，遇 B00000 自动切换并持久化为 XCHANGER 通道。
     */
    public static GeelyFormatter.VehicleStatus fetchStatusWithXchangerFallback(
            Context context, String sn, String token, String vin, String openUserId) throws IOException {
        Context appCtx = context.getApplicationContext();
        if (GeelyPreferences.isUseXchanger(appCtx)) {
            return fetchViaXchanger(appCtx, sn, token, vin, openUserId);
        }
        try {
            return GeelyApiClient.getVehicleStatus(sn, token, vin, openUserId);
        } catch (GeelyApiClient.GeelyApiException e) {
            String msg = e.getMessage() == null ? "" : e.getMessage();
            if ("B00000".equalsIgnoreCase(e.code) || msg.contains("B00000")) {
                GeelyPreferences.setUseXchanger(appCtx, true);
                return fetchViaXchanger(appCtx, sn, token, vin, openUserId);
            }
            throw e;
        }
    }

    private static GeelyFormatter.VehicleStatus fetchViaXchanger(
            Context appCtx, String sn, String token, String vin, String openUserId) throws IOException {
        long now = System.currentTimeMillis();
        String jwt = GeelyPreferences.getXchangerJwt(appCtx);
        String uid = GeelyPreferences.getXchangerUserId(appCtx);
        long expireAt = GeelyPreferences.getXchangerExpireAt(appCtx);
        if (jwt.isEmpty() || now >= (expireAt - 86400_000L)) {
            GeelyApiClient.XchangerSession session =
                    GeelyApiClient.exchangeXchangerSession(sn, token, openUserId);
            jwt = session.jwt;
            uid = session.userId;
            GeelyPreferences.saveXchangerSession(appCtx, jwt, uid, session.expireAtMillis);
        }
        try {
            return GeelyApiClient.getXchangerVehicleStatus(sn, jwt, uid, vin);
        } catch (GeelyApiClient.GeelyApiException e) {
            if (!"1402".equals(e.code)) {
                throw e;
            }
            GeelyPreferences.clearXchangerSession(appCtx);
            GeelyApiClient.XchangerSession session =
                    GeelyApiClient.exchangeXchangerSession(sn, token, openUserId);
            GeelyPreferences.saveXchangerSession(appCtx, session.jwt, session.userId, session.expireAtMillis);
            return GeelyApiClient.getXchangerVehicleStatus(sn, session.jwt, session.userId, vin);
        }
    }

    private static float clamp(float value, float min, float max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }
}
