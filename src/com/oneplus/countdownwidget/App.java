package com.oneplus.countdownwidget;

import android.app.Application;

/**
 * 应用入口：进程启动后自动恢复闹钟小组件的亮屏/解锁监听，确保熄屏零刷新、亮屏即刻更新。
 */
public class App extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        ScreenRefreshMonitor.ensureRegistered(this);
        AlarmMonitorService.syncState(this);
    }
}
