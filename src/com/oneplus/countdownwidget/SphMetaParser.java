package com.oneplus.countdownwidget;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 纯 Java 视频号元数据解析与 Markdown 组装工具（不依赖 Android SDK，便于单元测试）。
 */
public final class SphMetaParser {

    public static final class Meta {
        public final String title;
        public final String author;
        public final String description;
        public final String coverUrl;
        public final String videoUrl;
        public final String sourceNote;

        public Meta(String title, String author, String description,
                    String coverUrl, String videoUrl, String sourceNote) {
            this.title = title == null ? "" : title.trim();
            this.author = author == null ? "" : author.trim();
            this.description = description == null ? "" : description.trim();
            this.coverUrl = coverUrl == null ? "" : coverUrl.trim();
            this.videoUrl = videoUrl == null ? "" : videoUrl.trim();
            this.sourceNote = sourceNote == null ? "" : sourceNote.trim();
        }
    }

    private static final Pattern META_TAG_PATTERN = Pattern.compile("(?is)<meta\\b([^>]*?)>");
    private static final Pattern ATTR_PATTERN = Pattern.compile(
            "(?is)([a-zA-Z_:][a-zA-Z0-9_.:-]*)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'=<>`]+))");
    private static final Pattern HTML_TITLE_PATTERN = Pattern.compile("(?is)<title[^>]*>(.*?)</title>");

    private SphMetaParser() {
    }

    /**
     * 从视频号公开预览页 HTML 中提取 og:title / og:description / og:image（兼容属性任意顺序）。
     */
    public static Meta parsePublicPreviewHtml(String html) {
        if (html == null || html.isEmpty()) {
            return new Meta("", "", "", "", "", "");
        }
        String ogTitle = "";
        String ogDesc = "";
        String ogImage = "";
        String ogAuthor = "";

        Matcher m = META_TAG_PATTERN.matcher(html);
        while (m.find()) {
            String attrs = m.group(1);
            String prop = getAttr(attrs, "property");
            if (prop == null || prop.isEmpty()) {
                prop = getAttr(attrs, "name");
            }
            String content = getAttr(attrs, "content");
            if (prop == null || content == null) {
                continue;
            }
            String pLower = prop.trim().toLowerCase();
            String val = WeChatHtmlToMarkdown.decodeEntities(content).trim();
            if ("og:title".equals(pLower) && ogTitle.isEmpty()) {
                ogTitle = val;
            } else if (("og:description".equals(pLower) || "description".equals(pLower)) && ogDesc.isEmpty()) {
                ogDesc = val;
            } else if ("og:image".equals(pLower) && ogImage.isEmpty()) {
                ogImage = normalizeMediaUrl(val);
            } else if (("og:article:author".equals(pLower) || "author".equals(pLower)) && ogAuthor.isEmpty()) {
                ogAuthor = val;
            }
        }

        if (ogTitle.isEmpty()) {
            Matcher tm = HTML_TITLE_PATTERN.matcher(html);
            if (tm.find()) {
                ogTitle = WeChatHtmlToMarkdown.decodeEntities(tm.group(1)).replaceAll("\\s+", " ").trim();
            }
        }
        return new Meta(ogTitle, ogAuthor, ogDesc, ogImage, "", "");
    }

    /**
     * 组装发送到 Memos 的视频号正文 Markdown（含封面图、无水印视频直链、文案与降级附注）。
     */
    public static String buildVideoBodyMarkdown(Meta meta, String fallbackText, String savedCoverMarkdownUrl) {
        StringBuilder sb = new StringBuilder();
        String effectiveCover = (savedCoverMarkdownUrl != null && !savedCoverMarkdownUrl.trim().isEmpty())
                ? savedCoverMarkdownUrl.trim()
                : (meta != null ? meta.coverUrl : "");
        if (!effectiveCover.isEmpty()) {
            sb.append("![视频封面](").append(effectiveCover).append(")\n\n");
        }

        if (meta != null && !meta.videoUrl.isEmpty()) {
            sb.append("[🎬 无水印视频下载 / 播放](").append(meta.videoUrl).append(")\n\n");
        }

        String desc = meta != null && !meta.description.isEmpty()
                ? meta.description
                : (fallbackText == null ? "" : fallbackText.trim());
        if (!desc.isEmpty()) {
            sb.append(desc).append("\n\n");
        }

        if (meta != null && !meta.sourceNote.isEmpty()) {
            sb.append("> ").append(meta.sourceNote).append("\n\n");
        }
        return sb.toString().trim();
    }

    public static String normalizeMediaUrl(String raw) {
        if (raw == null) {
            return "";
        }
        String u = raw.trim();
        if (u.startsWith("//")) {
            return "https:" + u;
        }
        if (u.startsWith("http://") || u.startsWith("https://")) {
            return u;
        }
        return "";
    }

    /**
     * 规范化视频号解析服务地址：去除末尾斜杠；若仅填写了 http(s)://host[:port]，自动补全 /parse。
     */
    public static String normalizeParseEndpoint(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        if (s.isEmpty()) {
            return "";
        }
        int schemeIdx = s.indexOf("://");
        if (schemeIdx >= 0) {
            String rest = s.substring(schemeIdx + 3);
            if (!rest.isEmpty() && !rest.contains("/")) {
                return s + "/parse";
            }
        }
        return s;
    }

    /**
     * 根据解析服务地址推导 /health 健康检查地址。
     */
    public static String buildHealthEndpoint(String raw) {
        String parseUrl = normalizeParseEndpoint(raw);
        if (parseUrl.isEmpty()) {
            return "";
        }
        if (parseUrl.endsWith("/parse")) {
            return parseUrl.substring(0, parseUrl.length() - "/parse".length()) + "/health";
        }
        return parseUrl + "/health";
    }

    private static String getAttr(String attrs, String name) {
        Matcher m = ATTR_PATTERN.matcher(attrs);
        while (m.find()) {
            if (name.equalsIgnoreCase(m.group(1))) {
                if (m.group(2) != null) {
                    return m.group(2);
                }
                if (m.group(3) != null) {
                    return m.group(3);
                }
                if (m.group(4) != null) {
                    return m.group(4);
                }
            }
        }
        return null;
    }
}
