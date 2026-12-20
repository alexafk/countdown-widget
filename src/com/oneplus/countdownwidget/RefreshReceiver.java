package com.oneplus.countdownwidget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * 接收跨午夜、闹钟变化、日期变化、手动改时间、时区切换、开机及覆盖安装广播，刷新所有小工具。
 */
public class RefreshReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        String action = intent.getAction();
        if (RefreshScheduler.ACTION_ALARM_REFRESH.equals(action)) {
            // 熄屏时不重绘，只重新挂起非唤醒 RTC 闹钟等待亮屏后补发刷新
            if (!AlarmWidgetRenderer.isScreenInteractive(context)) {
                if (AlarmWidgetRenderer.getAllPlacedAlarmWidgetIds(context).length > 0
                        && AlarmWidgetRenderer.getNextAlarmTimeMillis(context) > System.currentTimeMillis()) {
                    AlarmWidgetRenderer.scheduleNextMinuteTick(context);
                } else {
                    AlarmWidgetRenderer.cancelTick(context);
                }
                return;
            }
            AlarmWidgetRenderer.updateAllWidgets(context, true);
            return;
        }
        if ("android.app.action.NEXT_ALARM_CLOCK_CHANGED".equals(action)) {
            AlarmWidgetRenderer.updateAllWidgets(context, true);
            return;
        }
        boolean forceFull = "android.intent.action.BOOT_COMPLETED".equals(action)
                || "android.intent.action.MY_PACKAGE_REPLACED".equals(action);
        WidgetRenderer.updateAllWidgets(context, !forceFull);
        AlarmWidgetRenderer.updateAllWidgets(context, !forceFull);
    }
}
