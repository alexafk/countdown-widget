package com.oneplus.countdownwidget;

import android.content.Context;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 异步转发任务管理器：将分享链接串行推送至斯巴达 NotifyHub 并回写本地状态（带并发防重入）。
 */
public final class NotifyHubForwardManager {

    public interface Callback {
        void onComplete(boolean success, String message);
    }

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Set<String> IN_FLIGHT = Collections.synchronizedSet(new HashSet<String>());

    private NotifyHubForwardManager() {
    }

    public static void forwardItemAsync(final Context context, final SharedItem item, final Callback callback) {
        if (item == null || item.id == null || item.id.isEmpty()) {
            if (callback != null) {
                callback.onComplete(false, "无效的转发条目");
            }
            return;
        }
        final Context appCtx = context.getApplicationContext();
        final NotifyHubConfig cfg = NotifyHubPreferences.load(appCtx);
        if (!cfg.isConfigured()) {
            if (callback != null) {
                callback.onComplete(false, "请先配置 NotifyHub Hook 推送地址");
            }
            return;
        }
        if (!IN_FLIGHT.add(item.id)) {
            if (callback != null) {
                callback.onComplete(false, "正在转发中，请勿重复操作");
            }
            return;
        }

        SharedItemStore.updateSyncStatus(appCtx, item.id, SharedItem.SYNC_SYNCING, "正在转发至 NotifyHub…", "");

        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    NotifyHubClient.SendResult result = NotifyHubClient.sendItem(cfg, item);
                    SharedItemStore.updateSyncResult(
                            appCtx,
                            item.id,
                            SharedItem.SYNC_SYNCED,
                            result.summary,
                            result.messageId,
                            ""
                    );
                    if (callback != null) {
                        callback.onComplete(true, result.summary);
                    }
                } catch (Exception e) {
                    String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                    SharedItemStore.updateSyncStatus(appCtx, item.id, SharedItem.SYNC_FAILED, msg, "");
                    if (callback != null) {
                        callback.onComplete(false, msg);
                    }
                } finally {
                    IN_FLIGHT.remove(item.id);
                }
            }
        });
    }
}
