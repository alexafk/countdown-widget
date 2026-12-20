package com.oneplus.countdownwidget;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;

/**
 * 纯 Java 日期计算与文案格式化工具（不依赖 Android SDK，便于直接单元测试）。
 */
public final class CountdownFormatter {

    public static final DateTimeFormatter ISO_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;

    public enum Status {
        UPCOMING,
        TODAY,
        PAST
    }

    public static final class Result {
        public final long daysDiff;
        public final Status status;
        public final String statusLabel;
        public final String valueText;
        public final String unitText;
        public final String dateText;

        public Result(long daysDiff, Status status, String statusLabel,
                      String valueText, String unitText, String dateText) {
            this.daysDiff = daysDiff;
            this.status = status;
            this.statusLabel = statusLabel;
            this.valueText = valueText;
            this.unitText = unitText;
            this.dateText = dateText;
        }
    }

    private CountdownFormatter() {
    }

    /**
     * 计算目标日期相对今天的自然日差值：
     * 正数表示未来剩余天数，0 表示今天，负数表示已过去天数。
     */
    public static long daysBetween(LocalDate today, LocalDate target) {
        return ChronoUnit.DAYS.between(today, target);
    }

    /**
     * 安全解析 ISO 日期字符串（yyyy-MM-dd），解析失败时返回 fallback。
     */
    public static LocalDate parseDate(String isoDate, LocalDate fallback) {
        if (isoDate == null || isoDate.trim().isEmpty()) {
            return fallback;
        }
        try {
            return LocalDate.parse(isoDate.trim(), ISO_FORMATTER);
        } catch (DateTimeParseException e) {
            return fallback;
        }
    }

    /**
     * 根据今天和目标日期生成小工具展示结果。
     */
    public static Result format(LocalDate today, LocalDate target) {
        long diff = daysBetween(today, target);
        String dateText = target.format(ISO_FORMATTER);
        if (diff > 0) {
            return new Result(diff, Status.UPCOMING, "还有", String.valueOf(diff), "天", dateText);
        } else if (diff == 0) {
            return new Result(0, Status.TODAY, "就是今天", "今天", "", dateText);
        } else {
            return new Result(diff, Status.PAST, "已过去", String.valueOf(-diff), "天", dateText);
        }
    }
}
