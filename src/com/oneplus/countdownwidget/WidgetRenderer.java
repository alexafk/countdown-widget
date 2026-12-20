package com.oneplus.countdownwidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import java.time.LocalDate;

/**
 * 负责将 WidgetConfig 渲染为适用于 Nova Launcher 的 RemoteViews（支持圆角半透明背景与尺寸自适应）。
 */
public final class WidgetRenderer {

    public static final class Palette {
        public final int cardColor;
        public final int strokeColor;
        public final int titleColor;
        public final int subTextColor;
        public final int valueColor;
        public final boolean transparent;

        public Palette(int cardColor, int strokeColor, int titleColor,
                       int subTextColor, int valueColor, boolean transparent) {
            this.cardColor = cardColor;
            this.strokeColor = strokeColor;
            this.titleColor = titleColor;
            this.subTextColor = subTextColor;
            this.valueColor = valueColor;
            this.transparent = transparent;
        }
    }

    private WidgetRenderer() {
    }

    public static boolean isSystemNightMode(Context context) {
        int mask = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mask == Configuration.UI_MODE_NIGHT_YES;
    }

    /**
     * 根据主题模式、透明度与强调色计算实际渲染配色。
     */
    public static Palette resolvePalette(Context context, WidgetConfig config) {
        boolean isDark;
        boolean transparent = false;
        if (config.themeMode == WidgetConfig.THEME_TRANSPARENT) {
            isDark = true;
            transparent = true;
        } else if (config.themeMode == WidgetConfig.THEME_LIGHT) {
            isDark = false;
        } else if (config.themeMode == WidgetConfig.THEME_DARK) {
            isDark = true;
        } else {
            isDark = isSystemNightMode(context);
        }

        int alpha = transparent ? 0 : Math.round(config.bgAlpha * 2.55f);
        int baseBg = isDark ? Color.rgb(20, 22, 28) : Color.rgb(252, 252, 254);
        int cardColor = Color.argb(alpha, Color.red(baseBg), Color.green(baseBg), Color.blue(baseBg));
        int strokeAlpha = transparent ? 0 : Math.min(alpha, isDark ? 48 : 30);
        int strokeColor = isDark
                ? Color.argb(strokeAlpha, 255, 255, 255)
                : Color.argb(strokeAlpha, 15, 23, 42);

        int titleColor = isDark ? 0xFFE5E7EB : 0xFF1F2937;
        int subTextColor = isDark ? 0xFF9CA3AF : 0xFF6B7280;
        int valueColor = config.getAccentColor();

        return new Palette(cardColor, strokeColor, titleColor, subTextColor, valueColor, transparent);
    }

    /**
     * 创建带圆角和细描边的背景 Bitmap，避免 RemoteViews 无法动态设置透明度的问题。
     */
    public static Bitmap createCardBitmap(Context context, Palette palette, int widthPx, int heightPx, float radiusDp) {
        int safeW = Math.max(widthPx, 64);
        int safeH = Math.max(heightPx, 64);
        Bitmap bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888);
        if (palette.transparent) {
            return bitmap;
        }

        Canvas canvas = new Canvas(bitmap);
        float density = context.getResources().getDisplayMetrics().density;
        float radiusPx = radiusDp * density;
        float strokePx = Math.max(1f, 0.8f * density);
        RectF rect = new RectF(strokePx, strokePx, safeW - strokePx, safeH - strokePx);

        Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(palette.cardColor);
        canvas.drawRoundRect(rect, radiusPx, radiusPx, fillPaint);

        if (Color.alpha(palette.strokeColor) > 0) {
            Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(strokePx);
            strokePaint.setColor(palette.strokeColor);
            canvas.drawRoundRect(rect, radiusPx, radiusPx, strokePaint);
        }

        return bitmap;
    }

    /**
     * 更新单个桌面小工具。
     */
    public static void updateWidget(Context context, AppWidgetManager manager, int widgetId) {
        WidgetConfig config = WidgetPreferences.load(context, widgetId);
        Bundle options = manager.getAppWidgetOptions(widgetId);
        int minWidthDp = options != null ? options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 140) : 140;
        int minHeightDp = options != null ? options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 64) : 64;

        boolean compact = minWidthDp < 105;
        int layoutId = compact ? R.layout.widget_countdown_compact : R.layout.widget_countdown;
        RemoteViews views = new RemoteViews(context.getPackageName(), layoutId);

        LocalDate today = LocalDate.now();
        LocalDate target = CountdownFormatter.parseDate(config.targetDate, LocalDate.parse(WidgetConfig.DEFAULT_DATE));
        CountdownFormatter.Result result = CountdownFormatter.format(today, target);
        Palette palette = resolvePalette(context, config);

        // 动态圆角半透明背景
        if (palette.transparent) {
            views.setViewVisibility(R.id.widget_bg, View.INVISIBLE);
        } else {
            views.setViewVisibility(R.id.widget_bg, View.VISIBLE);
            float density = context.getResources().getDisplayMetrics().density;
            int bgW = Math.round(Math.max(minWidthDp, 72) * density * 1.2f);
            int bgH = Math.round(Math.max(minHeightDp, 56) * density * 1.2f);
            // 控制最大 Bitmap 尺寸，防止超出 RemoteViews 内存限制
            bgW = Math.min(bgW, 720);
            bgH = Math.min(bgH, 480);
            float radiusDp = compact ? 16f : 18f;
            Bitmap card = createCardBitmap(context, palette, bgW, bgH, radiusDp);
            views.setImageViewBitmap(R.id.widget_bg, card);
        }

        // 绑定文本与颜色
        views.setTextViewText(R.id.widget_title, config.title);
        views.setTextColor(R.id.widget_title, palette.titleColor);

        views.setTextViewText(R.id.widget_status, result.statusLabel);
        views.setTextColor(R.id.widget_status, palette.subTextColor);

        views.setTextViewText(R.id.widget_days, result.valueText);
        views.setTextColor(R.id.widget_days, palette.valueColor);

        if (result.unitText.isEmpty()) {
            views.setViewVisibility(R.id.widget_unit, View.GONE);
        } else {
            views.setViewVisibility(R.id.widget_unit, View.VISIBLE);
            views.setTextViewText(R.id.widget_unit, result.unitText);
            views.setTextColor(R.id.widget_unit, palette.subTextColor);
        }

        // 根据高度与宽度自适应字号
        float daysSp;
        if (compact) {
            daysSp = result.valueText.length() >= 4 ? 22f : 28f;
        } else if (minHeightDp >= 120) {
            daysSp = result.valueText.length() >= 4 ? 38f : 48f;
        } else {
            daysSp = result.valueText.length() >= 4 ? 28f : 34f;
        }
        views.setTextViewTextSize(R.id.widget_days, TypedValue.COMPLEX_UNIT_SP, daysSp);

        if (!compact) {
            views.setTextViewText(R.id.widget_date, result.dateText);
            views.setTextColor(R.id.widget_date, palette.subTextColor);
        }

        // 点击小工具打开该组件的配置页
        Intent configIntent = new Intent(context, WidgetConfigActivity.class);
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
     * 刷新当前桌面上所有已存在的倒计时小工具。
     */
    public static void updateAllWidgets(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(
                new android.content.ComponentName(context, CountdownWidgetProvider.class));
        for (int id : ids) {
            updateWidget(context, manager, id);
        }
        if (ids.length > 0) {
            RefreshScheduler.scheduleNextMidnight(context);
        } else {
            RefreshScheduler.cancel(context);
        }
    }
}
