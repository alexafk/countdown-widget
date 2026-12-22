package com.oneplus.countdownwidget;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.os.Bundle;

/**
 * “时钟 + 实时天气”桌面小工具 Provider（默认 4×2，可自由缩放）。
 */
public class WeatherWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int widgetId : appWidgetIds) {
            WeatherWidgetRenderer.updateWidget(context, appWidgetManager, widgetId);
        }
        AlarmMonitorService.syncState(context);
        ScreenRefreshMonitor.ensureRegistered(context);
        if (AlarmWidgetRenderer.isScreenInteractive(context)) {
            WeatherWidgetRenderer.refreshAllIfStale(context, false);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager appWidgetManager,
                                          int appWidgetId, Bundle newOptions) {
        WeatherWidgetRenderer.updateWidget(context, appWidgetManager, appWidgetId);
    }

    @Override
    public void onDeleted(Context context, int[] appWidgetIds) {
        for (int widgetId : appWidgetIds) {
            WeatherPreferences.delete(context, widgetId);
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
