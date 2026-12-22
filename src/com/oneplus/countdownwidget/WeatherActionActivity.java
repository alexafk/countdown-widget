package com.oneplus.countdownwidget;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.widget.Toast;

/**
 * 透明无界面跳转 Activity：
 * - OPEN_CALENDAR：直接打开系统日历（优先 ColorOS 日历，兼容其他 ROM / 标准日历 URI）；
 * - OPEN_WEATHER：直接打开系统天气（优先 ColorOS 天气），并顺便在后台静默刷新小组件天气缓存。
 */
public class WeatherActionActivity extends Activity {

    public static final String EXTRA_ACTION_TYPE = "extra_action_type";
    public static final String ACTION_OPEN_CALENDAR = "open_calendar";
    public static final String ACTION_OPEN_WEATHER = "open_weather";

    private static final String[] WEATHER_PACKAGES = new String[] {
            "com.coloros.weather2",
            "com.heytap.weather",
            "com.oneplus.weather",
            "com.miui.weather2",
            "com.huawei.android.totemweather",
            "com.sec.android.daemonapp"
    };

    private static final String[] CALENDAR_PACKAGES = new String[] {
            "com.coloros.calendar",
            "com.oneplus.calendar",
            "com.android.calendar",
            "com.google.android.calendar",
            "com.miui.calendar",
            "com.huawei.calendar"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AlarmMonitorService.syncState(this);
        ScreenRefreshMonitor.ensureRegistered(this);
        if (AlarmWidgetRenderer.getAllPlacedAlarmWidgetIds(this).length > 0) {
            AlarmWidgetRenderer.updateAllWidgets(this, false, "WIDGET_TAP");
        }
        String type = getIntent() != null ? getIntent().getStringExtra(EXTRA_ACTION_TYPE) : "";
        if (ACTION_OPEN_CALENDAR.equals(type)) {
            openSystemCalendar();
        } else if (ACTION_OPEN_WEATHER.equals(type)) {
            // 打开系统天气的同时，在后台静默刷新一次小组件天气缓存
            WeatherWidgetRenderer.refreshAllIfStale(this, true);
            openSystemWeather();
        }
        finish();
        overridePendingTransition(0, 0);
    }

    private void openSystemCalendar() {
        if (launchFirstInstalled(CALENDAR_PACKAGES)) {
            return;
        }
        try {
            Uri.Builder builder = CalendarContract.CONTENT_URI.buildUpon();
            builder.appendPath("time");
            android.content.ContentUris.appendId(builder, System.currentTimeMillis());
            Intent intent = new Intent(Intent.ACTION_VIEW).setData(builder.build());
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "未找到系统日历应用", Toast.LENGTH_SHORT).show();
        }
    }

    private void openSystemWeather() {
        if (launchFirstInstalled(WEATHER_PACKAGES)) {
            return;
        }
        Toast.makeText(this, "未找到系统天气应用，已为您刷新天气", Toast.LENGTH_SHORT).show();
    }

    private boolean launchFirstInstalled(String[] packages) {
        PackageManager pm = getPackageManager();
        for (String pkg : packages) {
            try {
                Intent launch = pm.getLaunchIntentForPackage(pkg);
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(launch);
                    return true;
                }
            } catch (Exception ignored) {
            }
        }
        return false;
    }
}
