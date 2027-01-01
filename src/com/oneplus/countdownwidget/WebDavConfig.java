package com.oneplus.countdownwidget;

/**
 * WebDAV 加密云备份配置模型（纯 Java，零 Android 依赖，便于离线单元测试）。
 */
public final class WebDavConfig {

    public static final String DEFAULT_BASE_URL = "https://webdav.123pan.cn/webdav";
    public static final String DEFAULT_FILENAME = "1countdown-backup.enc";

    public final String rawUrl;
    public final String targetUrl;
    public final String username;
    public final String password;
    public final String encryptionKey;
    public final boolean autoBackup;

    public WebDavConfig(String rawUrl, String username, String password,
                        String encryptionKey, boolean autoBackup) {
        String trimmedUrl = rawUrl == null ? "" : rawUrl.trim();
        this.rawUrl = trimmedUrl.isEmpty() ? DEFAULT_BASE_URL : trimmedUrl;
        this.targetUrl = normalizeTargetUrl(this.rawUrl);
        this.username = username == null ? "" : username.trim();
        this.password = password == null ? "" : password;
        this.encryptionKey = encryptionKey == null ? "" : encryptionKey;
        this.autoBackup = autoBackup;
    }

    public boolean isConfigured() {
        return !targetUrl.isEmpty()
                && !username.isEmpty()
                && !password.isEmpty()
                && !encryptionKey.isEmpty();
    }

    /**
     * 规范化 WebDAV 备份目标文件 URL：
     * - 空值返回空；
     * - 末尾为 '/' 时追加默认文件名 1countdown-backup.enc；
     * - 最后路径段不含 '.' 时视为目录并追加 /1countdown-backup.enc；
     * - 已包含扩展名（如 .enc）时原样返回。
     */
    public static String normalizeTargetUrl(String rawUrl) {
        if (rawUrl == null) {
            return "";
        }
        String s = rawUrl.trim();
        if (s.isEmpty()) {
            return "";
        }
        if (s.endsWith("/")) {
            return s + DEFAULT_FILENAME;
        }
        int schemeEnd = s.indexOf("://");
        int pathStart = schemeEnd >= 0 ? s.indexOf('/', schemeEnd + 3) : -1;
        if (pathStart < 0) {
            return s + "/" + DEFAULT_FILENAME;
        }
        int lastSlash = s.lastIndexOf('/');
        String lastSeg = lastSlash >= pathStart ? s.substring(lastSlash + 1) : "";
        if (lastSeg.isEmpty()) {
            return s + DEFAULT_FILENAME;
        }
        if (lastSeg.indexOf('.') < 0) {
            return s + "/" + DEFAULT_FILENAME;
        }
        return s;
    }

    /**
     * 提取目标文件 URL 对应的父目录 URL（末尾带 '/'）。
     */
    public static String buildParentDirUrl(String targetUrl) {
        String norm = normalizeTargetUrl(targetUrl);
        if (norm.isEmpty()) {
            return "";
        }
        int lastSlash = norm.lastIndexOf('/');
        int schemeEnd = norm.indexOf("://");
        if (lastSlash <= (schemeEnd >= 0 ? schemeEnd + 2 : 0)) {
            return norm.endsWith("/") ? norm : (norm + "/");
        }
        return norm.substring(0, lastSlash + 1);
    }
}
