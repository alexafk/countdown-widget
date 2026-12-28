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
    public static final boolean DEFAULT_SHOW_UNIT = true;
    public static final int DEFAULT_FONT_SCALE = 100; // 60..160 (%)
    public static final int DEFAULT_FONT_FAMILY_INDEX = 0;

    // 九宫格文字对齐方式
    public static final int ALIGN_TOP_LEFT = 0;
    public static final int ALIGN_TOP_CENTER = 1;
    public static final int ALIGN_TOP_RIGHT = 2;
    public static final int ALIGN_MIDDLE_LEFT = 3;
    public static final int ALIGN_CENTER = 4;
    public static final int ALIGN_MIDDLE_RIGHT = 5;
    public static final int ALIGN_BOTTOM_LEFT = 6;
    public static final int ALIGN_BOTTOM_CENTER = 7;
    public static final int ALIGN_BOTTOM_RIGHT = 8;
    public static final int DEFAULT_TEXT_ALIGN = ALIGN_CENTER;

    public static final String[] ALIGN_NAMES = new String[] {
            "左上", "上中", "右上",
            "左中", "居中", "右中",
            "左下", "下中", "右下"
    };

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

    // 预设系统字体（通过 TypefaceSpan 原生跨进程渲染，零额外 APK 体积）
    public static final String[] FONT_FAMILIES = new String[] {
            "sans-serif",
            "sans-serif-condensed",
            "sans-serif-light",
            "serif",
            "monospace"
    };

    public static final String[] FONT_NAMES = new String[] {
            "默认", "窄体", "纤细", "衬线", "等宽"
    };

    public static final boolean[] FONT_BOLD = new boolean[] {
            true, true, false, true, true
    };

    public int widgetId;
    public String title;
    public String targetDate;
    public int themeMode;
    public int bgAlpha;
    public int accentIndex;
    public boolean showUnit;
    public int fontScalePercent;
    public int fontFamilyIndex;
    public int textAlign;

    public WidgetConfig(int widgetId, String title, String targetDate,
                        int themeMode, int bgAlpha, int accentIndex,
                        boolean showUnit, int fontScalePercent, int fontFamilyIndex) {
        this(widgetId, title, targetDate, themeMode, bgAlpha, accentIndex,
                showUnit, fontScalePercent, fontFamilyIndex, DEFAULT_TEXT_ALIGN);
    }

    public WidgetConfig(int widgetId, String title, String targetDate,
                        int themeMode, int bgAlpha, int accentIndex,
                        boolean showUnit, int fontScalePercent, int fontFamilyIndex,
                        int textAlign) {
        this.widgetId = widgetId;
        this.title = (title == null || title.trim().isEmpty()) ? DEFAULT_TITLE : title.trim();
        this.targetDate = (targetDate == null || targetDate.trim().isEmpty()) ? DEFAULT_DATE : targetDate.trim();
        this.themeMode = clamp(themeMode, THEME_SYSTEM, THEME_TRANSPARENT);
        this.bgAlpha = clamp(bgAlpha, 0, 100);
        this.accentIndex = clamp(accentIndex, 0, ACCENT_COLORS.length - 1);
        this.showUnit = showUnit;
        this.fontScalePercent = clamp(fontScalePercent, 60, 160);
        this.fontFamilyIndex = clamp(fontFamilyIndex, 0, FONT_FAMILIES.length - 1);
        this.textAlign = clamp(textAlign, ALIGN_TOP_LEFT, ALIGN_BOTTOM_RIGHT);
    }

    public static WidgetConfig createDefault(int widgetId) {
        return new WidgetConfig(widgetId, DEFAULT_TITLE, DEFAULT_DATE,
                DEFAULT_THEME, DEFAULT_BG_ALPHA, DEFAULT_ACCENT_INDEX,
                DEFAULT_SHOW_UNIT, DEFAULT_FONT_SCALE, DEFAULT_FONT_FAMILY_INDEX);
    }

    public int getAccentColor() {
        return ACCENT_COLORS[clamp(accentIndex, 0, ACCENT_COLORS.length - 1)];
    }

    public String getFontFamily() {
        return FONT_FAMILIES[clamp(fontFamilyIndex, 0, FONT_FAMILIES.length - 1)];
    }

    public boolean isFontBold() {
        return FONT_BOLD[clamp(fontFamilyIndex, 0, FONT_BOLD.length - 1)];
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
