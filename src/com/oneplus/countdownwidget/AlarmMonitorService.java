package com.oneplus.countdownwidget;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/**
 * 极轻量静默监听前台服务（Android 14/15 specialUse 类型）：
 * - 防止进程进入 Android 15 Cached Apps Freezer 冻结状态，确保亮屏/解锁/改闹钟 0 延迟即刻刷新；
 * - 通知渠道使用 IMPORTANCE_MIN（无声音、无震动、状态栏无图标，可在系统通知设置中直接隐藏）；
 * - 熄屏期间不重绘、不唤醒 CPU；桌面无闹钟小组件时自动停止退出。
 */
public class AlarmMonitorService extends Service {

    public static final String CHANNEL_ID = "alarm_widget_monitor";
    private static final int NOTIFICATION_ID = 20261;

    private static volatile boolean running = false;
    private static volatile boolean starting = false;

    public static boolean isRunning() {
        return running;
    }

    public static boolean isStarting() {
        return starting;
    }

    public static boolean hasMonitoredWidgets(Context context) {
        return AlarmWidgetRenderer.getAllPlacedAlarmWidgetIds(context).length > 0
                || WeatherWidgetRenderer.getAllPlacedWeatherWidgetIds(context).length > 0
                || CarRangeWidgetRenderer.getAllPlacedCarWidgetIds(context).length > 0;
    }

    /**
     * 根据桌面是否存在闹钟或时钟天气小组件自动启动或停止服务。
     * 兼容 Android 12~17 后台启动限制，发生异常时记录原因并降级不崩溃。
     */
    public static void syncState(Context context) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        if (!hasMonitoredWidgets(appCtx)) {
            stop(appCtx);
            return;
        }
        WakeBindService.syncRebindIfNeeded(appCtx);
        if (running) {
            ScreenRefreshMonitor.ensureRegistered(appCtx);
            return;
        }
        Intent intent = new Intent(appCtx, AlarmMonitorService.class);
        starting = true;
        try {
            appCtx.startForegroundService(intent);
        } catch (Throwable t) {
            starting = false;
            RefreshDiagnostics.recordFgsError(appCtx, t);
        }
    }

    public static void stop(Context context) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        starting = false;
        try {
            appCtx.stopService(new Intent(appCtx, AlarmMonitorService.class));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        startForegroundCompat();
        running = true;
        starting = false;
        RefreshDiagnostics.clearFgsError(this);
        ScreenRefreshMonitor.ensureRegistered(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForegroundCompat();
        if (!hasMonitoredWidgets(this)) {
            running = false;
            starting = false;
            stopSelf();
            return START_NOT_STICKY;
        }
        running = true;
        starting = false;
        RefreshDiagnostics.clearFgsError(this);
        RefreshDiagnostics.recordEvent(this, "SERVICE", "亮屏监听服务已就绪");
        ScreenRefreshMonitor.ensureRegistered(this);
        // 既然服务已在运行，取消冗余的 AlarmManager 定时闹钟，完全交由亮屏/整分钟广播驱动
        AlarmWidgetRenderer.cancelTick(this);
        if (AlarmWidgetRenderer.isScreenInteractive(this)) {
            if (AlarmWidgetRenderer.getAllPlacedAlarmWidgetIds(this).length > 0) {
                AlarmWidgetRenderer.updateAllWidgets(this, false, "SERVICE_START");
            }
            if (CarRangeWidgetRenderer.getAllPlacedCarWidgetIds(this).length > 0) {
                CarRangeWidgetRenderer.refreshAllIfStale(this, false);
            }
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        starting = false;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void startForegroundCompat() {
        ensureNotificationChannel();

        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentPi = PendingIntent.getActivity(
                this,
                NOTIFICATION_ID,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Notification notification = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("1倒计时 · 亮屏刷新已启用")
                .setContentText("熄屏零耗电，亮屏即刻更新闹钟时间（长按可隐藏此通知）")
                .setOngoing(true)
                .setShowWhen(false)
                .setContentIntent(contentPi)
                .build();

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void ensureNotificationChannel() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        if (nm.getNotificationChannel(CHANNEL_ID) != null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "闹钟小组件亮屏刷新",
                NotificationManager.IMPORTANCE_MIN
        );
        channel.setDescription("保持亮屏/解锁瞬间 0 延迟更新闹钟小组件，熄屏时不耗电；关闭此通知不影响刷新。");
        channel.setShowBadge(false);
        channel.enableLights(false);
        channel.enableVibration(false);
        channel.setSound(null, null);
        nm.createNotificationChannel(channel);
    }
}
