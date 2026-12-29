package com.oneplus.countdownwidget;

import android.app.AlarmManager;
import android.app.KeyguardManager;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Display;

/**
 * 双通道监听亮屏、解锁、熄屏、系统闹钟变更与亮屏期间的整分钟广播（ACTION_TIME_TICK）：
 * 1. DisplayManager.DisplayListener 直连主屏幕电源状态变化，不经过系统广播队列，避免 ColorOS 广播调度延迟；
 * 2. 动态广播接收 SCREEN_ON / USER_PRESENT / SCREEN_OFF / NEXT_ALARM_CLOCK_CHANGED；
 * 3. 亮屏或解锁瞬间 150ms 防抖立即刷新，并在 600ms 后轻量化补刷一次兜底解锁动画；
 * 4. 熄屏瞬间立即注销整分钟广播并取消延迟任务，熄屏期间零重绘、零唤醒、零耗电。
 */
public final class ScreenRefreshMonitor {

    private static final long WAKE_DEBOUNCE_MS = 150L;
    private static final long UNLOCK_SETTLE_DELAY_MS = 600L;
    private static final long KEYGUARD_POLL_INTERVAL_MS = 400L;
    private static final int KEYGUARD_POLL_MAX_COUNT = 35;

    private static boolean screenReceiverRegistered = false;
    private static boolean timeTickRegistered = false;
    private static boolean displayListenerRegistered = false;
    private static boolean lastDisplayOn = true;
    private static long lastImmediateWakeRefreshMs = 0L;

    private static Context appContextRef;
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static Runnable pendingSettleRunnable;
    private static Runnable minuteTickRunnable;
    private static Runnable keyguardPollRunnable;
    private static int keyguardPollCount = 0;

    private static final DisplayManager.DisplayListener DISPLAY_LISTENER =
            new DisplayManager.DisplayListener() {
                @Override
                public void onDisplayAdded(int displayId) {
                }

                @Override
                public void onDisplayRemoved(int displayId) {
                }

                @Override
                public void onDisplayChanged(int displayId) {
                    if (displayId != Display.DEFAULT_DISPLAY || appContextRef == null) {
                        return;
                    }
                    boolean isOn = isDefaultDisplayOn(appContextRef);
                    if (isOn == lastDisplayOn) {
                        return;
                    }
                    lastDisplayOn = isOn;
                    if (isOn) {
                        onScreenWake(appContextRef, "DISPLAY_ON");
                    } else {
                        onScreenSleep(appContextRef, "DISPLAY_OFF");
                    }
                }
            };

    private static final BroadcastReceiver SCREEN_RECEIVER = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) {
                return;
            }
            String action = intent.getAction();
            if (Intent.ACTION_SCREEN_ON.equals(action)) {
                lastDisplayOn = true;
                onScreenWake(context, "SCREEN_ON");
            } else if (Intent.ACTION_USER_PRESENT.equals(action)) {
                lastDisplayOn = true;
                onScreenWake(context, "USER_PRESENT");
            } else if (AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED.equals(action)) {
                if (!hasMonitoredWidgets(context)) {
                    unregisterAll(context);
                    AlarmMonitorService.stop(context);
                    AlarmWidgetRenderer.cancelTick(context);
                    return;
                }
                if (hasActiveAlarmWidgets(context) && AlarmWidgetRenderer.isScreenInteractive(context)) {
                    AlarmWidgetRenderer.updateAllWidgets(context, false, "ALARM_CHANGED");
                }
            } else if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                lastDisplayOn = false;
                onScreenSleep(context, "SCREEN_OFF");
            } else if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(action)
                    || BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(action)) {
                CarBluetoothMonitor.onAclChanged(context, intent);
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
            long now = System.currentTimeMillis();
            if (hasActiveAlarmWidgets(context)
                    && (AlarmWidgetRenderer.getNextAlarmTimeMillis(context) > now
                    || RefreshDiagnostics.getLastRenderedAlarmMillis(context) > 0L)) {
                AlarmWidgetRenderer.updateAllWidgets(context, false, "TIME_TICK");
            }
            if (hasActiveWeatherWidgets(context)) {
                WeatherWidgetRenderer.refreshAllIfStale(context, false);
            }
            if (hasActiveCarWidgets(context)) {
                if (GeelyPreferences.hasPendingAlertTimer(context)) {
                    CarRangeWidgetRenderer.renderAllFromCache(context);
                }
                CarRangeWidgetRenderer.refreshAllIfStale(context, false, "TIME_TICK", 15);
            }
        }
    };

    private ScreenRefreshMonitor() {
    }

    public static synchronized boolean isScreenReceiverRegistered() {
        return screenReceiverRegistered;
    }

    public static synchronized boolean isDisplayListenerRegistered() {
        return displayListenerRegistered;
    }

    private static void onScreenWake(Context context, final String source) {
        final Context appCtx = context.getApplicationContext();
        if (!hasMonitoredWidgets(appCtx)) {
            unregisterAll(appCtx);
            AlarmMonitorService.stop(appCtx);
            AlarmWidgetRenderer.cancelTick(appCtx);
            return;
        }
        registerTimeTick(appCtx);
        scheduleInProcessMinuteTick(appCtx);

        if (hasActiveAlarmWidgets(appCtx)) {
            long nowElapsed = SystemClock.elapsedRealtime();
            if (nowElapsed - lastImmediateWakeRefreshMs >= WAKE_DEBOUNCE_MS) {
                lastImmediateWakeRefreshMs = nowElapsed;
                AlarmWidgetRenderer.updateAllWidgets(appCtx, false, source);
            }
            cancelPendingSettle();
            pendingSettleRunnable = new Runnable() {
                @Override
                public void run() {
                    if (AlarmWidgetRenderer.isScreenInteractive(appCtx) && hasActiveAlarmWidgets(appCtx)) {
                        AlarmWidgetRenderer.updateAllWidgets(appCtx, false, source + "+600ms");
                    }
                }
            };
            MAIN_HANDLER.postDelayed(pendingSettleRunnable, UNLOCK_SETTLE_DELAY_MS);
            if (isKeyguardLocked(appCtx)) {
                startKeyguardUnlockWatch(appCtx);
            } else {
                cancelKeyguardUnlockWatch();
            }
        }

        if (hasActiveWeatherWidgets(appCtx)) {
            WeatherWidgetRenderer.refreshAllIfStale(appCtx, false);
        }
        if (hasActiveCarWidgets(appCtx)) {
            if (GeelyPreferences.hasPendingAlertTimer(appCtx)) {
                CarRangeWidgetRenderer.renderAllFromCache(appCtx);
            }
            CarRangeWidgetRenderer.refreshAllIfStale(appCtx, false, source, 1);
        }
    }

    private static void onScreenSleep(Context context, String source) {
        cancelPendingSettle();
        cancelKeyguardUnlockWatch();
        cancelInProcessMinuteTick();
        unregisterTimeTick(context);
        RefreshDiagnostics.recordEvent(context, source, "熄屏暂停刷新");
        if (AlarmMonitorService.isRunning() || AlarmMonitorService.isStarting()) {
            AlarmWidgetRenderer.cancelTick(context);
        }
    }

    private static boolean isKeyguardLocked(Context context) {
        KeyguardManager km = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
        return km != null && km.isKeyguardLocked();
    }

    private static synchronized void startKeyguardUnlockWatch(final Context appCtx) {
        cancelKeyguardUnlockWatch();
        keyguardPollCount = 0;
        keyguardPollRunnable = new Runnable() {
            @Override
            public void run() {
                if (!AlarmWidgetRenderer.isScreenInteractive(appCtx) || !hasActiveAlarmWidgets(appCtx)) {
                    cancelKeyguardUnlockWatch();
                    return;
                }
                if (!isKeyguardLocked(appCtx)) {
                    cancelKeyguardUnlockWatch();
                    AlarmWidgetRenderer.updateAllWidgets(appCtx, false, "UNLOCK_DIRECT");
                    cancelPendingSettle();
                    pendingSettleRunnable = new Runnable() {
                        @Override
                        public void run() {
                            if (AlarmWidgetRenderer.isScreenInteractive(appCtx) && hasActiveAlarmWidgets(appCtx)) {
                                AlarmWidgetRenderer.updateAllWidgets(appCtx, false, "UNLOCK_SETTLE");
                            }
                        }
                    };
                    MAIN_HANDLER.postDelayed(pendingSettleRunnable, 400L);
                    return;
                }
                keyguardPollCount++;
                if (keyguardPollCount < KEYGUARD_POLL_MAX_COUNT) {
                    MAIN_HANDLER.postDelayed(this, KEYGUARD_POLL_INTERVAL_MS);
                } else {
                    cancelKeyguardUnlockWatch();
                }
            }
        };
        MAIN_HANDLER.postDelayed(keyguardPollRunnable, KEYGUARD_POLL_INTERVAL_MS);
    }

    private static synchronized void cancelKeyguardUnlockWatch() {
        if (keyguardPollRunnable != null) {
            MAIN_HANDLER.removeCallbacks(keyguardPollRunnable);
            keyguardPollRunnable = null;
        }
        keyguardPollCount = 0;
    }

    private static void cancelPendingSettle() {
        if (pendingSettleRunnable != null) {
            MAIN_HANDLER.removeCallbacks(pendingSettleRunnable);
            pendingSettleRunnable = null;
        }
    }

    private static synchronized void scheduleInProcessMinuteTick(final Context appCtx) {
        cancelInProcessMinuteTick();
        if (!AlarmWidgetRenderer.isScreenInteractive(appCtx) || !hasMonitoredWidgets(appCtx)) {
            return;
        }
        long now = System.currentTimeMillis();
        long delayMs = 60_000L - (now % 60_000L) + 1_000L;
        if (delayMs < 1_000L) {
            delayMs += 60_000L;
        }
        minuteTickRunnable = new Runnable() {
            @Override
            public void run() {
                if (!AlarmWidgetRenderer.isScreenInteractive(appCtx) || !hasMonitoredWidgets(appCtx)) {
                    cancelInProcessMinuteTick();
                    return;
                }
                long tickNow = System.currentTimeMillis();
                if (hasActiveAlarmWidgets(appCtx)
                        && (AlarmWidgetRenderer.getNextAlarmTimeMillis(appCtx) > tickNow
                        || RefreshDiagnostics.getLastRenderedAlarmMillis(appCtx) > 0L)) {
                    AlarmWidgetRenderer.updateAllWidgets(appCtx, false, "MINUTE_TICK");
                }
                if (hasActiveWeatherWidgets(appCtx)) {
                    WeatherWidgetRenderer.refreshAllIfStale(appCtx, false);
                }
                if (hasActiveCarWidgets(appCtx)) {
                    if (GeelyPreferences.hasPendingAlertTimer(appCtx)) {
                        CarRangeWidgetRenderer.renderAllFromCache(appCtx);
                    }
                    CarRangeWidgetRenderer.refreshAllIfStale(appCtx, false, "TIME_TICK", 15);
                }
                scheduleInProcessMinuteTick(appCtx);
            }
        };
        MAIN_HANDLER.postDelayed(minuteTickRunnable, delayMs);
    }

    private static synchronized void cancelInProcessMinuteTick() {
        if (minuteTickRunnable != null) {
            MAIN_HANDLER.removeCallbacks(minuteTickRunnable);
            minuteTickRunnable = null;
        }
    }

    private static boolean isDefaultDisplayOn(Context context) {
        DisplayManager dm = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
        if (dm == null) {
            return AlarmWidgetRenderer.isScreenInteractive(context);
        }
        Display display = dm.getDisplay(Display.DEFAULT_DISPLAY);
        if (display == null) {
            return AlarmWidgetRenderer.isScreenInteractive(context);
        }
        return display.getState() == Display.STATE_ON;
    }

    /**
     * 确保双通道监听状态与当前桌面小组件及亮灭屏状态一致。
     */
    public static synchronized void ensureRegistered(Context context) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        appContextRef = appCtx;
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
            filter.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
            filter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
            registerCompat(appCtx, SCREEN_RECEIVER, filter);
            screenReceiverRegistered = true;
        }
        if (hasActiveCarWidgets(appCtx) && GeelyPreferences.isCarBtBound(appCtx)) {
            CarBluetoothMonitor.syncCurrentConnectionAsync(appCtx, null);
        }
        if (!displayListenerRegistered) {
            DisplayManager dm = (DisplayManager) appCtx.getSystemService(Context.DISPLAY_SERVICE);
            if (dm != null) {
                lastDisplayOn = isDefaultDisplayOn(appCtx);
                dm.registerDisplayListener(DISPLAY_LISTENER, MAIN_HANDLER);
                displayListenerRegistered = true;
            }
        }
        if (AlarmWidgetRenderer.isScreenInteractive(appCtx)) {
            registerTimeTick(appCtx);
            scheduleInProcessMinuteTick(appCtx);
        } else {
            unregisterTimeTick(appCtx);
            cancelInProcessMinuteTick();
        }
    }

    public static synchronized void unregisterAll(Context context) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        cancelPendingSettle();
        cancelKeyguardUnlockWatch();
        cancelInProcessMinuteTick();
        unregisterTimeTick(appCtx);
        if (displayListenerRegistered) {
            DisplayManager dm = (DisplayManager) appCtx.getSystemService(Context.DISPLAY_SERVICE);
            if (dm != null) {
                try {
                    dm.unregisterDisplayListener(DISPLAY_LISTENER);
                } catch (Exception ignored) {
                }
            }
            displayListenerRegistered = false;
        }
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
            appCtx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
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

    private static boolean hasActiveCarWidgets(Context context) {
        return CarRangeWidgetRenderer.getAllPlacedCarWidgetIds(context).length > 0;
    }

    private static boolean hasMonitoredWidgets(Context context) {
        return hasActiveAlarmWidgets(context) || hasActiveWeatherWidgets(context) || hasActiveCarWidgets(context);
    }
}
