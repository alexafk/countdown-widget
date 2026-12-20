package com.oneplus.countdownwidget;

/**
 * 接收到的微信转发内容数据模型。
 */
public final class SharedItem {

    public final String id;
    public final String type;
    public final String title;
    public final String text;
    public final String url;
    public final String filePath;
    public final long createdAt;

    public SharedItem(String id, String type, String title, String text,
                      String url, String filePath, long createdAt) {
        this.id = id;
        this.type = type;
        this.title = title;
        this.text = text;
        this.url = url;
        this.filePath = filePath;
        this.createdAt = createdAt;
    }

    public boolean isMedia() {
        return SharedItemParser.TYPE_IMAGE.equals(type)
                || SharedItemParser.TYPE_VIDEO.equals(type);
    }

    public boolean hasUrl() {
        return url != null && !url.trim().isEmpty();
    }
}
