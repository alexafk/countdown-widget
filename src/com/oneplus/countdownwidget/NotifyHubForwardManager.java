package com.oneplus.countdownwidget;

import android.content.Context;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 异步转发任务管理器：将分享链接推送至斯巴达 NotifyHub；
 * 若转发的是微信视频号，则在独立线程池轮询回查服务端生成的无水印视频直链并回写本地。
 */
public final class NotifyHubForwardManager {

    public interface Callback {
        void onComplete(boolean success, String message);
    }

    public interface UpdateListener {
        void onItemUpdated(String itemId, boolean gotVideoUrl, String message);
    }

    private static final long POLL_TIMEOUT_MS = 150_000L;
    private static final int MAX_CONSECUTIVE_POLL_ERRORS = 3;

    private static final ExecutorService SEND_EXECUTOR = Executors.newSingleThreadExecutor();
    private static final ExecutorService POLL_EXECUTOR = Executors.newFixedThreadPool(2);
    private static final Set<String> IN_FLIGHT = Collections.synchronizedSet(new HashSet<String>());
    private static final CopyOnWriteArraySet<UpdateListener> LISTENERS = new CopyOnWriteArraySet<>();

    private NotifyHubForwardManager() {
    }

    public static void addUpdateListener(UpdateListener listener) {
        if (listener != null) {
            LISTENERS.add(listener);
        }
    }

    public static void removeUpdateListener(UpdateListener listener) {
        if (listener != null) {
            LISTENERS.remove(listener);
        }
    }

    private static void notifyListeners(String itemId, boolean gotVideoUrl, String message) {
        for (UpdateListener listener : LISTENERS) {
            try {
                listener.onItemUpdated(itemId, gotVideoUrl, message == null ? "" : message);
            } catch (Exception ignored) {
            }
        }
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
                callback.onComplete(false, "正在处理中，请勿重复操作");
            }
            return;
        }

        SharedItemStore.updateSyncStatus(appCtx, item.id, SharedItem.SYNC_SYNCING, "正在转发至 NotifyHub…", "");
        notifyListeners(item.id, false, "正在转发至 NotifyHub…");

        SEND_EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                boolean handedOffToPoll = false;
                try {
                    final NotifyHubClient.SendResult result = NotifyHubClient.sendItem(cfg, item);
                    boolean shouldPollVideo = SharedItemParser.TYPE_WECHAT_VIDEO.equals(item.type)
                            && !result.messageId.isEmpty()
                            && result.queuedActions > 0;
                    if (!shouldPollVideo) {
                        SharedItemStore.updateSyncResult(
                                appCtx,
                                item.id,
                                SharedItem.SYNC_SYNCED,
                                result.summary,
                                result.messageId,
                                ""
                        );
                        notifyListeners(item.id, false, result.summary);
                        if (callback != null) {
                            callback.onComplete(true, result.summary);
                        }
                        return;
                    }

                    // 视频号已入队，保持 IN_FLIGHT 并移交后台线程池轮询直链，不阻塞后续转发
                    String pendingMsg = "已转发至 NotifyHub，正在解析无水印视频直链…";
                    SharedItemStore.updateSyncResult(
                            appCtx,
                            item.id,
                            SharedItem.SYNC_SYNCING,
                            pendingMsg,
                            result.messageId,
                            ""
                    );
                    notifyListeners(item.id, false, pendingMsg);
                    handedOffToPoll = true;
                    POLL_EXECUTOR.execute(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                pollVideoResult(appCtx, cfg, item.id, result.messageId, callback);
                            } finally {
                                IN_FLIGHT.remove(item.id);
                            }
                        }
                    });
                } catch (Exception e) {
                    String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                    SharedItemStore.updateSyncStatus(appCtx, item.id, SharedItem.SYNC_FAILED, msg, "");
                    notifyListeners(item.id, false, msg);
                    if (callback != null) {
                        callback.onComplete(false, msg);
                    }
                } finally {
                    if (!handedOffToPoll) {
                        IN_FLIGHT.remove(item.id);
                    }
                }
            }
        });
    }

    /**
     * 手动刷新指定视频号条目的直链 URL：若已记录服务端 messageId 则直接回查，否则降级重新转发命中去重。
     */
    public static void refreshVideoUrlAsync(final Context context, final SharedItem item, final Callback callback) {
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
        final String msgId = item.memosName == null ? "" : item.memosName.trim();
        if (!msgId.startsWith("msg_")) {
            forwardItemAsync(appCtx, item, callback);
            return;
        }
        if (!IN_FLIGHT.add(item.id)) {
            if (callback != null) {
                callback.onComplete(false, "正在获取直链中，请稍候");
            }
            return;
        }

        SharedItemStore.updateSyncResult(appCtx, item.id, SharedItem.SYNC_SYNCING, "正在获取无水印视频直链…", msgId, "");
        notifyListeners(item.id, false, "正在获取无水印视频直链…");

        POLL_EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    NotifyHubClient.VideoResult vr = NotifyHubClient.fetchHookResult(cfg, msgId);
                    applyVideoResultOnce(appCtx, item.id, msgId, vr, callback);
                } catch (Exception e) {
                    String err = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                    SharedItemStore.updateSyncResult(appCtx, item.id, SharedItem.SYNC_SYNCED,
                            "获取直链失败：" + err, msgId, "");
                    notifyListeners(item.id, false, err);
                    if (callback != null) {
                        callback.onComplete(false, err);
                    }
                } finally {
                    IN_FLIGHT.remove(item.id);
                }
            }
        });
    }

    private static void pollVideoResult(Context appCtx, NotifyHubConfig cfg,
                                        String itemId, String messageId, Callback callback) {
        long startMs = System.currentTimeMillis();
        int consecutiveErrors = 0;

        while (System.currentTimeMillis() - startMs < POLL_TIMEOUT_MS) {
            long elapsed = System.currentTimeMillis() - startMs;
            long sleepMs = elapsed < 10_000L ? 2_000L : (elapsed < 60_000L ? 3_000L : 5_000L);
            try {
                Thread.sleep(sleepMs);
            } catch (InterruptedException ignored) {
                break;
            }

            try {
                NotifyHubClient.VideoResult vr = NotifyHubClient.fetchHookResult(cfg, messageId);
                consecutiveErrors = 0;
                if ("pending".equals(vr.status)) {
                    continue;
                }
                applyVideoResultOnce(appCtx, itemId, messageId, vr, callback);
                return;
            } catch (Exception e) {
                consecutiveErrors++;
                if (consecutiveErrors >= MAX_CONSECUTIVE_POLL_ERRORS) {
                    String msg = "轮询视频直链失败，可稍后点“获取直链”重试";
                    SharedItemStore.updateSyncResult(appCtx, itemId, SharedItem.SYNC_SYNCED, msg, messageId, "");
                    notifyListeners(itemId, false, msg);
                    if (callback != null) {
                        callback.onComplete(false, msg);
                    }
                    return;
                }
            }
        }

        String timeoutMsg = "服务端仍在后台下载视频，可稍后点“获取直链”刷新";
        SharedItemStore.updateSyncResult(appCtx, itemId, SharedItem.SYNC_SYNCED, timeoutMsg, messageId, "");
        notifyListeners(itemId, false, timeoutMsg);
        if (callback != null) {
            callback.onComplete(true, timeoutMsg);
        }
    }

    private static void applyVideoResultOnce(Context appCtx, String itemId, String messageId,
                                             NotifyHubClient.VideoResult vr, Callback callback) {
        if ("done".equals(vr.status)) {
            if (!vr.videoUrl.isEmpty()) {
                String prefix = vr.deduplicated ? "已复用服务端已有无水印直链" : "已获取无水印视频直链";
                String msg = prefix + (vr.videoSizeText.isEmpty() ? "" : ("（" + vr.videoSizeText + "）"));
                SharedItemStore.updateSyncResult(appCtx, itemId, SharedItem.SYNC_SYNCED, msg, messageId, vr.videoUrl);
                notifyListeners(itemId, true, msg);
                if (callback != null) {
                    callback.onComplete(true, msg);
                }
                return;
            }
            String note = vr.note.isEmpty() ? "服务端已完成采集，未获取到无水印直链" : vr.note;
            SharedItemStore.updateSyncResult(appCtx, itemId, SharedItem.SYNC_SYNCED, note, messageId, "");
            notifyListeners(itemId, false, note);
            if (callback != null) {
                callback.onComplete(true, note);
            }
            return;
        }
        if ("failed".equals(vr.status)) {
            String err = vr.error.isEmpty() ? "服务端采集视频号失败" : vr.error;
            SharedItemStore.updateSyncResult(appCtx, itemId, SharedItem.SYNC_FAILED, err, messageId, "");
            notifyListeners(itemId, false, err);
            if (callback != null) {
                callback.onComplete(false, err);
            }
            return;
        }
        if ("no_action".equals(vr.status)) {
            String msg = "已转发至 NotifyHub（服务端未命中视频号采集动作）";
            SharedItemStore.updateSyncResult(appCtx, itemId, SharedItem.SYNC_SYNCED, msg, messageId, "");
            notifyListeners(itemId, false, msg);
            if (callback != null) {
                callback.onComplete(true, msg);
            }
            return;
        }
        String pendingMsg = "服务端仍在解析视频，可稍后再点“获取直链”";
        SharedItemStore.updateSyncResult(appCtx, itemId, SharedItem.SYNC_SYNCED, pendingMsg, messageId, "");
        notifyListeners(itemId, false, pendingMsg);
        if (callback != null) {
            callback.onComplete(true, pendingMsg);
        }
    }
}
