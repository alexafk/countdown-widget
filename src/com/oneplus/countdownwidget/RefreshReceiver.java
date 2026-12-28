package com.oneplus.countdownwidget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/**
 * 接收跨午夜、闹钟变化、日期变化、手动改时间、时区切换、开机及覆盖安装广播，刷新所有小工具。
 */
public class RefreshReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        String action = intent.getAction();
        if (RefreshScheduler.ACTION_WEATHER_MANUAL_REFRESH.equals(action)) {
            AlarmMonitorService.syncState(context);
            ScreenRefreshMonitor.ensureRegistered(context);
            Toast.makeText(context, "正在刷新天气…", Toast.LENGTH_SHORT).show();
            WeatherWidgetRenderer.refreshAllIfStale(context, true);
            return;
        }
        if (RefreshScheduler.ACTION_ALARM_REFRESH.equals(action)) {
            AlarmMonitorService.syncState(context);
            ScreenRefreshMonitor.ensureRegistered(context);
            // 熄屏时不重绘
            if (!AlarmWidgetRenderer.isScreenInteractive(context)) {
                if (AlarmMonitorService.isRunning()) {
                    AlarmWidgetRenderer.cancelTick(context);
                } else if (AlarmWidgetRenderer.getAllPlacedAlarmWidgetIds(context).length > 0
                        && AlarmWidgetRenderer.getNextAlarmTimeMillis(context) > System.currentTimeMillis()) {
                    AlarmWidgetRenderer.scheduleNextMinuteTick(context);
                } else {
                    AlarmWidgetRenderer.cancelTick(context);
                }
                return;
            }
            AlarmWidgetRenderer.updateAllWidgets(context, false);
            return;
        }
        if (Intent.ACTION_USER_PRESENT.equals(action)) {
            AlarmMonitorService.syncState(context);
            ScreenRefreshMonitor.ensureRegistered(context);
            if (AlarmWidgetRenderer.getAllPlacedAlarmWidgetIds(context).length > 0) {
                AlarmWidgetRenderer.updateAllWidgets(context, false);
            }
            if (CarRangeWidgetRenderer.getAllPlacedCarWidgetIds(context).length > 0) {
                CarRangeWidgetRenderer.refreshAllIfStale(context, false, "USER_PRESENT", 1);
            }
            return;
        }
        if ("android.app.action.NEXT_ALARM_CLOCK_CHANGED".equals(action)) {
            AlarmMonitorService.syncState(context);
            ScreenRefreshMonitor.ensureRegistered(context);
            if (AlarmWidgetRenderer.isScreenInteractive(context)) {
                AlarmWidgetRenderer.updateAllWidgets(context, false);
            }
            return;
        }
        boolean forceFull = "android.intent.action.BOOT_COMPLETED".equals(action)
                || "android.intent.action.MY_PACKAGE_REPLACED".equals(action);
        AlarmMonitorService.syncState(context);
        ScreenRefreshMonitor.ensureRegistered(context);
        WidgetRenderer.updateAllWidgets(context, !forceFull);
        AlarmWidgetRenderer.updateAllWidgets(context, !forceFull);
        WeatherWidgetRenderer.renderAllFromCache(context);
        CarRangeWidgetRenderer.renderAllFromCache(context);
        if (AlarmWidgetRenderer.isScreenInteractive(context)) {
            WeatherWidgetRenderer.refreshAllIfStale(context, false);
            CarRangeWidgetRenderer.refreshAllIfStale(context, false);
        }
    }
}
