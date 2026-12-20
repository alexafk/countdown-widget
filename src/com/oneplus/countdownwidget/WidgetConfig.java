package com.oneplus.countdownwidget;

/**
 * 单个桌面倒计时小工具的配置模型。
 */
public final class WidgetConfig {

    public static final int THEME_SYSTEM = 0;
    public static final int THEME_LIGHT = 1;
    public static final int THEME_DARK = 2;
    public static final int THEME_TRANSPARENT = 3;

    public static final String DEFAULT_TITLE = "2027 元旦";
    public static final String DEFAULT_DATE = "2027-01-01";
    public static final int DEFAULT_THEME = THEME_SYSTEM;
    public static final int DEFAULT_BG_ALPHA = 78; // 0..100
    public static final int DEFAULT_ACCENT_INDEX = 0;

    // 预设强调色（科技蓝、珊瑚红、翡翠绿、琥珀橙、纯白、曜石黑）
    public static final int[] ACCENT_COLORS = new int[] {
            0xFF3B82F6,
            0xFFEF4444,
            0xFF10B981,
            0xFFF59E0B,
            0xFFFFFFFF,
            0xFF18181B
    };

    public static final String[] ACCENT_NAMES = new String[] {
            "科技蓝", "珊瑚红", "翡翠绿", "琥珀橙", "纯白", "曜石黑"
    };

    public int widgetId;
    public String title;
    public String targetDate;
    public int themeMode;
    public int bgAlpha;
    public int accentIndex;

    public WidgetConfig(int widgetId, String title, String targetDate,
                        int themeMode, int bgAlpha, int accentIndex) {
        this.widgetId = widgetId;
        this.title = (title == null || title.trim().isEmpty()) ? DEFAULT_TITLE : title.trim();
        this.targetDate = (targetDate == null || targetDate.trim().isEmpty()) ? DEFAULT_DATE : targetDate.trim();
        this.themeMode = clamp(themeMode, THEME_SYSTEM, THEME_TRANSPARENT);
        this.bgAlpha = clamp(bgAlpha, 0, 100);
        this.accentIndex = clamp(accentIndex, 0, ACCENT_COLORS.length - 1);
    }

    public static WidgetConfig createDefault(int widgetId) {
        return new WidgetConfig(widgetId, DEFAULT_TITLE, DEFAULT_DATE,
                DEFAULT_THEME, DEFAULT_BG_ALPHA, DEFAULT_ACCENT_INDEX);
    }

    public int getAccentColor() {
        return ACCENT_COLORS[clamp(accentIndex, 0, ACCENT_COLORS.length - 1)];
    }

    private static int clamp(int value, int min, int max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }
}
