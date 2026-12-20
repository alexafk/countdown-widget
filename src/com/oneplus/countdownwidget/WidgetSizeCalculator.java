package com.oneplus.countdownwidget;

/**
 * 纯 Java 尺寸模式与连续字号计算器（支持用户自定义字号倍率，便于直接单元测试）。
 */
public final class WidgetSizeCalculator {

    public enum Mode {
        /** 极小尺寸（如 1×1 或被压扁时）：仅显示 "N天" 或 "N" */
        TINY,
        /** 常规横条（如 2×1、3×1）：左文右数 */
        REGULAR,
        /** 方形/大卡片（如 2×2 及以上）：居中纵向排布 */
        LARGE
    }

    public static final class Metrics {
        public final Mode mode;
        public final float daysSp;
        public final float unitSp;
        public final float titleSp;
        public final float subSp;
        public final float paddingDp;
        public final float radiusDp;

        public Metrics(Mode mode, float daysSp, float unitSp,
                       float titleSp, float subSp, float paddingDp, float radiusDp) {
            this.mode = mode;
            this.daysSp = daysSp;
            this.unitSp = unitSp;
            this.titleSp = titleSp;
            this.subSp = subSp;
            this.paddingDp = paddingDp;
            this.radiusDp = radiusDp;
        }
    }

    private WidgetSizeCalculator() {
    }

    /**
     * 使用默认 100% 字号倍率计算布局模式与平滑字号。
     */
    public static Metrics calculate(int widthDp, int heightDp, String valueText, String unitText) {
        return calculate(widthDp, heightDp, valueText, unitText, 100);
    }

    /**
     * 根据小工具当前宽高（dp）、文本长度与用户自定义字号倍率（60..160%）计算布局模式与平滑字号。
     */
    public static Metrics calculate(int widthDp, int heightDp, String valueText, String unitText,
                                    int fontScalePercent) {
        int safeW = Math.max(widthDp, 28);
        int safeH = Math.max(heightDp, 28);
        float scale = clamp(fontScalePercent / 100f, 0.6f, 1.6f);
        String combined = (valueText == null ? "" : valueText) + (unitText == null ? "" : unitText);
        float emWidth = estimateEmWidth(combined);

        // 1) 极小尺寸：宽度不足 95dp 或高度不足 62dp 时切换为仅显示 "N天"（或关闭单位时仅显示 "N"）
        if (safeW < 95 || safeH < 62) {
            float paddingDp = clamp(Math.min(safeW, safeH) * 0.10f, 3f, 8f);
            float availW = Math.max(18f, safeW - paddingDp * 2f - 4f);
            float availH = Math.max(18f, safeH - paddingDp * 2f - 4f);

            float byWidth = availW / Math.max(emWidth, 1.15f);
            float byHeight = availH * 0.56f;
            float baseDays = clamp(Math.min(byWidth, byHeight), 11f, 32f);
            float daysSp = clamp(baseDays * scale, 9f, 48f);
            float unitSp = clamp(daysSp * 0.72f, 8f, 30f);
            float radiusDp = clamp(Math.min(safeW, safeH) * 0.24f, 10f, 18f);
            return new Metrics(Mode.TINY, daysSp, unitSp, 0f, 0f, paddingDp, radiusDp);
        }

        // 2) 大卡片 / 方形（如 2×2 及以上）
        if (safeW >= 100 && safeH >= 105) {
            float paddingDp = clamp(Math.min(safeW, safeH) * 0.08f, 10f, 18f);
            float minDim = Math.min(safeW, safeH);
            float valueEm = Math.max(estimateEmWidth(valueText), 1.3f);
            float daysByW = (safeW - paddingDp * 2f - 18f) / valueEm;
            float daysByH = safeH * 0.34f;
            float baseDays = clamp(Math.min(daysByW, daysByH), 26f, 64f);
            float daysSp = clamp(baseDays * scale, 18f, 92f);
            float unitSp = clamp(daysSp * 0.34f, 10f, 28f);
            float titleSp = clamp(minDim * 0.11f * (0.65f + 0.35f * scale), 11f, 24f);
            float subSp = clamp(minDim * 0.08f * (0.75f + 0.25f * scale), 9.5f, 16f);
            float radiusDp = clamp(minDim * 0.15f, 16f, 24f);
            return new Metrics(Mode.LARGE, daysSp, unitSp, titleSp, subSp, paddingDp, radiusDp);
        }

        // 3) 常规横条（如 2×1、3×1、4×1）
        float paddingDp = clamp(Math.min(safeW, safeH) * 0.12f, 8f, 14f);
        float valueEm = Math.max(estimateEmWidth(valueText), 1.4f);
        float daysByH = safeH * 0.46f;
        float daysByW = (safeW * 0.44f) / valueEm;
        float baseDays = clamp(Math.min(daysByH, daysByW), 18f, 40f);
        float daysSp = clamp(baseDays * scale, 14f, 60f);
        float unitSp = clamp(daysSp * 0.38f, 9f, 22f);
        float titleSp = clamp(safeH * 0.19f * (0.70f + 0.30f * scale), 10f, 20f);
        float subSp = clamp(safeH * 0.14f * (0.80f + 0.20f * scale), 8.5f, 14f);
        float radiusDp = clamp(safeH * 0.22f, 14f, 20f);
        return new Metrics(Mode.REGULAR, daysSp, unitSp, titleSp, subSp, paddingDp, radiusDp);
    }

    private static float estimateEmWidth(String text) {
        if (text == null || text.isEmpty()) {
            return 1f;
        }
        float sum = 0f;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c <= 0x7F) {
                sum += 0.62f;
            } else {
                sum += 1.02f;
            }
        }
        return sum;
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
