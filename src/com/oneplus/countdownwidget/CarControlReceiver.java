package com.oneplus.countdownwidget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * 车辆小组件内部远程控车广播接收器（仅限本应用显式调用，exported=false）。
 * 仅允许闭锁/关闭方向指令（远程锁车、远程关窗/关尾门），不含解锁或开窗功能。
 */
public class CarControlReceiver extends BroadcastReceiver {

    public static final String ACTION_REMOTE_LOCK =
            "com.oneplus.countdownwidget.ACTION_CAR_REMOTE_LOCK";
    public static final String ACTION_REMOTE_CLOSE_WINDOW =
            "com.oneplus.countdownwidget.ACTION_CAR_REMOTE_CLOSE_WINDOW";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        String action = intent.getAction();
        final PendingResult pendingResult = goAsync();
        final Runnable finishOnce = new Runnable() {
            private boolean finished = false;

            @Override
            public void run() {
                synchronized (this) {
                    if (finished) {
                        return;
                    }
                    finished = true;
                }
                try {
                    pendingResult.finish();
                } catch (Exception ignored) {
                }
            }
        };

        if (ACTION_REMOTE_LOCK.equals(action)) {
            CarRangeWidgetRenderer.executeRemoteLockAsync(context, finishOnce, null);
        } else if (ACTION_REMOTE_CLOSE_WINDOW.equals(action)) {
            CarRangeWidgetRenderer.executeRemoteCloseWindowsAsync(context, finishOnce, null);
        } else {
            finishOnce.run();
        }
    }
}
