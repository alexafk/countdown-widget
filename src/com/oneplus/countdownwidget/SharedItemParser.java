package com.oneplus.countdownwidget;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 纯 Java 分享内容识别与微信聊天记录 .zip 文本解析工具（不依赖 Android SDK，便于单元测试）。
 */
public final class SharedItemParser {

    public static final String TYPE_WECHAT_ARTICLE = "WECHAT_ARTICLE";
    public static final String TYPE_WECHAT_VIDEO = "WECHAT_VIDEO";
    public static final String TYPE_LINK = "LINK";
    public static final String TYPE_TEXT = "TEXT";
    public static final String TYPE_IMAGE = "IMAGE";
    public static final String TYPE_VIDEO = "VIDEO";

    private static final Pattern URL_PATTERN = Pattern.compile("https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+");

    public static final class ParsedText {
        public final String type;
        public final String title;
        public final String url;
        public final String text;

        public ParsedText(String type, String title, String url, String text) {
            this.type = type;
            this.title = title;
            this.url = url;
            this.text = text;
        }

        public boolean isWeChatLink() {
            return TYPE_WECHAT_ARTICLE.equals(type) || TYPE_WECHAT_VIDEO.equals(type);
        }
    }

    private SharedItemParser() {
    }

    /**
     * 解析微信转发的聊天记录.txt 内容，支持跨行标题与 URL 关联，仅提取公众号和视频号/标记链接（自动忽略图片、视频和纯文本）。
     */
    public static List<ParsedText> parseWeChatChatLog(String chatLogText) {
        List<ParsedText> results = new ArrayList<>();
        if (chatLogText == null || chatLogText.trim().isEmpty()) {
            return results;
        }
        String[] lines = chatLogText.split("\\r?\\n");
        String pendingHintType = "";
        String pendingTitle = "";

        for (String rawLine : lines) {
            if (rawLine == null) {
                continue;
            }
            String line = stripWeChatPrefix(rawLine.trim());
            if (line.isEmpty()) {
                continue;
            }
            // 明确跳过图片/视频/文件占位行，并清空跨行暂存
            if (line.startsWith("[图片]") || line.startsWith("[视频]") || line.startsWith("[文件]")
                    || line.startsWith("[语音]") || line.startsWith("[表情]")) {
                pendingHintType = "";
                pendingTitle = "";
                continue;
            }

            String hintType = "";
            boolean explicitLinkTag = false;
            if (line.startsWith("[视频号]")) {
                hintType = TYPE_WECHAT_VIDEO;
                line = line.substring("[视频号]".length()).trim();
            } else if (line.startsWith("[链接]")) {
                explicitLinkTag = true;
                line = line.substring("[链接]".length()).trim();
            } else if (line.startsWith("[公众号]")) {
                hintType = TYPE_WECHAT_ARTICLE;
                explicitLinkTag = true;
                line = line.substring("[公众号]".length()).trim();
            }

            String urlInLine = extractFirstUrl(line);
            if (urlInLine.isEmpty()) {
                // 本行不含 URL：若已有标签或有实质内容，则暂存以便与下一行 URL 合并
                if (!line.isEmpty()) {
                    if (!hintType.isEmpty()) {
                        pendingHintType = hintType;
                        pendingTitle = line;
                    } else if (explicitLinkTag) {
                        pendingHintType = TYPE_LINK;
                        pendingTitle = line;
                    } else {
                        // 无标签的普通文本行，暂存为候选标题（若之前未有明确标签，则重置为普通）
                        pendingHintType = "";
                        pendingTitle = line;
                    }
                }
                continue;
            }

            // 本行包含 URL：若本行无自带标题，则尝试使用上一行暂存的标题与标签
            String effectiveSubject = "";
            String effectiveHint = hintType;
            String withoutUrl = URL_PATTERN.matcher(line).replaceAll("").replaceAll("\\s+", " ")
                    .replaceAll("^[\\-—:|]+|[\\-—:|]+$", "").trim();
            if (withoutUrl.isEmpty() && !pendingTitle.isEmpty()) {
                effectiveSubject = pendingTitle;
            }
            if (effectiveHint.isEmpty() && !pendingHintType.isEmpty()) {
                effectiveHint = pendingHintType;
            }

            ParsedText parsed = parseText(effectiveSubject, line);
            if (!effectiveHint.isEmpty() && !parsed.url.isEmpty() && TYPE_LINK.equals(parsed.type)) {
                parsed = new ParsedText(effectiveHint, parsed.title, parsed.url, parsed.text);
            }

            // 仅保留公众号与视频号链接（图片/视频/普通外部网页继续过滤）
            if (parsed.isWeChatLink() && !parsed.url.isEmpty()) {
                results.add(parsed);
            }
            pendingHintType = "";
            pendingTitle = "";
        }
        return results;
    }

    /**
     * 智能解码文本字节：优先 UTF-8（含 BOM 剥离），支持 UTF-16 BOM，若出现 UTF-8 解码替换符则自动回退 GBK。
     */
    public static String decodeTextBytes(byte[] raw) {
        if (raw == null || raw.length == 0) {
            return "";
        }
        if (raw.length >= 2) {
            if ((raw[0] & 0xFF) == 0xFF && (raw[1] & 0xFF) == 0xFE) {
                return new String(raw, 2, raw.length - 2, StandardCharsets.UTF_16LE);
            }
            if ((raw[0] & 0xFF) == 0xFE && (raw[1] & 0xFF) == 0xFF) {
                return new String(raw, 2, raw.length - 2, StandardCharsets.UTF_16BE);
            }
        }
        int offset = 0;
        if (raw.length >= 3 && (raw[0] & 0xFF) == 0xEF
                && (raw[1] & 0xFF) == 0xBB && (raw[2] & 0xFF) == 0xBF) {
            offset = 3;
        }
        String utf8 = new String(raw, offset, raw.length - offset, StandardCharsets.UTF_8);
        if (utf8.indexOf('\uFFFD') >= 0) {
            try {
                return new String(raw, Charset.forName("GBK"));
            } catch (Exception ignored) {
            }
        }
        return utf8;
    }

    private static String stripWeChatPrefix(String s) {
        String out = s;
        // 去掉微信聊天记录每行开头的 "·"、"•"、"●"、BOM 等符号
        while (!out.isEmpty()) {
            char c = out.charAt(0);
            if (c == '\uFEFF' || c == '·' || c == '•' || c == '●' || c == ' ' || c == '\t') {
                out = out.substring(1);
            } else {
                break;
            }
        }
        return out.trim();
    }

    /**
     * 解析分享的文本与可选主题，自动识别公众号链接、视频号链接、普通网页链接或纯文本。
     */
    public static ParsedText parseText(String subject, String rawText) {
        String safeSubject = subject == null ? "" : subject.trim();
        String safeText = rawText == null ? "" : rawText.trim();
        String url = extractFirstUrl(safeText);
        if (url.isEmpty()) {
            url = extractFirstUrl(safeSubject);
        }

        String type = classify(url, safeText + " " + safeSubject);
        String title = resolveTitle(safeSubject, safeText, url, type);
        return new ParsedText(type, title, url, safeText);
    }

    public static String extractFirstUrl(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        Matcher matcher = URL_PATTERN.matcher(input);
        if (matcher.find()) {
            String found = matcher.group();
            // 去除末尾可能误粘连的中文标点或右括号
            while (found.endsWith(")") || found.endsWith("]") || found.endsWith("。") || found.endsWith("，")) {
                found = found.substring(0, found.length() - 1);
            }
            return normalizeWeChatUrl(found);
        }
        return "";
    }

    /**
     * 将微信生态 http:// 链接统一规范化为 https://，避免收藏列表及 Memos 原文链接仍为 http。
     */
    public static String normalizeWeChatUrl(String rawUrl) {
        if (rawUrl == null) {
            return "";
        }
        String u = rawUrl.trim();
        String lower = u.toLowerCase();
        if (lower.startsWith("http://mp.weixin.qq.com/")
                || lower.startsWith("http://weixin.qq.com/")
                || lower.startsWith("http://channels.weixin.qq.com/")) {
            return "https://" + u.substring("http://".length());
        }
        return u;
    }

    private static String classify(String url, String combinedText) {
        String lowerUrl = url.toLowerCase();
        String lowerAll = combinedText.toLowerCase();
        if (lowerUrl.contains("mp.weixin.qq.com")) {
            return TYPE_WECHAT_ARTICLE;
        }
        if (lowerUrl.contains("channels.weixin.qq.com")
                || lowerUrl.contains("weixin.qq.com/sph/")
                || (lowerAll.contains("视频号") && !url.isEmpty())) {
            return TYPE_WECHAT_VIDEO;
        }
        if (!url.isEmpty()) {
            return TYPE_LINK;
        }
        return TYPE_TEXT;
    }

    private static String resolveTitle(String subject, String rawText, String url, String type) {
        if (!subject.isEmpty() && !subject.equals(url)) {
            return truncate(subject, 100);
        }
        if (!rawText.isEmpty()) {
            String withoutUrl = url.isEmpty() ? rawText : URL_PATTERN.matcher(rawText).replaceAll("").trim();
            // 清理多余空白和分隔符
            withoutUrl = withoutUrl.replaceAll("\\s+", " ").replaceAll("^[\\-—:|]+|[\\-—:|]+$", "").trim();
            if (!withoutUrl.isEmpty()) {
                return truncate(withoutUrl, 100);
            }
        }
        if (TYPE_WECHAT_ARTICLE.equals(type)) {
            return "公众号文章";
        }
        if (TYPE_WECHAT_VIDEO.equals(type)) {
            return "视频号内容";
        }
        if (TYPE_LINK.equals(type)) {
            return truncate(url, 100);
        }
        return "微信文本";
    }

    public static String getTypeLabel(String type) {
        if (TYPE_WECHAT_ARTICLE.equals(type)) {
            return "公众号";
        }
        if (TYPE_WECHAT_VIDEO.equals(type)) {
            return "视频号";
        }
        if (TYPE_LINK.equals(type)) {
            return "链接";
        }
        if (TYPE_IMAGE.equals(type)) {
            return "图片";
        }
        if (TYPE_VIDEO.equals(type)) {
            return "视频";
        }
        return "文本";
    }

    public static int getTypeColor(String type) {
        if (TYPE_WECHAT_ARTICLE.equals(type)) {
            return 0xFF07C160; // 微信绿
        }
        if (TYPE_WECHAT_VIDEO.equals(type)) {
            return 0xFFFA9D3B; // 视频号橙
        }
        if (TYPE_LINK.equals(type)) {
            return 0xFF3B82F6; // 链接蓝
        }
        if (TYPE_IMAGE.equals(type)) {
            return 0xFF8B5CF6; // 图片紫
        }
        if (TYPE_VIDEO.equals(type)) {
            return 0xFFEC4899; // 视频粉
        }
        return 0xFF64748B; // 文本灰
    }

    private static String truncate(String s, int maxLen) {
        if (s.length() <= maxLen) {
            return s;
        }
        return s.substring(0, maxLen) + "…";
    }
}
