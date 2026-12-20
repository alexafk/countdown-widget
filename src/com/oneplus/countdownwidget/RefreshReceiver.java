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
        if (RefreshScheduler.ACTION_ALARM_REFRESH.equals(action)
                || "android.app.action.NEXT_ALARM_CLOCK_CHANGED".equals(action)) {
            AlarmWidgetRenderer.updateAllWidgets(context);
            return;
        }
        WidgetRenderer.updateAllWidgets(context);
        AlarmWidgetRenderer.updateAllWidgets(context);
    }
}
