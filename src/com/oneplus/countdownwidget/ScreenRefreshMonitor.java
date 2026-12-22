package com.oneplus.countdownwidget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;

/**
 * 动态监听亮屏、解锁、熄屏与亮屏期间的整分钟广播（ACTION_TIME_TICK）：
 * - 亮屏或解锁瞬间：立即刷新所有闹钟小组件，并开启每分钟整点自动刷新；
 * - 熄屏瞬间：立即注销整分钟广播并取消 AlarmManager 定时任务，熄屏零刷新、零耗电。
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
                if (!hasActiveAlarmWidgets(context)) {
                    unregisterAll(context);
                    AlarmWidgetRenderer.cancelTick(context);
                    return;
                }
                registerTimeTick(context);
                // 亮屏/解锁即刻刷新，复用已有背景 Bitmap
                AlarmWidgetRenderer.updateAllWidgets(context, true);
            } else if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                // 熄屏停止一切分钟级刷新与 AlarmManager 兜底闹钟
                unregisterTimeTick(context);
                AlarmWidgetRenderer.cancelTick(context);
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
                AlarmWidgetRenderer.cancelTick(context);
                return;
            }
            if (!hasActiveAlarmWidgets(context)) {
                unregisterAll(context);
                AlarmWidgetRenderer.cancelTick(context);
                return;
            }
            AlarmWidgetRenderer.updateAllWidgets(context, true);
        }
    };

    private ScreenRefreshMonitor() {
    }

    /**
     * 确保监听状态与当前桌面小组件及亮灭屏状态一致。
     */
    public static synchronized void ensureRegistered(Context context) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        if (!hasActiveAlarmWidgets(appCtx)) {
            unregisterAll(appCtx);
            AlarmWidgetRenderer.cancelTick(appCtx);
            return;
        }
        if (!screenReceiverRegistered) {
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_USER_PRESENT);
            registerCompat(appCtx, SCREEN_RECEIVER, filter);
            screenReceiverRegistered = true;
        }
        if (AlarmWidgetRenderer.isScreenInteractive(appCtx)) {
            registerTimeTick(appCtx);
        } else {
            unregisterTimeTick(appCtx);
            AlarmWidgetRenderer.cancelTick(appCtx);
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
}
