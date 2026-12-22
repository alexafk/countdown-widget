package com.oneplus.countdownwidget;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * 安排次日 00:00:05 的非精确闹钟，在无需敏感权限的前提下实现跨午夜自动刷新。
 */
public final class RefreshScheduler {

    public static final String ACTION_MIDNIGHT_REFRESH =
            "com.oneplus.countdownwidget.ACTION_MIDNIGHT_REFRESH";
    public static final String ACTION_ALARM_REFRESH =
            "com.oneplus.countdownwidget.ACTION_ALARM_REFRESH";
    public static final String ACTION_WEATHER_MANUAL_REFRESH =
            "com.oneplus.countdownwidget.ACTION_WEATHER_MANUAL_REFRESH";
    private static final int REQUEST_CODE_MIDNIGHT = 10086;

    private RefreshScheduler() {
    }

    public static void scheduleNextMidnight(Context context) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        ZonedDateTime nextMidnight = LocalDate.now()
                .plusDays(1)
                .atStartOfDay(ZoneId.systemDefault())
                .plusSeconds(5);
        long triggerAtMillis = nextMidnight.toInstant().toEpochMilli();
        PendingIntent pi = buildPendingIntent(context);
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, triggerAtMillis, pi);
    }

    public static void cancel(Context context) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        alarmManager.cancel(buildPendingIntent(context));
    }

    private static PendingIntent buildPendingIntent(Context context) {
        Intent intent = new Intent(context, RefreshReceiver.class);
        intent.setAction(ACTION_MIDNIGHT_REFRESH);
        return PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_MIDNIGHT,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }
}
