package com.oneplus.countdownwidget;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.os.Bundle;

/**
 * 吉利星愿 1×1 剩余续航桌面小工具 Provider（拖到桌面后仍可自由缩放）。
 */
public class CarRangeWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        AlarmMonitorService.syncState(context);
        ScreenRefreshMonitor.ensureRegistered(context);
        for (int widgetId : appWidgetIds) {
            CarRangeWidgetRenderer.updateWidget(context, appWidgetManager, widgetId);
        }
        if (AlarmWidgetRenderer.isScreenInteractive(context)) {
            CarRangeWidgetRenderer.refreshAllIfStale(context, false);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager appWidgetManager,
                                          int appWidgetId, Bundle newOptions) {
        CarRangeWidgetRenderer.updateWidget(context, appWidgetManager, appWidgetId);
    }

    @Override
    public void onDeleted(Context context, int[] appWidgetIds) {
        for (int widgetId : appWidgetIds) {
            GeelyPreferences.deleteWidgetStyle(context, widgetId);
        }
        AlarmMonitorService.syncState(context);
        ScreenRefreshMonitor.ensureRegistered(context);
    }

    @Override
    public void onEnabled(Context context) {
        AlarmMonitorService.syncState(context);
        ScreenRefreshMonitor.ensureRegistered(context);
    }

    @Override
    public void onDisabled(Context context) {
        AlarmMonitorService.syncState(context);
        ScreenRefreshMonitor.ensureRegistered(context);
    }
}
