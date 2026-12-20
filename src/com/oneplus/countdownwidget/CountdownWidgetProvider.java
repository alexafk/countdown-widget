package com.oneplus.countdownwidget;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.os.Bundle;

/**
 * 桌面倒计时小工具的 AppWidgetProvider。
 */
public class CountdownWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int widgetId : appWidgetIds) {
            WidgetRenderer.updateWidget(context, appWidgetManager, widgetId);
        }
        RefreshScheduler.scheduleNextMidnight(context);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager appWidgetManager,
                                          int appWidgetId, Bundle newOptions) {
        WidgetRenderer.updateWidget(context, appWidgetManager, appWidgetId);
    }

    @Override
    public void onDeleted(Context context, int[] appWidgetIds) {
        for (int widgetId : appWidgetIds) {
            WidgetPreferences.delete(context, widgetId);
        }
        if (WidgetPreferences.getSavedWidgetIds(context).isEmpty()) {
            RefreshScheduler.cancel(context);
        }
    }

    @Override
    public void onEnabled(Context context) {
        RefreshScheduler.scheduleNextMidnight(context);
    }

    @Override
    public void onDisabled(Context context) {
        RefreshScheduler.cancel(context);
    }
}
