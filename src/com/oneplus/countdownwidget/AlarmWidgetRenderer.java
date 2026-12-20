package com.oneplus.countdownwidget;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * 负责读取系统下一个闹钟并渲染为适用于 Nova Launcher 的 RemoteViews。
 */
public final class AlarmWidgetRenderer {

    private static final int REQUEST_CODE_ALARM_TICK = 10087;

    private AlarmWidgetRenderer() {
    }

    /**
     * 读取系统下一个闹钟时间戳（毫秒）；无闹钟时返回 -1。
     */
    public static long getNextAlarmTimeMillis(Context context) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return -1L;
        }
        AlarmManager.AlarmClockInfo info = alarmManager.getNextAlarmClock();
        return info != null ? info.getTriggerTime() : -1L;
    }

    /**
     * 更新单个“下一个闹钟”桌面小工具。
     */
    public static void updateWidget(Context context, AppWidgetManager manager, int widgetId) {
        WidgetConfig config = WidgetPreferences.load(context, widgetId);
        float density = context.getResources().getDisplayMetrics().density;

        int fallbackW = 140;
        int fallbackH = 64;
        AppWidgetProviderInfo info = manager.getAppWidgetInfo(widgetId);
        if (info != null && density > 0f) {
            fallbackW = Math.round(info.minWidth / density);
            fallbackH = Math.round(info.minHeight / density);
        }

        Bundle options = manager.getAppWidgetOptions(widgetId);
        int widthDp = options != null ? options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) : 0;
        int heightDp = options != null ? options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) : 0;
        if (widthDp <= 0) {
            widthDp = fallbackW;
        }
        if (heightDp <= 0) {
            heightDp = fallbackH;
        }

        long now = System.currentTimeMillis();
        long nextAlarm = getNextAlarmTimeMillis(context);
        AlarmFormatter.Result result = AlarmFormatter.format(now, nextAlarm, ZoneId.systemDefault());

        WidgetSizeCalculator.Metrics metrics = WidgetSizeCalculator.calculate(
                widthDp, heightDp, result.valueText, result.unitText, config.fontScalePercent);

        int layoutId;
        if (metrics.mode == WidgetSizeCalculator.Mode.TINY) {
            layoutId = R.layout.widget_countdown_compact;
        } else if (metrics.mode == WidgetSizeCalculator.Mode.LARGE) {
            layoutId = R.layout.widget_countdown_large;
        } else {
            layoutId = R.layout.widget_countdown;
        }

        RemoteViews views = new RemoteViews(context.getPackageName(), layoutId);
        WidgetRenderer.Palette palette = WidgetRenderer.resolvePalette(context, config);

        // 动态圆角半透明背景
        if (palette.transparent) {
            views.setViewVisibility(R.id.widget_bg, View.INVISIBLE);
        } else {
            views.setViewVisibility(R.id.widget_bg, View.VISIBLE);
            int bgW = Math.round(Math.max(widthDp, 56) * density * 1.2f);
            int bgH = Math.round(Math.max(heightDp, 56) * density * 1.2f);
            bgW = Math.min(bgW, 720);
            bgH = Math.min(bgH, 720);
            Bitmap card = WidgetRenderer.createCardBitmap(context, palette, bgW, bgH, metrics.radiusDp);
            views.setImageViewBitmap(R.id.widget_bg, card);
        }

        int padPx = Math.round(metrics.paddingDp * density);
        int padVertPx = metrics.mode == WidgetSizeCalculator.Mode.REGULAR
                ? Math.max(Math.round(padPx * 0.7f), Math.round(4 * density))
                : padPx;
        views.setViewPadding(R.id.widget_content, padPx, padVertPx, padPx, padVertPx);

        // 主值与单位（例如 "2" + "小时"，或 "1时30分"，无闹钟时为 "无"）
        views.setTextViewText(R.id.widget_days, WidgetRenderer.applyFont(result.valueText, config));
        views.setTextColor(R.id.widget_days, result.hasAlarm ? palette.valueColor : palette.subTextColor);
        views.setTextViewTextSize(R.id.widget_days, TypedValue.COMPLEX_UNIT_SP, metrics.daysSp);

        if (result.unitText.isEmpty()) {
            views.setViewVisibility(R.id.widget_unit, View.GONE);
        } else {
            views.setViewVisibility(R.id.widget_unit, View.VISIBLE);
            views.setTextViewText(R.id.widget_unit, WidgetRenderer.applyFont(result.unitText, config));
            views.setTextColor(R.id.widget_unit, palette.subTextColor);
            views.setTextViewTextSize(R.id.widget_unit, TypedValue.COMPLEX_UNIT_SP, metrics.unitSp);
        }

        if (metrics.mode != WidgetSizeCalculator.Mode.TINY) {
            String title = config.title.equals(WidgetConfig.DEFAULT_TITLE) ? "下一个闹钟" : config.title;
            views.setTextViewText(R.id.widget_title, WidgetRenderer.applyFont(title, config));
            views.setTextColor(R.id.widget_title, palette.titleColor);
            views.setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_SP, metrics.titleSp);

            views.setTextViewText(R.id.widget_status, result.hasAlarm ? "距响铃还有" : "当前状态");
            views.setTextColor(R.id.widget_status, palette.subTextColor);
            views.setTextViewTextSize(R.id.widget_status, TypedValue.COMPLEX_UNIT_SP, metrics.subSp);

            views.setTextViewText(R.id.widget_date, result.timeLabel);
            views.setTextColor(R.id.widget_date, palette.subTextColor);
            views.setTextViewTextSize(R.id.widget_date, TypedValue.COMPLEX_UNIT_SP, metrics.subSp);
        }

        Intent configIntent = new Intent(context, AlarmWidgetConfigActivity.class);
        configIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
        configIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent clickPi = PendingIntent.getActivity(
                context,
                widgetId,
                configIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(R.id.widget_root, clickPi);

        manager.updateAppWidget(widgetId, views);
    }

    /**
     * 获取当前桌面上所有“下一个闹钟”小工具 ID（1×1 与 2×1）。
     */
    public static int[] getAllPlacedAlarmWidgetIds(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        Class<?>[] providers = new Class<?>[] {
                AlarmWidgetProvider1x1.class,
                AlarmWidgetProvider.class
        };
        List<Integer> all = new ArrayList<>();
        for (Class<?> cls : providers) {
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, cls));
            for (int id : ids) {
                all.add(id);
            }
        }
        int[] result = new int[all.size()];
        for (int i = 0; i < all.size(); i++) {
            result[i] = all.get(i);
        }
        return result;
    }

    /**
     * 刷新所有“下一个闹钟”小工具并安排下一次分钟级刷新。
     */
    public static void updateAllWidgets(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = getAllPlacedAlarmWidgetIds(context);
        for (int id : ids) {
            updateWidget(context, manager, id);
        }
        if (ids.length > 0 && getNextAlarmTimeMillis(context) > System.currentTimeMillis()) {
            scheduleNextMinuteTick(context);
        } else {
            cancelTick(context);
        }
    }

    public static void scheduleNextMinuteTick(Context context) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        long now = System.currentTimeMillis();
        // 对齐到下一个整分钟后 2 秒刷新，确保剩余时间平滑递减
        long nextTick = ((now / 60_000L) + 1L) * 60_000L + 2_000L;
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, nextTick, buildTickIntent(context));
    }

    public static void cancelTick(Context context) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        alarmManager.cancel(buildTickIntent(context));
    }

    private static PendingIntent buildTickIntent(Context context) {
        Intent intent = new Intent(context, RefreshReceiver.class);
        intent.setAction(RefreshScheduler.ACTION_ALARM_REFRESH);
        return PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_ALARM_TICK,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }
}
