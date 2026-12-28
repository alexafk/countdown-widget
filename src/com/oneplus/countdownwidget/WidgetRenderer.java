package com.oneplus.countdownwidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.RemoteViews;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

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
     * 生成带指定系统字体族与粗细的 SpannableString，可通过 RemoteViews 原生跨进程渲染。
     */
    public static CharSequence applyFont(String text, WidgetConfig config) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        SpannableString span = new SpannableString(text);
        int len = text.length();
        span.setSpan(new TypefaceSpan(config.getFontFamily()), 0, len, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        span.setSpan(new StyleSpan(config.isFontBold() ? Typeface.BOLD : Typeface.NORMAL),
                0, len, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return span;
    }

    /**
     * 将九宫格对齐索引（0..8）映射为 Android Gravity 组合值。
     */
    public static int resolveGravity(int alignIndex) {
        int clamped = Math.max(WidgetConfig.ALIGN_TOP_LEFT,
                Math.min(WidgetConfig.ALIGN_BOTTOM_RIGHT, alignIndex));
        int row = clamped / 3;
        int col = clamped % 3;
        int vert = (row == 0) ? Gravity.TOP : (row == 2 ? Gravity.BOTTOM : Gravity.CENTER_VERTICAL);
        int horiz = (col == 0) ? Gravity.START : (col == 2 ? Gravity.END : Gravity.CENTER_HORIZONTAL);
        return vert | horiz;
    }

    /**
     * 将九宫格对齐索引（0..8）映射为水平 Gravity（用于多行标题等）。
     */
    public static int resolveHorizontalGravity(int alignIndex) {
        int clamped = Math.max(WidgetConfig.ALIGN_TOP_LEFT,
                Math.min(WidgetConfig.ALIGN_BOTTOM_RIGHT, alignIndex));
        int col = clamped % 3;
        return (col == 0) ? Gravity.START : (col == 2 ? Gravity.END : Gravity.CENTER_HORIZONTAL);
    }

    /**
     * 生成背景与布局复用签名：仅当签名与上次完整渲染完全一致时，定时刷新才允许跳过 Bitmap 重绘。
     */
    public static String buildRenderKey(Context context, WidgetSizeCalculator.Metrics metrics,
                                        int widthDp, int heightDp, WidgetConfig config) {
        boolean isNight = isSystemNightMode(context);
        return metrics.mode.name()
                + "|" + widthDp + "x" + heightDp
                + "|" + config.themeMode
                + "|" + config.bgAlpha
                + "|" + config.textAlign
                + "|" + Math.round(metrics.radiusDp * 10f)
                + "|" + (isNight ? "1" : "0");
    }

    /**
     * 更新单个桌面小工具（默认完整更新，包含背景 Bitmap）。
     */
    public static void updateWidget(Context context, AppWidgetManager manager, int widgetId) {
        updateWidget(context, manager, widgetId, false);
    }

    /**
     * 更新单个桌面小工具（支持 1×1 极简 "N天"/"N"、2×1 常规横条、2×2 大卡片、自定义字号与字体）。
     * 当 allowPartial 为 true 且背景/布局签名未变化时，使用 partiallyUpdateAppWidget 复用已有背景 Bitmap。
     */
    public static void updateWidget(Context context, AppWidgetManager manager, int widgetId, boolean allowPartial) {
        WidgetConfig config = WidgetPreferences.load(context, widgetId);
        float density = context.getResources().getDisplayMetrics().density;

        // 优先使用 Nova Launcher 实时上报的组件宽高，缺失时按对应 Provider 的初始尺寸兜底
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

        LocalDate today = LocalDate.now();
        LocalDate target = CountdownFormatter.parseDate(config.targetDate, LocalDate.parse(WidgetConfig.DEFAULT_DATE));
        CountdownFormatter.Result result = CountdownFormatter.format(today, target);
        String effectiveUnit = config.showUnit ? result.unitText : "";
        WidgetSizeCalculator.Metrics metrics = WidgetSizeCalculator.calculate(
                widthDp, heightDp, result.valueText, effectiveUnit, config.fontScalePercent);

        int layoutId;
        if (metrics.mode == WidgetSizeCalculator.Mode.TINY) {
            layoutId = R.layout.widget_countdown_compact;
        } else if (metrics.mode == WidgetSizeCalculator.Mode.LARGE) {
            layoutId = R.layout.widget_countdown_large;
        } else {
            layoutId = R.layout.widget_countdown;
        }

        RemoteViews views = new RemoteViews(context.getPackageName(), layoutId);
        Palette palette = resolvePalette(context, config);

        String renderKey = buildRenderKey(context, metrics, widthDp, heightDp, config);
        boolean reuseBg = allowPartial && renderKey.equals(WidgetPreferences.loadRenderKey(context, widgetId));

        // 仅在首次渲染或布局/尺寸/主题/透明度变化时重新绘制并传输背景 Bitmap
        if (!reuseBg) {
            if (palette.transparent) {
                views.setViewVisibility(R.id.widget_bg, View.INVISIBLE);
            } else {
                views.setViewVisibility(R.id.widget_bg, View.VISIBLE);
                int bgW = Math.round(Math.max(widthDp, 56) * density * 1.2f);
                int bgH = Math.round(Math.max(heightDp, 56) * density * 1.2f);
                bgW = Math.min(bgW, 720);
                bgH = Math.min(bgH, 720);
                Bitmap card = createCardBitmap(context, palette, bgW, bgH, metrics.radiusDp);
                views.setImageViewBitmap(R.id.widget_bg, card);
            }
        }

        // 动态调整内边距
        int padPx = Math.round(metrics.paddingDp * density);
        int padVertPx = metrics.mode == WidgetSizeCalculator.Mode.REGULAR
                ? Math.max(Math.round(padPx * 0.7f), Math.round(4 * density))
                : padPx;
        views.setViewPadding(R.id.widget_content, padPx, padVertPx, padPx, padVertPx);
        views.setInt(R.id.widget_content, "setGravity", resolveGravity(config.textAlign));
        if (metrics.mode == WidgetSizeCalculator.Mode.LARGE) {
            views.setInt(R.id.widget_title, "setGravity", resolveHorizontalGravity(config.textAlign));
        }

        // 主天数与单位（应用用户选择的字体与字号倍率）
        views.setTextViewText(R.id.widget_days, applyFont(result.valueText, config));
        views.setTextColor(R.id.widget_days, palette.valueColor);
        views.setTextViewTextSize(R.id.widget_days, TypedValue.COMPLEX_UNIT_SP, metrics.daysSp);

        if (effectiveUnit.isEmpty()) {
            views.setViewVisibility(R.id.widget_unit, View.GONE);
        } else {
            views.setViewVisibility(R.id.widget_unit, View.VISIBLE);
            views.setTextViewText(R.id.widget_unit, applyFont(effectiveUnit, config));
            views.setTextColor(R.id.widget_unit, palette.subTextColor);
            views.setTextViewTextSize(R.id.widget_unit, TypedValue.COMPLEX_UNIT_SP, metrics.unitSp);
        }

        // 非极小尺寸时展示标题、状态标签与目标日期，并随尺寸动态调节字号
        if (metrics.mode != WidgetSizeCalculator.Mode.TINY) {
            views.setTextViewText(R.id.widget_title, applyFont(config.title, config));
            views.setTextColor(R.id.widget_title, palette.titleColor);
            views.setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_SP, metrics.titleSp);

            views.setTextViewText(R.id.widget_status, result.statusLabel);
            views.setTextColor(R.id.widget_status, palette.subTextColor);
            views.setTextViewTextSize(R.id.widget_status, TypedValue.COMPLEX_UNIT_SP, metrics.subSp);

            views.setTextViewText(R.id.widget_date, result.dateText);
            views.setTextColor(R.id.widget_date, palette.subTextColor);
            views.setTextViewTextSize(R.id.widget_date, TypedValue.COMPLEX_UNIT_SP, metrics.subSp);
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

        if (reuseBg) {
            manager.partiallyUpdateAppWidget(widgetId, views);
        } else {
            manager.updateAppWidget(widgetId, views);
            WidgetPreferences.saveRenderKey(context, widgetId, renderKey);
        }
    }

    /**
     * 获取当前桌面上所有已放置的倒计时小工具 ID（仅 1×1）。
     */
    public static int[] getAllPlacedWidgetIds(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        Class<?>[] providers = new Class<?>[] {
                CountdownWidgetProvider1x1.class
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
     * 刷新当前桌面上所有已存在的倒计时小工具（默认尽量复用已有背景 Bitmap）。
     */
    public static void updateAllWidgets(Context context) {
        updateAllWidgets(context, true);
    }

    public static void updateAllWidgets(Context context, boolean allowPartial) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = getAllPlacedWidgetIds(context);
        for (int id : ids) {
            updateWidget(context, manager, id, allowPartial);
        }
        if (ids.length > 0) {
            RefreshScheduler.scheduleNextMidnight(context);
        } else {
            RefreshScheduler.cancel(context);
        }
    }
}
