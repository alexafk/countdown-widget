package com.oneplus.countdownwidget;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 亮屏刷新轻量诊断与状态记录工具：
 * - 记录最近 8 条亮屏/解锁/服务/手动刷新触发事件；
 * - 记录最近一次前台服务拉起异常（避免静默失败难以排查）；
 * - 记录最近一次渲染的下一个闹钟时间戳，用于在闹钟刚过期时触发最后一次切回“无”的刷新。
 */
public final class RefreshDiagnostics {

    private static final String PREFS_NAME = "refresh_diagnostics";
    private static final String KEY_EVENT_LOG = "event_log";
    private static final String KEY_FGS_ERROR = "fgs_error";
    private static final String KEY_LAST_ALARM_MS = "last_alarm_ms";
    private static final int MAX_LOG_LINES = 8;

    private RefreshDiagnostics() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static String nowTimeStr() {
        return new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
    }

    /**
     * 追加一条刷新事件日志（保留最新 8 条）。
     */
    public static synchronized void recordEvent(Context context, String source, String detail) {
        if (context == null) {
            return;
        }
        String tag = (source == null || source.isEmpty()) ? "AUTO" : source;
        String msg = detail == null ? "" : detail;
        String line = nowTimeStr() + " [" + tag + "] " + msg;
        android.util.Log.i("BCountdownRefresh", line);
        SharedPreferences sp = prefs(context);
        String updated = AlarmFormatter.appendLogLine(sp.getString(KEY_EVENT_LOG, ""), line, MAX_LOG_LINES);
        sp.edit().putString(KEY_EVENT_LOG, updated).apply();
    }

    public static synchronized String getEventLog(Context context) {
        if (context == null) {
            return "";
        }
        return prefs(context).getString(KEY_EVENT_LOG, "");
    }

    /**
     * 记录前台服务拉起失败原因。
     */
    public static synchronized void recordFgsError(Context context, Throwable t) {
        if (context == null || t == null) {
            return;
        }
        String msg = t.getMessage() == null ? "" : t.getMessage();
        String line = nowTimeStr() + " " + t.getClass().getSimpleName() + ": " + msg;
        prefs(context).edit().putString(KEY_FGS_ERROR, line).apply();
        recordEvent(context, "FGS_ERR", t.getClass().getSimpleName() + ": " + msg);
    }

    public static synchronized void clearFgsError(Context context) {
        if (context == null) {
            return;
        }
        prefs(context).edit().remove(KEY_FGS_ERROR).apply();
    }

    public static synchronized String getLastFgsError(Context context) {
        if (context == null) {
            return "";
        }
        return prefs(context).getString(KEY_FGS_ERROR, "");
    }

    public static synchronized void setLastRenderedAlarmMillis(Context context, long alarmMillis) {
        if (context == null) {
            return;
        }
        prefs(context).edit().putLong(KEY_LAST_ALARM_MS, alarmMillis).apply();
    }

    public static synchronized long getLastRenderedAlarmMillis(Context context) {
        if (context == null) {
            return -1L;
        }
        return prefs(context).getLong(KEY_LAST_ALARM_MS, -1L);
    }
}
