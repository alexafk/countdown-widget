package com.oneplus.countdownwidget;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 基于 SharedPreferences 按 appWidgetId 独立读写小工具配置（向后兼容旧版配置项）。
 */
public final class WidgetPreferences {

    private static final String PREF_NAME = "countdown_widgets";
    private static final String KEY_PREFIX = "widget_";
    private static final String SUFFIX_TITLE = "_title";
    private static final String SUFFIX_DATE = "_date";
    private static final String SUFFIX_THEME = "_theme";
    private static final String SUFFIX_ALPHA = "_alpha";
    private static final String SUFFIX_ACCENT = "_accent";
    private static final String SUFFIX_SHOW_UNIT = "_show_unit";
    private static final String SUFFIX_FONT_SCALE = "_font_scale";
    private static final String SUFFIX_FONT_FAMILY = "_font_family";
    private static final String SUFFIX_TEXT_ALIGN = "_text_align";
    private static final String SUFFIX_RENDER_KEY = "_render_key";

    private WidgetPreferences() {
    }

    private static SharedPreferences getPrefs(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static void save(Context context, WidgetConfig config) {
        String p = KEY_PREFIX + config.widgetId;
        getPrefs(context).edit()
                .putString(p + SUFFIX_TITLE, config.title)
                .putString(p + SUFFIX_DATE, config.targetDate)
                .putInt(p + SUFFIX_THEME, config.themeMode)
                .putInt(p + SUFFIX_ALPHA, config.bgAlpha)
                .putInt(p + SUFFIX_ACCENT, config.accentIndex)
                .putBoolean(p + SUFFIX_SHOW_UNIT, config.showUnit)
                .putInt(p + SUFFIX_FONT_SCALE, config.fontScalePercent)
                .putInt(p + SUFFIX_FONT_FAMILY, config.fontFamilyIndex)
                .putInt(p + SUFFIX_TEXT_ALIGN, config.textAlign)
                .apply();
    }

    public static WidgetConfig load(Context context, int widgetId) {
        SharedPreferences prefs = getPrefs(context);
        String p = KEY_PREFIX + widgetId;
        String title = prefs.getString(p + SUFFIX_TITLE, WidgetConfig.DEFAULT_TITLE);
        String date = prefs.getString(p + SUFFIX_DATE, WidgetConfig.DEFAULT_DATE);
        int theme = prefs.getInt(p + SUFFIX_THEME, WidgetConfig.DEFAULT_THEME);
        int alpha = prefs.getInt(p + SUFFIX_ALPHA, WidgetConfig.DEFAULT_BG_ALPHA);
        int accent = prefs.getInt(p + SUFFIX_ACCENT, WidgetConfig.DEFAULT_ACCENT_INDEX);
        boolean showUnit = prefs.getBoolean(p + SUFFIX_SHOW_UNIT, WidgetConfig.DEFAULT_SHOW_UNIT);
        int fontScale = prefs.getInt(p + SUFFIX_FONT_SCALE, WidgetConfig.DEFAULT_FONT_SCALE);
        int fontFamily = prefs.getInt(p + SUFFIX_FONT_FAMILY, WidgetConfig.DEFAULT_FONT_FAMILY_INDEX);
        int textAlign = prefs.getInt(p + SUFFIX_TEXT_ALIGN, WidgetConfig.DEFAULT_TEXT_ALIGN);
        return new WidgetConfig(widgetId, title, date, theme, alpha, accent, showUnit, fontScale, fontFamily, textAlign);
    }

    public static boolean exists(Context context, int widgetId) {
        return getPrefs(context).contains(KEY_PREFIX + widgetId + SUFFIX_DATE);
    }

    public static void saveRenderKey(Context context, int widgetId, String renderKey) {
        getPrefs(context).edit()
                .putString(KEY_PREFIX + widgetId + SUFFIX_RENDER_KEY, renderKey)
                .apply();
    }

    public static String loadRenderKey(Context context, int widgetId) {
        return getPrefs(context).getString(KEY_PREFIX + widgetId + SUFFIX_RENDER_KEY, "");
    }

    public static void delete(Context context, int widgetId) {
        String p = KEY_PREFIX + widgetId;
        getPrefs(context).edit()
                .remove(p + SUFFIX_TITLE)
                .remove(p + SUFFIX_DATE)
                .remove(p + SUFFIX_THEME)
                .remove(p + SUFFIX_ALPHA)
                .remove(p + SUFFIX_ACCENT)
                .remove(p + SUFFIX_SHOW_UNIT)
                .remove(p + SUFFIX_FONT_SCALE)
                .remove(p + SUFFIX_FONT_FAMILY)
                .remove(p + SUFFIX_TEXT_ALIGN)
                .remove(p + SUFFIX_RENDER_KEY)
                .apply();
    }

    /**
     * 获取当前所有已保存的 widgetId 列表（升序）。
     */
    public static List<Integer> getSavedWidgetIds(Context context) {
        Map<String, ?> all = getPrefs(context).getAll();
        List<Integer> ids = new ArrayList<>();
        for (String key : all.keySet()) {
            if (key.startsWith(KEY_PREFIX) && key.endsWith(SUFFIX_DATE)) {
                String idStr = key.substring(KEY_PREFIX.length(), key.length() - SUFFIX_DATE.length());
                try {
                    ids.add(Integer.parseInt(idStr));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        Collections.sort(ids);
        return ids;
    }
}
