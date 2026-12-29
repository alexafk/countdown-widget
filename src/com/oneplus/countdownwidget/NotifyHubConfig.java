package com.oneplus.countdownwidget;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 斯巴达 NotifyHub 转发配置模型（纯 Java，零 Android 依赖，便于单元测试）。
 */
public final class NotifyHubConfig {

    public static final String DEFAULT_HOOK_URL = "https://msg.kapen.com/hook/wechat";
    public static final String DEFAULT_MEMOS_PAGE_URL = "https://msg.kapen.com/memos?token=nhm_DmwuLVKAQhd3qePK";
    public static final String DEFAULT_TAGS = "微信收藏";

    public final String hookUrl;
    public final String token;
    public final String tags;
    public final boolean autoForward;
    public final String memosUrl;

    public NotifyHubConfig(String hookUrl, String token, String tags, boolean autoForward) {
        this(hookUrl, token, tags, autoForward, "");
    }

    public NotifyHubConfig(String hookUrl, String token, String tags, boolean autoForward, String memosUrl) {
        this.hookUrl = normalizeHookUrl(hookUrl);
        this.token = token == null ? "" : token.trim();
        this.tags = (tags == null || tags.trim().isEmpty()) ? DEFAULT_TAGS : tags.trim();
        this.autoForward = autoForward;
        this.memosUrl = memosUrl == null ? "" : memosUrl.trim();
    }

    public boolean isConfigured() {
        return !hookUrl.isEmpty();
    }

    /**
     * 规范化 Hook 推送地址：去除空白和末尾斜杠；若仅填写裸域名（如 https://msg.kapen.com）则自动补全 /hook/wechat。
     */
    public static String normalizeHookUrl(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        if (s.isEmpty()) {
            return "";
        }
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        int schemeIdx = s.indexOf("://");
        if (schemeIdx > 0) {
            String rest = s.substring(schemeIdx + 3);
            if (!rest.isEmpty() && rest.indexOf('/') < 0) {
                return s + "/hook/wechat";
            }
        }
        return s;
    }

    /**
     * 根据 Hook 地址推导 NotifyHub 根地址（scheme://host[:port]）。
     */
    private static String extractOrigin(String hookUrl) {
        String norm = normalizeHookUrl(hookUrl);
        if (norm.isEmpty()) {
            return "";
        }
        try {
            URI uri = URI.create(norm);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null || scheme.isEmpty() || host.isEmpty()) {
                return "";
            }
            int port = uri.getPort();
            return port > 0 ? (scheme + "://" + host + ":" + port) : (scheme + "://" + host);
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * 根据 Hook 地址推导健康检查地址（/health）。
     */
    public static String buildHealthUrl(String hookUrl) {
        String origin = extractOrigin(hookUrl);
        return origin.isEmpty() ? "" : (origin + "/health");
    }

    /**
     * 根据 Hook 地址推导 NotifyHub 内置 Memos 页面地址（/memos）。
     */
    public static String buildMemosPageUrl(String hookUrl) {
        String origin = extractOrigin(hookUrl);
        return origin.isEmpty() ? DEFAULT_MEMOS_PAGE_URL : (origin + "/memos");
    }

    /**
     * 解析当前生效的 Memos 打开地址（支持完整 URL、相对路径、纯 token 或留空回退默认 /memos）。
     */
    public String resolveMemosPageUrl() {
        return resolveMemosPageUrl(this.memosUrl, this.hookUrl);
    }

    /**
     * 解析自定义 Memos 页面链接（留空且为默认域名时使用内置公开链接）。
     */
    public static String resolveMemosPageUrl(String customMemosUrl, String hookUrl) {
        String trimmed = customMemosUrl == null ? "" : customMemosUrl.trim();
        if (trimmed.isEmpty()) {
            String origin = extractOrigin(hookUrl);
            if (origin.isEmpty() || "https://msg.kapen.com".equalsIgnoreCase(origin)) {
                return DEFAULT_MEMOS_PAGE_URL;
            }
            return buildMemosPageUrl(hookUrl);
        }
        String lower = trimmed.toLowerCase();
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return trimmed;
        }
        if (trimmed.startsWith("/")) {
            String origin = extractOrigin(hookUrl);
            return origin.isEmpty() ? DEFAULT_MEMOS_PAGE_URL : (origin + trimmed);
        }
        if (trimmed.indexOf("://") < 0 && trimmed.indexOf('/') < 0 && !trimmed.matches(".*\\s+.*")) {
            try {
                return buildMemosPageUrl(hookUrl) + "?token="
                        + URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name());
            } catch (Exception ignored) {
            }
        }
        return trimmed;
    }

    /**
     * 根据 Hook 地址与消息 ID 推导采集结果回查地址。
     * 支持 /hook/{slug}、/hook/{slug}/{token} 与 /api/v1/messages。
     */
    public static String buildHookResultUrl(String hookUrl, String messageId) {
        String norm = normalizeHookUrl(hookUrl);
        String msgId = messageId == null ? "" : messageId.trim();
        if (norm.isEmpty() || msgId.isEmpty()) {
            return "";
        }
        String origin = extractOrigin(norm);
        if (origin.isEmpty()) {
            return "";
        }
        try {
            URI uri = URI.create(norm);
            String path = uri.getPath();
            if (path == null) {
                return "";
            }
            while (path.endsWith("/")) {
                path = path.substring(0, path.length() - 1);
            }
            String encMsgId = URLEncoder.encode(msgId, StandardCharsets.UTF_8.name());
            if (path.endsWith("/api/v1/messages")) {
                return origin + "/api/v1/messages/" + encMsgId + "/result";
            }
            if (path.startsWith("/hook/")) {
                String rest = path.substring("/hook/".length());
                String[] parts = rest.split("/");
                if (parts.length == 1 && !parts[0].isEmpty()) {
                    return origin + "/hook/" + parts[0] + "/result/" + encMsgId;
                }
                if (parts.length == 2 && !parts[0].isEmpty() && !parts[1].isEmpty()) {
                    String encTok = URLEncoder.encode(parts[1], StandardCharsets.UTF_8.name());
                    return origin + "/hook/" + parts[0] + "/result/" + encMsgId + "?token=" + encTok;
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    /**
     * 将服务端返回的相对媒体路径补全为与 Hook 地址同源同协议的绝对 URL。
     */
    public static String resolveAbsoluteUrl(String hookUrl, String pathOrUrl) {
        if (pathOrUrl == null) {
            return "";
        }
        String val = pathOrUrl.trim();
        if (val.isEmpty()) {
            return "";
        }
        String lower = val.toLowerCase();
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return val;
        }
        if (val.startsWith("/")) {
            String origin = extractOrigin(hookUrl);
            if (!origin.isEmpty()) {
                return origin + val;
            }
        }
        return val;
    }

    /**
     * 解析空格或中英文逗号分隔的标签列表，统一去除前导 # 并去重。
     */
    public static List<String> parseTags(String raw) {
        Set<String> set = new LinkedHashSet<>();
        if (raw != null && !raw.trim().isEmpty()) {
            String normalized = raw.replace('，', ' ')
                    .replace(',', ' ')
                    .replace('\t', ' ')
                    .replace('\r', ' ')
                    .replace('\n', ' ');
            String[] parts = normalized.split("\\s+");
            for (String p : parts) {
                String cleaned = p.trim();
                while (cleaned.startsWith("#")) {
                    cleaned = cleaned.substring(1).trim();
                }
                if (!cleaned.isEmpty()) {
                    set.add(cleaned);
                }
            }
        }
        return new ArrayList<>(set);
    }
}
