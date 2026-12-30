package com.oneplus.countdownwidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.Toast;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 吉利星愿剩余续航桌面小组件渲染与按需静默刷新器。
 * - 显示格式：大号剩余续航数字 + 小字号 "KM"，副行 "82%"（充电中显示 "82% ⚡ 45分"）；
 * - 熄屏不刷新，亮屏且超过冷却间隔时异步拉取一次最新状态并自动滚动续期 Token。
 */
public final class CarRangeWidgetRenderer {

    private static final int REQUEST_CODE_CONFIG_BASE = 60000;
    private static final int REQUEST_CODE_LOCK = 61001;
    private static final int REQUEST_CODE_CLOSE_WIN = 61002;
    private static final long TOKEN_REFRESH_BUFFER_MS = 5 * 60_000L;
    private static final long MIN_ATTEMPT_COOLDOWN_MS = 60_000L;
    private static final long CONTROL_COOLDOWN_MS = 3_000L;
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final AtomicBoolean FETCHING = new AtomicBoolean(false);
    private static final AtomicBoolean CONTROLLING = new AtomicBoolean(false);
    private static volatile long lastAttemptAtMs = 0L;
    private static volatile long lastControlAtMs = 0L;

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
        long now = System.currentTimeMillis();
        boolean unlockedAlert = GeelyPreferences.isUnlockedAlertActive(context, now);
        boolean unclosedAlert = GeelyPreferences.isUnclosedAlertActive(context, now);
        float rangeSp = clamp(minDim * 0.30f, 16f, 40f) * scale;
        if (unclosedAlert) {
            // 仅在需要同排显示「未关窗」文字时微缩主数字；纯开锁图标保持主数字醒目
            rangeSp = Math.max(14f, rangeSp * 0.90f);
        }
        float unitSp = clamp(rangeSp * 0.36f, 8.5f, 15f);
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

        if (unlockedAlert) {
            int iconPx = Math.round(clamp(rangeSp * 0.85f, 15f, 28f) * density);
            views.setViewVisibility(R.id.car_widget_alert_icon, View.VISIBLE);
            views.setImageViewBitmap(R.id.car_widget_alert_icon, createUnlockedIconBitmap(iconPx));
            Intent lockIntent = new Intent(context, CarControlReceiver.class);
            lockIntent.setAction(CarControlReceiver.ACTION_REMOTE_LOCK);
            PendingIntent lockPi = PendingIntent.getBroadcast(
                    context,
                    REQUEST_CODE_LOCK,
                    lockIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(R.id.car_widget_alert_icon, lockPi);
        } else {
            views.setViewVisibility(R.id.car_widget_alert_icon, View.GONE);
        }

        if (unclosedAlert) {
            views.setViewVisibility(R.id.car_widget_alert, View.VISIBLE);
            views.setTextViewText(R.id.car_widget_alert, "未关窗");
            views.setTextColor(R.id.car_widget_alert, 0xFFFF3B30);
            views.setTextViewTextSize(R.id.car_widget_alert, TypedValue.COMPLEX_UNIT_SP,
                    clamp(unitSp * 1.0f, 9f, 13.5f));
            Intent closeIntent = new Intent(context, CarControlReceiver.class);
            closeIntent.setAction(CarControlReceiver.ACTION_REMOTE_CLOSE_WINDOW);
            PendingIntent closePi = PendingIntent.getBroadcast(
                    context,
                    REQUEST_CODE_CLOSE_WIN,
                    closeIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(R.id.car_widget_alert, closePi);
        } else {
            views.setViewVisibility(R.id.car_widget_alert, View.GONE);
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

    /**
     * 绘制高清红色「未锁车/开锁」图标（带柔和深色投影，保证在复杂花纹壁纸上依然醒目）。
     */
    public static Bitmap createUnlockedIconBitmap(int sizePx) {
        int size = Math.max(24, sizePx);
        float s = size;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        RectF bodyRect = new RectF(0.18f * s, 0.46f * s, 0.82f * s, 0.92f * s);
        float bodyRadius = 0.11f * s;
        // 锁梁外框：从左侧 (0.30, 0.48) 向上到圆弧顶，右侧在锁身顶部上方明显断开形成打开大缺口
        RectF shackleArc = new RectF(0.30f * s, 0.08f * s, 0.78f * s, 0.52f * s);
        float shackleStroke = 0.115f * s;

        Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadowPaint.setColor(0x99000000);
        float shOffset = 0.03f * s;

        // 投影层：锁身 + 锁梁
        shadowPaint.setStyle(Paint.Style.FILL);
        RectF shadowBody = new RectF(bodyRect);
        shadowBody.offset(0f, shOffset);
        canvas.drawRoundRect(shadowBody, bodyRadius, bodyRadius, shadowPaint);

        shadowPaint.setStyle(Paint.Style.STROKE);
        shadowPaint.setStrokeWidth(shackleStroke + 0.02f * s);
        shadowPaint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(0.30f * s, 0.48f * s + shOffset, 0.30f * s, 0.30f * s + shOffset, shadowPaint);
        RectF shadowArc = new RectF(shackleArc);
        shadowArc.offset(0f, shOffset);
        canvas.drawArc(shadowArc, 180f, 145f, false, shadowPaint);

        // 主体亮红色：锁梁 + 锁身
        Paint redPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        redPaint.setColor(0xFFFF3B30);
        redPaint.setStyle(Paint.Style.STROKE);
        redPaint.setStrokeWidth(shackleStroke);
        redPaint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(0.30f * s, 0.48f * s, 0.30f * s, 0.30f * s, redPaint);
        canvas.drawArc(shackleArc, 180f, 145f, false, redPaint);

        redPaint.setStyle(Paint.Style.FILL);
        canvas.drawRoundRect(bodyRect, bodyRadius, bodyRadius, redPaint);

        // 白色钥匙孔增强「锁」的辨识度
        Paint holePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        holePaint.setColor(0xF2FFFFFF);
        holePaint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(0.50f * s, 0.64f * s, 0.075f * s, holePaint);
        holePaint.setStyle(Paint.Style.STROKE);
        holePaint.setStrokeWidth(0.068f * s);
        holePaint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(0.50f * s, 0.66f * s, 0.50f * s, 0.79f * s, holePaint);

        return bmp;
    }

    /**
     * 异步执行远程锁车指令（RDL_2），并通过 Toast 轻提示结果及自动回查最新车况。
     */
    public static void executeRemoteLockAsync(
            final Context context, final Runnable onCommandDone, final Runnable onStateRefreshed) {
        final Context appCtx = context.getApplicationContext();
        if (!beginControlGuard(appCtx, onCommandDone)) {
            return;
        }
        showToast(appCtx, "正在发送远程锁车指令…", Toast.LENGTH_SHORT);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    sendXchangerCommandWithRetry(appCtx, "RDL_2", "start", "door", "all");
                    RefreshDiagnostics.recordEvent(appCtx, "CAR_CTRL", "已发送远程锁车指令");
                    showToast(appCtx, "✓ 已发送远程锁车指令", Toast.LENGTH_SHORT);
                    scheduleVerifyRefresh(appCtx, true, onStateRefreshed);
                } catch (Exception e) {
                    String msg = safeErrorMsg(e);
                    RefreshDiagnostics.recordEvent(appCtx, "CAR_CTRL", "远程锁车失败：" + msg);
                    showToast(appCtx, "✗ 锁车失败：" + msg, Toast.LENGTH_LONG);
                } finally {
                    CONTROLLING.set(false);
                    if (onCommandDone != null) {
                        onCommandDone.run();
                    }
                }
            }
        }).start();
    }

    /**
     * 异步执行远程关窗/关尾门指令（RWS_2 / RDL_2 trunk），仅前机盖打开时提示手动关闭。
     */
    public static void executeRemoteCloseWindowsAsync(
            final Context context, final Runnable onCommandDone, final Runnable onStateRefreshed) {
        final Context appCtx = context.getApplicationContext();
        if (!GeelyPreferences.isLoggedIn(appCtx) || GeelyPreferences.getVin(appCtx).isEmpty()) {
            showToast(appCtx, "尚未绑定车辆，请先打开配置页登录", Toast.LENGTH_SHORT);
            if (onCommandDone != null) {
                onCommandDone.run();
            }
            return;
        }
        final boolean winOpen = GeelyPreferences.isLastWinOpen(appCtx);
        final boolean trunkOpen = GeelyPreferences.isLastTrunkOpen(appCtx);
        final boolean hoodOpen = GeelyPreferences.isLastHoodOpen(appCtx);
        if (!winOpen && !trunkOpen && hoodOpen) {
            showToast(appCtx, "前机盖为机械结构，请手动关闭", Toast.LENGTH_LONG);
            if (onCommandDone != null) {
                onCommandDone.run();
            }
            return;
        }
        if (!beginControlGuard(appCtx, onCommandDone)) {
            return;
        }
        final boolean closeTrunkOnly = !winOpen && trunkOpen;
        showToast(appCtx,
                closeTrunkOnly ? "正在尝试远程关闭尾门…" : "正在发送远程关窗指令…",
                Toast.LENGTH_SHORT);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String resultMsg;
                    if (closeTrunkOnly) {
                        sendXchangerCommandWithRetry(appCtx, "RDL_2", "start", "target", "trunk");
                        resultMsg = "✓ 已发送远程关尾门指令";
                    } else {
                        sendXchangerCommandWithRetry(appCtx, "RWS_2", "stop", "target", "window");
                        resultMsg = "✓ 已发送远程关窗指令";
                        if (trunkOpen) {
                            try {
                                sendXchangerCommandWithRetry(appCtx, "RDL_2", "start", "target", "trunk");
                                resultMsg += "（已同步请求关尾门）";
                            } catch (Exception trunkEx) {
                                resultMsg += "（尾门请确认是否支持远程关闭）";
                            }
                        }
                    }
                    RefreshDiagnostics.recordEvent(appCtx, "CAR_CTRL", resultMsg);
                    showToast(appCtx, resultMsg, Toast.LENGTH_SHORT);
                    scheduleVerifyRefresh(appCtx, false, onStateRefreshed);
                } catch (Exception e) {
                    String msg = safeErrorMsg(e);
                    String actionLabel = closeTrunkOnly ? "关尾门" : "关窗";
                    RefreshDiagnostics.recordEvent(appCtx, "CAR_CTRL", "远程" + actionLabel + "失败：" + msg);
                    showToast(appCtx, "✗ " + actionLabel + "失败：" + msg, Toast.LENGTH_LONG);
                } finally {
                    CONTROLLING.set(false);
                    if (onCommandDone != null) {
                        onCommandDone.run();
                    }
                }
            }
        }).start();
    }

    private static boolean beginControlGuard(Context appCtx, Runnable onCommandDone) {
        if (!GeelyPreferences.isLoggedIn(appCtx) || GeelyPreferences.getVin(appCtx).isEmpty()) {
            showToast(appCtx, "尚未绑定车辆，请先打开配置页登录", Toast.LENGTH_SHORT);
            if (onCommandDone != null) {
                onCommandDone.run();
            }
            return false;
        }
        long now = System.currentTimeMillis();
        if ((now - lastControlAtMs) < CONTROL_COOLDOWN_MS) {
            showToast(appCtx, "指令已发送，请稍候", Toast.LENGTH_SHORT);
            if (onCommandDone != null) {
                onCommandDone.run();
            }
            return false;
        }
        if (!CONTROLLING.compareAndSet(false, true)) {
            showToast(appCtx, "控车指令执行中，请稍候", Toast.LENGTH_SHORT);
            if (onCommandDone != null) {
                onCommandDone.run();
            }
            return false;
        }
        lastControlAtMs = now;
        return true;
    }

    private static void sendXchangerCommandWithRetry(
            Context appCtx, String serviceId, String command, String paramKey, String paramValue) throws IOException {
        String sn = GeelyPreferences.getOrCreateDeviceSn(appCtx);
        String token = GeelyPreferences.getToken(appCtx);
        String refreshToken = GeelyPreferences.getRefreshToken(appCtx);
        long expireAt = GeelyPreferences.getExpireAt(appCtx);
        String vin = GeelyPreferences.getVin(appCtx);
        if (token.isEmpty() || System.currentTimeMillis() + TOKEN_REFRESH_BUFFER_MS >= expireAt) {
            GeelyApiClient.TokenResult tr = GeelyApiClient.refreshAccessToken(sn, refreshToken, token);
            token = tr.token;
            GeelyPreferences.saveTokenOnly(appCtx, tr.token, tr.refreshToken, tr.expireAtMillis);
            if (!tr.userId.isEmpty()) {
                GeelyPreferences.saveUserId(appCtx, tr.userId);
            }
        }
        String openUserId = GeelyPreferences.getUserId(appCtx);
        long now = System.currentTimeMillis();
        String jwt = GeelyPreferences.getXchangerJwt(appCtx);
        String uid = GeelyPreferences.getXchangerUserId(appCtx);
        long xExpireAt = GeelyPreferences.getXchangerExpireAt(appCtx);
        if (jwt.isEmpty() || now >= (xExpireAt - 86400_000L)) {
            GeelyApiClient.XchangerSession session =
                    GeelyApiClient.exchangeXchangerSession(sn, token, openUserId);
            jwt = session.jwt;
            uid = session.userId;
            GeelyPreferences.saveXchangerSession(appCtx, jwt, uid, session.expireAtMillis);
        }
        try {
            GeelyApiClient.sendXchangerCommand(sn, jwt, uid, vin, serviceId, command, paramKey, paramValue);
        } catch (GeelyApiClient.GeelyApiException e) {
            if (!"1402".equals(e.code)) {
                throw e;
            }
            GeelyPreferences.clearXchangerSession(appCtx);
            GeelyApiClient.XchangerSession session =
                    GeelyApiClient.exchangeXchangerSession(sn, token, openUserId);
            GeelyPreferences.saveXchangerSession(appCtx, session.jwt, session.userId, session.expireAtMillis);
            GeelyApiClient.sendXchangerCommand(
                    sn, session.jwt, session.userId, vin, serviceId, command, paramKey, paramValue);
        }
    }

    private static void scheduleVerifyRefresh(
            final Context appCtx, final boolean verifyLock, final Runnable onStateRefreshed) {
        MAIN_HANDLER.postDelayed(new Runnable() {
            @Override
            public void run() {
                verifyStatusAfterCommand(appCtx, verifyLock, true, onStateRefreshed);
            }
        }, 4_000L);
    }

    private static void verifyStatusAfterCommand(
            final Context appCtx, final boolean verifyLock, final boolean allowSecondRetry,
            final Runnable onStateRefreshed) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                String err = fetchAndCacheBlocking(appCtx);
                renderAllFromCache(appCtx);
                if (onStateRefreshed != null) {
                    MAIN_HANDLER.post(onStateRefreshed);
                }
                if (err != null) {
                    return;
                }
                boolean resolved = verifyLock
                        ? !GeelyPreferences.isLastUnlocked(appCtx)
                        : !GeelyPreferences.isLastUnclosed(appCtx);
                if (resolved) {
                    showToast(appCtx, verifyLock ? "✓ 车辆已落锁" : "✓ 窗盖已关闭", Toast.LENGTH_SHORT);
                } else if (allowSecondRetry) {
                    MAIN_HANDLER.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            verifyStatusAfterCommand(appCtx, verifyLock, false, onStateRefreshed);
                        }
                    }, 5_000L);
                }
            }
        }).start();
    }

    private static void showToast(final Context appCtx, final String message, final int duration) {
        MAIN_HANDLER.post(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(appCtx, message, duration).show();
            }
        });
    }

    private static String safeErrorMsg(Exception e) {
        String msg = e.getMessage();
        return (msg == null || msg.trim().isEmpty()) ? e.getClass().getSimpleName() : msg.trim();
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
