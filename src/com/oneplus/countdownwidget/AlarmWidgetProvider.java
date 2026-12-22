package com.oneplus.countdownwidget;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.os.Bundle;

/**
 * “下一个闹钟”桌面小工具的 AppWidgetProvider。
 */
public class AlarmWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        AlarmWidgetRenderer.updateAllWidgets(context, false);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager appWidgetManager,
                                          int appWidgetId, Bundle newOptions) {
        AlarmWidgetRenderer.updateWidget(context, appWidgetManager, appWidgetId);
    }

    @Override
    public void onDeleted(Context context, int[] appWidgetIds) {
        for (int widgetId : appWidgetIds) {
            WidgetPreferences.delete(context, widgetId);
        }
        AlarmMonitorService.syncState(context);
        ScreenRefreshMonitor.ensureRegistered(context);
        if (AlarmWidgetRenderer.getAllPlacedAlarmWidgetIds(context).length == 0) {
            AlarmWidgetRenderer.cancelTick(context);
        }
    }

    @Override
    public void onEnabled(Context context) {
        AlarmMonitorService.syncState(context);
        ScreenRefreshMonitor.ensureRegistered(context);
        AlarmWidgetRenderer.updateAllWidgets(context, false);
    }

    @Override
    public void onDisabled(Context context) {
        AlarmMonitorService.syncState(context);
        ScreenRefreshMonitor.ensureRegistered(context);
        if (AlarmWidgetRenderer.getAllPlacedAlarmWidgetIds(context).length == 0) {
            AlarmWidgetRenderer.cancelTick(context);
        }
    }
}
