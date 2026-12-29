package com.oneplus.countdownwidget;

/**
 * 接收到的微信转发内容数据模型（含 NotifyHub 转发状态；保留历史 JSON 字段名以兼容覆盖升级）。
 */
public final class SharedItem {

    public static final String SYNC_NONE = "NONE";
    public static final String SYNC_SYNCING = "SYNCING";
    public static final String SYNC_SYNCED = "SYNCED";
    public static final String SYNC_FAILED = "FAILED";

    public final String id;
    public final String type;
    public final String title;
    public final String text;
    public final String url;
    public final String filePath;
    public final long createdAt;
    public final String memosStatus;
    public final String memosMessage;
    public final String memosName;
    public final String videoUrl;

    public SharedItem(String id, String type, String title, String text,
                      String url, String filePath, long createdAt) {
        this(id, type, title, text, url, filePath, createdAt, SYNC_NONE, "", "", "");
    }

    public SharedItem(String id, String type, String title, String text,
                      String url, String filePath, long createdAt,
                      String memosStatus, String memosMessage, String memosName) {
        this(id, type, title, text, url, filePath, createdAt, memosStatus, memosMessage, memosName, "");
    }

    public SharedItem(String id, String type, String title, String text,
                      String url, String filePath, long createdAt,
                      String memosStatus, String memosMessage, String memosName, String videoUrl) {
        this.id = id;
        this.type = type;
        this.title = title;
        this.text = text;
        this.url = url;
        this.filePath = filePath;
        this.createdAt = createdAt;
        this.memosStatus = (memosStatus == null || memosStatus.isEmpty()) ? SYNC_NONE : memosStatus;
        this.memosMessage = memosMessage == null ? "" : memosMessage;
        this.memosName = memosName == null ? "" : memosName;
        this.videoUrl = videoUrl == null ? "" : videoUrl;
    }

    public SharedItem withSyncStatus(String status, String message, String name) {
        return new SharedItem(id, type, title, text, url, filePath, createdAt, status, message, name, videoUrl);
    }

    public SharedItem withSyncResult(String status, String message, String name, String newVideoUrl) {
        String effectiveVideo = (newVideoUrl != null && !newVideoUrl.trim().isEmpty())
                ? newVideoUrl.trim()
                : this.videoUrl;
        return new SharedItem(id, type, title, text, url, filePath, createdAt, status, message, name, effectiveVideo);
    }

    public boolean isMedia() {
        return SharedItemParser.TYPE_IMAGE.equals(type)
                || SharedItemParser.TYPE_VIDEO.equals(type);
    }

    public boolean hasUrl() {
        return url != null && !url.trim().isEmpty();
    }

    public boolean hasVideoUrl() {
        return videoUrl != null && !videoUrl.trim().isEmpty();
    }
}
