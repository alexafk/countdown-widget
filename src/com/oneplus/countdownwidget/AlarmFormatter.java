package com.oneplus.countdownwidget;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/**
 * 纯 Java 下一个闹钟时间计算与格式化工具（无 Android 依赖，便于直接单元测试）。
 */
public final class AlarmFormatter {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm");

    public static final class Result {
        public final boolean hasAlarm;
        public final String valueText;
        public final String unitText;
        public final String displayText;
        public final String timeLabel;
        public final long remainingMinutes;

        public Result(boolean hasAlarm, String valueText, String unitText,
                      String displayText, String timeLabel, long remainingMinutes) {
            this.hasAlarm = hasAlarm;
            this.valueText = valueText;
            this.unitText = unitText;
            this.displayText = displayText;
            this.timeLabel = timeLabel;
            this.remainingMinutes = remainingMinutes;
        }
    }

    private AlarmFormatter() {
    }

    /**
     * 根据当前时间戳（毫秒）与下一个闹钟时间戳（毫秒，<=0 表示无闹钟）生成展示文案。
     */
    public static Result format(long nowMillis, long alarmMillis, ZoneId zoneId) {
        if (alarmMillis <= nowMillis) {
            return new Result(false, "无", "", "无", "未设置闹钟", -1);
        }

        long diffMs = alarmMillis - nowMillis;
        // 向上取整到分钟（例如 10:00:10 -> 12:00:00 仍精确显示 2小时 而不是 1小时59分）
        long totalMinutes = (diffMs + 59_999L) / 60_000L;

        String valueText;
        String unitText;
        if (totalMinutes < 1) {
            valueText = "即将";
            unitText = "";
        } else if (totalMinutes < 60) {
            valueText = String.valueOf(totalMinutes);
            unitText = "分钟";
        } else if (totalMinutes < 24 * 60) {
            long hours = totalMinutes / 60;
            long mins = totalMinutes % 60;
            if (mins == 0) {
                valueText = String.valueOf(hours);
                unitText = "小时";
            } else {
                valueText = hours + "时" + mins + "分";
                unitText = "";
            }
        } else {
            long days = totalMinutes / (24 * 60);
            long remHours = (totalMinutes % (24 * 60)) / 60;
            if (remHours == 0) {
                valueText = String.valueOf(days);
                unitText = "天";
            } else {
                valueText = days + "天" + remHours + "时";
                unitText = "";
            }
        }

        LocalDate today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate();
        LocalDateTime alarmDateTime = Instant.ofEpochMilli(alarmMillis).atZone(zoneId).toLocalDateTime();
        long dayDiff = ChronoUnit.DAYS.between(today, alarmDateTime.toLocalDate());
        String timeLabel;
        if (dayDiff == 0) {
            timeLabel = "今天 " + alarmDateTime.format(TIME_FMT);
        } else if (dayDiff == 1) {
            timeLabel = "明天 " + alarmDateTime.format(TIME_FMT);
        } else {
            timeLabel = alarmDateTime.format(DATE_TIME_FMT);
        }

        String displayText = unitText.isEmpty() ? valueText : (valueText + unitText);
        return new Result(true, valueText, unitText, displayText, timeLabel, totalMinutes);
    }

    /**
     * 将新日志行追加到环形文本缓冲区，最多保留 maxLines 行（纯 Java 实现，便于单元测试）。
     */
    public static String appendLogLine(String existing, String newLine, int maxLines) {
        if (newLine == null || newLine.trim().isEmpty() || maxLines <= 0) {
            return existing == null ? "" : existing;
        }
        java.util.List<String> lines = new java.util.ArrayList<>();
        if (existing != null && !existing.trim().isEmpty()) {
            String[] parts = existing.split("\\r?\\n");
            for (String part : parts) {
                if (part != null && !part.trim().isEmpty()) {
                    lines.add(part.trim());
                }
            }
        }
        lines.add(newLine.trim());
        int start = Math.max(0, lines.size() - maxLines);
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < lines.size(); i++) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(lines.get(i));
        }
        return sb.toString();
    }
}
