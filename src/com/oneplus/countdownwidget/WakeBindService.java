package com.oneplus.countdownwidget;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/**
 * 系统级亮屏唤醒防冻结绑定服务（零通知读取）：
 * - 在 AndroidManifest.xml 中通过 disabled_filter_types 禁用全部 4 类通知派发，不读取任何通知内容；
 * - 借用 Android 系统 NotificationManagerService (c:android) 的 BIND_FOREGROUND_SERVICE_WHILE_AWAKE 绑定：
 *   亮屏瞬间由 system_server 自动提升至 BOUND_FOREGROUND_SERVICE 并穿透 ColorOS OplusHansManager 解冻刷新，
 *   熄屏期间系统自动释放前台优先级，保持零唤醒、零耗电。
 */
public class WakeBindService extends NotificationListenerService {

    private static volatile boolean connected = false;

    public static boolean isConnected() {
        return connected;
    }

    /**
     * 检查用户是否已在系统设置中授予本应用亮屏绑定权限。
     */
    public static boolean isEnabled(Context context) {
        if (context == null) {
            return false;
        }
        String flat = Settings.Secure.getString(
                context.getContentResolver(), "enabled_notification_listeners");
        if (flat == null || flat.isEmpty()) {
            return false;
        }
        ComponentName cn = new ComponentName(context, WakeBindService.class);
        return flat.contains(cn.flattenToString()) || flat.contains(cn.flattenToShortString());
    }

    /**
     * 当已授权且桌面存在需监听的小组件时，确保系统重新建立绑定。
     */
    public static void syncRebindIfNeeded(Context context) {
        if (context == null || !isEnabled(context)) {
            return;
        }
        if (!AlarmMonitorService.hasMonitoredWidgets(context)) {
            return;
        }
        if (!connected) {
            try {
                requestRebind(new ComponentName(context, WakeBindService.class));
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * 打开本服务的专属系统授权开关页（Android 11+ 直达单应用详情页，低版本回退列表页）。
     */
    public static void openSettings(Context context) {
        if (context == null) {
            return;
        }
        ComponentName cn = new ComponentName(context, WakeBindService.class);
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Intent detail = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS);
                detail.putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, cn.flattenToString());
                detail.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(detail);
                return;
            } catch (Throwable ignored) {
            }
        }
        Intent list = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
        list.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(list);
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        connected = true;
        RefreshDiagnostics.recordEvent(this, "SYS_BIND", "系统亮屏防冻结绑定已连接");
        if (!AlarmMonitorService.hasMonitoredWidgets(this)) {
            try {
                requestUnbind();
            } catch (Throwable ignored) {
            }
            return;
        }
        AlarmMonitorService.syncState(this);
        ScreenRefreshMonitor.ensureRegistered(this);
        if (AlarmWidgetRenderer.isScreenInteractive(this)) {
            if (AlarmWidgetRenderer.getAllPlacedAlarmWidgetIds(this).length > 0) {
                AlarmWidgetRenderer.updateAllWidgets(this, false, "SYS_BIND");
            }
            if (CarRangeWidgetRenderer.getAllPlacedCarWidgetIds(this).length > 0) {
                CarRangeWidgetRenderer.refreshAllIfStale(this, false);
            }
        }
    }

    @Override
    public void onListenerDisconnected() {
        connected = false;
        super.onListenerDisconnected();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        // 零隐私读取：不处理任何通知
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        // 零隐私读取：不处理任何通知
    }
}
