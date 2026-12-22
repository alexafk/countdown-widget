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
            ScreenRefreshMonitor.ensureRegistered(context);
            // 熄屏时彻底停止分钟级刷新与闹钟挂起，等下次亮屏/解锁即刻刷新
            if (!AlarmWidgetRenderer.isScreenInteractive(context)) {
                AlarmWidgetRenderer.cancelTick(context);
                return;
            }
            AlarmWidgetRenderer.updateAllWidgets(context, true);
            return;
        }
        if (Intent.ACTION_USER_PRESENT.equals(action)) {
            ScreenRefreshMonitor.ensureRegistered(context);
            if (AlarmWidgetRenderer.getAllPlacedAlarmWidgetIds(context).length > 0) {
                AlarmWidgetRenderer.updateAllWidgets(context, true);
            }
            return;
        }
        if ("android.app.action.NEXT_ALARM_CLOCK_CHANGED".equals(action)) {
            ScreenRefreshMonitor.ensureRegistered(context);
            AlarmWidgetRenderer.updateAllWidgets(context, true);
            return;
        }
        boolean forceFull = "android.intent.action.BOOT_COMPLETED".equals(action)
                || "android.intent.action.MY_PACKAGE_REPLACED".equals(action);
        ScreenRefreshMonitor.ensureRegistered(context);
        WidgetRenderer.updateAllWidgets(context, !forceFull);
        AlarmWidgetRenderer.updateAllWidgets(context, !forceFull);
    }
}
