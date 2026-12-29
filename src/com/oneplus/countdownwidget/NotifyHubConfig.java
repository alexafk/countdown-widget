package com.oneplus.countdownwidget;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 斯巴达 NotifyHub 转发配置模型（纯 Java，零 Android 依赖，便于单元测试）。
 */
public final class NotifyHubConfig {

    public static final String DEFAULT_HOOK_URL = "https://msg.kapen.com/hook/wechat";
    public static final String DEFAULT_MEMOS_PAGE_URL = "https://msg.kapen.com/memos";
    public static final String DEFAULT_TAGS = "微信收藏";

    public final String hookUrl;
    public final String token;
    public final String tags;
    public final boolean autoForward;

    public NotifyHubConfig(String hookUrl, String token, String tags, boolean autoForward) {
        this.hookUrl = normalizeHookUrl(hookUrl);
        this.token = token == null ? "" : token.trim();
        this.tags = (tags == null || tags.trim().isEmpty()) ? DEFAULT_TAGS : tags.trim();
        this.autoForward = autoForward;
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
