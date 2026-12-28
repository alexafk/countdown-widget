package com.oneplus.countdownwidget;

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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 原生“时钟 + 实时天气”桌面小工具渲染与按需静默刷新器。
 * - 时间与日期由系统原生 TextClock 在桌面进程内实时绘制（0 延迟、0 耗电）；
 * - 天气数据仅在亮屏且超过刷新冷却时间（默认 30 分钟）或用户点击天气手动刷新时拉取。
 */
public final class WeatherWidgetRenderer {

    private static final int REQUEST_CODE_CLOCK_BASE = 30000;
    private static final int REQUEST_CODE_WEATHER_BASE = 40000;
    private static final int REQUEST_CODE_CONFIG_BASE = 50000;

    private static final AtomicBoolean FETCHING = new AtomicBoolean(false);

    private WeatherWidgetRenderer() {
    }

    public static int[] getAllPlacedWeatherWidgetIds(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        Class<?>[] providers = new Class<?>[] {
                WeatherWidgetProvider2x2.class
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
     * 立即使用本地缓存数据渲染单个时钟天气小工具。
     */
    public static void updateWidget(Context context, AppWidgetManager manager, int widgetId) {
        WeatherConfig config = WeatherPreferences.load(context, widgetId);
        WidgetConfig styleCfg = config.toStyleConfig();
        float density = context.getResources().getDisplayMetrics().density;

        int fallbackW = 240;
        int fallbackH = 120;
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

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_clock_weather);
        WidgetRenderer.Palette palette = WidgetRenderer.resolvePalette(context, styleCfg);

        // 背景卡片（默认纯透明，用户也可调整为圆角半透明卡片）
        if (palette.transparent) {
            views.setViewVisibility(R.id.weather_widget_bg, View.INVISIBLE);
        } else {
            views.setViewVisibility(R.id.weather_widget_bg, View.VISIBLE);
            int bgW = Math.min(Math.round(Math.max(widthDp, 110) * density * 1.2f), 720);
            int bgH = Math.min(Math.round(Math.max(heightDp, 72) * density * 1.2f), 540);
            Bitmap card = WidgetRenderer.createCardBitmap(context, palette, bgW, bgH, 18f);
            views.setImageViewBitmap(R.id.weather_widget_bg, card);
        }

        // 根据宽高与用户字号倍率平滑缩放字号（无时钟布局，加大日期、天气与最高/最低温字号）
        float scale = Math.max(0.6f, Math.min(1.6f, config.fontScalePercent / 100f));
        float baseSp = clamp(Math.min(widthDp * 0.11f, heightDp * 0.34f), 19f, 30f);
        float dateSp = clamp(baseSp * scale, 16f, 40f);
        float weatherSp = clamp(baseSp * 0.88f * scale, 15f, 36f);
        float detailSp = clamp(baseSp * 0.80f * scale, 14f, 32f);

        int padH = Math.round(clamp(widthDp * 0.03f, 4f, 12f) * density);
        int padTop = palette.transparent ? Math.round(2f * density) : Math.round(8f * density);
        int padBottom = Math.round(4f * density);
        views.setViewPadding(R.id.weather_widget_content, padH, padTop, padH, padBottom);
        views.setInt(R.id.weather_widget_content, "setGravity", WidgetRenderer.resolveGravity(config.textAlign));

        int dateColor = palette.transparent ? palette.valueColor : palette.titleColor;
        int summaryColor = palette.transparent ? 0xFFFFFFFF : palette.titleColor;
        int detailColor = palette.transparent ? 0xE6FFFFFF : palette.subTextColor;

        views.setTextColor(R.id.weather_date, dateColor);
        views.setTextViewTextSize(R.id.weather_date, TypedValue.COMPLEX_UNIT_SP, dateSp);

        String summary = WeatherFormatter.formatWeatherSummary(
                config.cachedTemp, config.cachedWeatherCode, config.cachedIsDay);
        String rangeText = WeatherFormatter.formatHighLowOrCity(
                config.cityName, config.cachedMinTemp, config.cachedMaxTemp, config.showHighLow);

        views.setTextViewText(R.id.weather_summary, WidgetRenderer.applyFont(summary, styleCfg));
        views.setTextColor(R.id.weather_summary, summaryColor);
        views.setTextViewTextSize(R.id.weather_summary, TypedValue.COMPLEX_UNIT_SP, weatherSp);

        views.setViewVisibility(R.id.weather_detail, View.VISIBLE);
        views.setTextViewText(R.id.weather_detail, WidgetRenderer.applyFont(rangeText, styleCfg));
        views.setTextColor(R.id.weather_detail, detailColor);
        views.setTextViewTextSize(R.id.weather_detail, TypedValue.COMPLEX_UNIT_SP, detailSp);

        // 热区 1：点日期 -> 弹出系统日历
        Intent calendarIntent = new Intent(context, WeatherActionActivity.class);
        calendarIntent.putExtra(WeatherActionActivity.EXTRA_ACTION_TYPE, WeatherActionActivity.ACTION_OPEN_CALENDAR);
        calendarIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent calendarPi = PendingIntent.getActivity(
                context,
                REQUEST_CODE_CLOCK_BASE + widgetId,
                calendarIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(R.id.weather_date, calendarPi);

        // 热区 2：点天气 -> 弹出系统天气（同时后台静默刷新小组件缓存）
        Intent weatherIntent = new Intent(context, WeatherActionActivity.class);
        weatherIntent.putExtra(WeatherActionActivity.EXTRA_ACTION_TYPE, WeatherActionActivity.ACTION_OPEN_WEATHER);
        weatherIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent weatherPi = PendingIntent.getActivity(
                context,
                REQUEST_CODE_WEATHER_BASE + widgetId,
                weatherIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(R.id.weather_summary, weatherPi);

        // 热区 3：点最高/最低气温（或空白区域）-> 弹出本组件设置页
        Intent cfgIntent = new Intent(context, WeatherWidgetConfigActivity.class);
        cfgIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
        cfgIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent cfgPi = PendingIntent.getActivity(
                context,
                REQUEST_CODE_CONFIG_BASE + widgetId,
                cfgIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(R.id.weather_detail, cfgPi);
        views.setOnClickPendingIntent(R.id.weather_widget_root, cfgPi);

        manager.updateAppWidget(widgetId, views);
    }

    public static void renderAllFromCache(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = getAllPlacedWeatherWidgetIds(context);
        for (int id : ids) {
            updateWidget(context, manager, id);
        }
    }

    /**
     * 检查所有已放置的时钟天气小工具：
     * - force = false：仅对已过期（默认 >=30 分钟）的组件异步拉取最新天气；
     * - force = true：立即强制刷新全部组件（或单个组件）。
     */
    public static void refreshAllIfStale(final Context context, final boolean force) {
        final Context appCtx = context.getApplicationContext();
        final int[] ids = getAllPlacedWeatherWidgetIds(appCtx);
        if (ids.length == 0) {
            return;
        }
        long now = System.currentTimeMillis();
        final List<WeatherConfig> dueList = new ArrayList<>();
        for (int id : ids) {
            WeatherConfig cfg = WeatherPreferences.load(appCtx, id);
            if (force || cfg.isStale(now)) {
                dueList.add(cfg);
            }
        }
        if (dueList.isEmpty()) {
            return;
        }
        if (!FETCHING.compareAndSet(false, true)) {
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Map<String, WeatherFetcher.WeatherData> coordCache = new HashMap<>();
                    AppWidgetManager manager = AppWidgetManager.getInstance(appCtx);
                    for (WeatherConfig cfg : dueList) {
                        String key = String.format(Locale.US, "%.3f,%.3f", cfg.latitude, cfg.longitude);
                        WeatherFetcher.WeatherData data = coordCache.get(key);
                        if (data == null) {
                            try {
                                data = WeatherFetcher.fetchWeather(cfg.latitude, cfg.longitude);
                                coordCache.put(key, data);
                            } catch (Exception ignored) {
                            }
                        }
                        if (data != null) {
                            WeatherPreferences.saveWeatherCache(
                                    appCtx, cfg.widgetId,
                                    data.tempC, data.weatherCode, data.isDay,
                                    data.minTempC, data.maxTempC, data.fetchedAt
                            );
                            updateWidget(appCtx, manager, cfg.widgetId);
                        }
                    }
                } finally {
                    FETCHING.set(false);
                }
            }
        }).start();
    }

    private static float clamp(float value, float min, float max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }
}
