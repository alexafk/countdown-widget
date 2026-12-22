package com.oneplus.countdownwidget;

import android.app.AlarmManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;

/**
 * 动态监听亮屏、解锁、熄屏、系统闹钟变更与亮屏期间的整分钟广播（ACTION_TIME_TICK）：
 * - 亮屏或解锁瞬间：立即完整刷新所有闹钟小组件，并开启每分钟整点自动刷新；
 * - 开关或修改闹钟瞬间：立即完整刷新；
 * - 熄屏瞬间：立即注销整分钟广播，熄屏期间零重绘、零唤醒、零耗电。
 */
public final class ScreenRefreshMonitor {

    private static boolean screenReceiverRegistered = false;
    private static boolean timeTickRegistered = false;

    private static final BroadcastReceiver SCREEN_RECEIVER = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) {
                return;
            }
            String action = intent.getAction();
            if (Intent.ACTION_SCREEN_ON.equals(action) || Intent.ACTION_USER_PRESENT.equals(action)) {
                if (!hasMonitoredWidgets(context)) {
                    unregisterAll(context);
                    AlarmMonitorService.stop(context);
                    AlarmWidgetRenderer.cancelTick(context);
                    return;
                }
                registerTimeTick(context);
                // 亮屏/解锁即刻刷新闹钟，并按冷却间隔自动静默更新天气
                if (hasActiveAlarmWidgets(context)) {
                    AlarmWidgetRenderer.updateAllWidgets(context, false);
                }
                if (hasActiveWeatherWidgets(context)) {
                    WeatherWidgetRenderer.refreshAllIfStale(context, false);
                }
            } else if (AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED.equals(action)) {
                if (!hasMonitoredWidgets(context)) {
                    unregisterAll(context);
                    AlarmMonitorService.stop(context);
                    AlarmWidgetRenderer.cancelTick(context);
                    return;
                }
                if (hasActiveAlarmWidgets(context) && AlarmWidgetRenderer.isScreenInteractive(context)) {
                    AlarmWidgetRenderer.updateAllWidgets(context, false);
                }
            } else if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                // 熄屏彻底注销整分钟广播，熄屏零刷新、零网络请求、零耗电
                unregisterTimeTick(context);
                if (AlarmMonitorService.isRunning()) {
                    AlarmWidgetRenderer.cancelTick(context);
                }
            }
        }
    };

    private static final BroadcastReceiver TIME_TICK_RECEIVER = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || !Intent.ACTION_TIME_TICK.equals(intent.getAction())) {
                return;
            }
            if (!AlarmWidgetRenderer.isScreenInteractive(context)) {
                unregisterTimeTick(context);
                return;
            }
            if (!hasMonitoredWidgets(context)) {
                unregisterAll(context);
                AlarmMonitorService.stop(context);
                AlarmWidgetRenderer.cancelTick(context);
                return;
            }
            if (hasActiveAlarmWidgets(context)
                    && AlarmWidgetRenderer.getNextAlarmTimeMillis(context) > System.currentTimeMillis()) {
                AlarmWidgetRenderer.updateAllWidgets(context, false);
            }
            if (hasActiveWeatherWidgets(context)) {
                WeatherWidgetRenderer.refreshAllIfStale(context, false);
            }
        }
    };

    private ScreenRefreshMonitor() {
    }

    /**
     * 确保动态监听状态与当前桌面小组件及亮灭屏状态一致。
     */
    public static synchronized void ensureRegistered(Context context) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        if (!hasMonitoredWidgets(appCtx)) {
            unregisterAll(appCtx);
            AlarmWidgetRenderer.cancelTick(appCtx);
            return;
        }
        if (!screenReceiverRegistered) {
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_USER_PRESENT);
            filter.addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED);
            registerCompat(appCtx, SCREEN_RECEIVER, filter);
            screenReceiverRegistered = true;
        }
        if (AlarmWidgetRenderer.isScreenInteractive(appCtx)) {
            registerTimeTick(appCtx);
        } else {
            unregisterTimeTick(appCtx);
        }
    }

    public static synchronized void unregisterAll(Context context) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        unregisterTimeTick(appCtx);
        if (screenReceiverRegistered) {
            try {
                appCtx.unregisterReceiver(SCREEN_RECEIVER);
            } catch (IllegalArgumentException ignored) {
            }
            screenReceiverRegistered = false;
        }
    }

    private static synchronized void registerTimeTick(Context context) {
        if (timeTickRegistered) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        IntentFilter filter = new IntentFilter(Intent.ACTION_TIME_TICK);
        registerCompat(appCtx, TIME_TICK_RECEIVER, filter);
        timeTickRegistered = true;
    }

    private static synchronized void unregisterTimeTick(Context context) {
        if (!timeTickRegistered) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        try {
            appCtx.unregisterReceiver(TIME_TICK_RECEIVER);
        } catch (IllegalArgumentException ignored) {
        }
        timeTickRegistered = false;
    }

    private static void registerCompat(Context appCtx, BroadcastReceiver receiver, IntentFilter filter) {
        if (Build.VERSION.SDK_INT >= 33) {
            appCtx.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            appCtx.registerReceiver(receiver, filter);
        }
    }

    private static boolean hasActiveAlarmWidgets(Context context) {
        return AlarmWidgetRenderer.getAllPlacedAlarmWidgetIds(context).length > 0;
    }

    private static boolean hasActiveWeatherWidgets(Context context) {
        return WeatherWidgetRenderer.getAllPlacedWeatherWidgetIds(context).length > 0;
    }

    private static boolean hasMonitoredWidgets(Context context) {
        return hasActiveAlarmWidgets(context) || hasActiveWeatherWidgets(context);
    }
}
