package com.oneplus.countdownwidget;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 纯 Java 微信公众号 HTML 解析与高保真 Markdown 排版转换器（不依赖 Android SDK，便于单元测试）。
 */
public final class WeChatHtmlToMarkdown {

    public interface ImageResolver {
        /**
         * 将原文图片 URL 解析为最终写入 Markdown 的 URL（如上传 Memos 后返回 /file/resources/...）。
         * 返回 null 或空串时跳过该图片。
         */
        String resolve(String originalUrl);
    }

    public static final class Article {
        public final String title;
        public final String author;
        public final String publishTime;
        public final String bodyHtml;
        public final String sourceUrl;
        public final boolean blockedByCaptcha;
        public final List<String> videoUrls;

        public Article(String title, String author, String publishTime,
                       String bodyHtml, String sourceUrl, boolean blockedByCaptcha) {
            this(title, author, publishTime, bodyHtml, sourceUrl, blockedByCaptcha, new ArrayList<String>());
        }

        public Article(String title, String author, String publishTime,
                       String bodyHtml, String sourceUrl, boolean blockedByCaptcha,
                       List<String> videoUrls) {
            this.title = title;
            this.author = author;
            this.publishTime = publishTime;
            this.bodyHtml = bodyHtml;
            this.sourceUrl = sourceUrl;
            this.blockedByCaptcha = blockedByCaptcha;
            this.videoUrls = videoUrls == null ? new ArrayList<String>() : videoUrls;
        }
    }

    private static final Pattern TAG_PATTERN = Pattern.compile("(?is)<(/?)([a-zA-Z][a-zA-Z0-9\\-]*)([^>]*?)>");
    private static final Pattern ATTR_PATTERN = Pattern.compile(
            "(?is)([a-zA-Z_:][a-zA-Z0-9_.:-]*)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'=<>`]+))");
    private static final Pattern OG_TITLE_PATTERN = Pattern.compile(
            "(?is)<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']*)[\"']");
    private static final Pattern ACTIVITY_NAME_PATTERN = Pattern.compile(
            "(?is)<h1[^>]+id=[\"']activity-name[\"'][^>]*>(.*?)</h1>");
    private static final Pattern JS_NAME_PATTERN = Pattern.compile(
            "(?is)<a[^>]+id=[\"']js_name[\"'][^>]*>(.*?)</a>");
    private static final Pattern OG_AUTHOR_PATTERN = Pattern.compile(
            "(?is)<meta[^>]+property=[\"']og:article:author[\"'][^>]+content=[\"']([^\"']*)[\"']");
    private static final Pattern HTML_TITLE_PATTERN = Pattern.compile("(?is)<title[^>]*>(.*?)</title>");
    private static final Pattern CREATE_TIME_PATTERN = Pattern.compile(
            "(?is)(?:publish_time|create_time)\\s*[:=]\\s*[\"']?(\\d{4}-\\d{2}-\\d{2}(?:\\s+\\d{2}:\\d{2})?)[\"']?");
    private static final Pattern NUM_ENTITY_DEC = Pattern.compile("&#(\\d+);");
    private static final Pattern NUM_ENTITY_HEX = Pattern.compile("&#[xX]([0-9a-fA-F]+);");

    private WeChatHtmlToMarkdown() {
    }

    /**
     * 从网页 HTML 中提取文章标题、公众号名称、发布时间及正文 HTML 容器。
     */
    public static Article extractArticle(String html, String sourceUrl) {
        if (html == null || html.isEmpty()) {
            return new Article("", "", "", "", sourceUrl, false);
        }
        boolean blocked = html.contains("wappoc_appmsgcaptcha")
                || html.contains("环境异常")
                || html.contains("请完成安全验证");

        String title = matchFirst(ACTIVITY_NAME_PATTERN, html);
        if (title.isEmpty()) {
            title = matchFirst(OG_TITLE_PATTERN, html);
        }
        if (title.isEmpty()) {
            title = matchFirst(HTML_TITLE_PATTERN, html);
        }
        title = cleanInlineText(title);

        String author = matchFirst(JS_NAME_PATTERN, html);
        if (author.isEmpty()) {
            author = matchFirst(OG_AUTHOR_PATTERN, html);
        }
        author = cleanInlineText(author);

        String publishTime = matchFirst(CREATE_TIME_PATTERN, html);

        String bodyHtml = extractDivById(html, "js_content");
        if (bodyHtml.isEmpty()) {
            bodyHtml = extractTagInner(html, "article");
        }
        List<String> videoUrls = extractScriptVideoUrls(html);
        return new Article(title, author, publishTime, bodyHtml, sourceUrl, blocked, videoUrls);
    }

    /**
     * 从公众号 HTML 脚本中提取原生 mpvideo / 腾讯视频直链（解码 \/ 与 \x26 等转义并去重）。
     */
    public static List<String> extractScriptVideoUrls(String html) {
        List<String> list = new ArrayList<>();
        if (html == null || html.isEmpty()) {
            return list;
        }
        String unescaped = html
                .replace("\\/", "/")
                .replace("\\x26", "&")
                .replace("\\u0026", "&")
                .replace("\\x3a", ":")
                .replace("\\x3A", ":");
        Matcher m = Pattern.compile(
                "(?i)(https?://(?:mpvideo\\.qpic\\.cn|wxsnsdy\\.tc\\.qq\\.com|v\\.qq\\.com/txp/iframe/player\\.html)[^\"'\\s<>\\\\)]+)")
                .matcher(unescaped);
        while (m.find()) {
            String url = decodeEntities(m.group(1).trim());
            while (url.endsWith(";") || url.endsWith(",") || url.endsWith("\\")) {
                url = url.substring(0, url.length() - 1);
            }
            if (url.startsWith("http://") || url.startsWith("https://")) {
                if ((url.contains("mpvideo.qpic.cn") && url.contains(".mp4"))
                        || url.contains("v.qq.com/txp/iframe/player.html")
                        || url.contains("wxsnsdy.tc.qq.com")) {
                    if (!list.contains(url)) {
                        list.add(url);
                    }
                }
            }
            if (list.size() >= 10) {
                break;
            }
        }
        return list;
    }

    private static String normalizeVideoUrl(String raw) {
        if (raw == null) {
            return "";
        }
        String u = decodeEntities(raw.trim());
        if (u.startsWith("//")) {
            u = "https:" + u;
        }
        if (u.startsWith("http://") || u.startsWith("https://")) {
            return u;
        }
        return "";
    }

    /**
     * 将正文 HTML 高保真转换为 Markdown，尽量保留原文层级、加粗、引用、列表、代码块、表格与图片。
     */
    public static String htmlToMarkdown(String rawHtml, ImageResolver resolver) {
        if (rawHtml == null || rawHtml.trim().isEmpty()) {
            return "";
        }
        // 预先清理注释、script、style、svg、noscript
        String html = rawHtml
                .replaceAll("(?is)<!--.*?-->", "")
                .replaceAll("(?is)<script[^>]*>.*?</script>", "")
                .replaceAll("(?is)<style[^>]*>.*?</style>", "")
                .replaceAll("(?is)<svg[^>]*>.*?</svg>", "")
                .replaceAll("(?is)<noscript[^>]*>.*?</noscript>", "");

        StringBuilder out = new StringBuilder(html.length());
        Deque<String> listStack = new ArrayDeque<>();
        Deque<Integer> olCounterStack = new ArrayDeque<>();
        int blockquoteDepth = 0;
        boolean inPre = false;
        boolean inCode = false;
        boolean inTableCell = false;
        int currentRowCells = 0;
        boolean headerRowPendingSep = false;
        String pendingLinkHref = null;
        int linkTextStart = -1;

        Matcher matcher = TAG_PATTERN.matcher(html);
        int cursor = 0;
        while (matcher.find()) {
            String textChunk = html.substring(cursor, matcher.start());
            if (!textChunk.isEmpty()) {
                appendText(out, textChunk, inPre, blockquoteDepth);
            }
            cursor = matcher.end();

            boolean isClosing = "/".equals(matcher.group(1));
            String tag = matcher.group(2).toLowerCase();
            String attrs = matcher.group(3) == null ? "" : matcher.group(3);
            boolean selfClosing = attrs.trim().endsWith("/") || "br".equals(tag)
                    || "hr".equals(tag) || "img".equals(tag);

            if (!isClosing) {
                if ("h1".equals(tag) || "h2".equals(tag) || "h3".equals(tag)
                        || "h4".equals(tag) || "h5".equals(tag) || "h6".equals(tag)) {
                    int level = tag.charAt(1) - '0';
                    ensureBlankLine(out, blockquoteDepth);
                    for (int i = 0; i < level; i++) {
                        out.append('#');
                    }
                    out.append(' ');
                } else if ("p".equals(tag) || "section".equals(tag) || "div".equals(tag)) {
                    if (!inTableCell) {
                        ensureNewline(out, blockquoteDepth);
                    }
                } else if ("br".equals(tag)) {
                    if (inTableCell) {
                        out.append(' ');
                    } else {
                        out.append('\n');
                        appendBlockquotePrefix(out, blockquoteDepth);
                    }
                } else if ("hr".equals(tag)) {
                    ensureBlankLine(out, blockquoteDepth);
                    out.append("---\n\n");
                } else if ("strong".equals(tag) || "b".equals(tag)) {
                    out.append("**");
                } else if ("em".equals(tag) || "i".equals(tag)) {
                    out.append('*');
                } else if ("del".equals(tag) || "s".equals(tag) || "strike".equals(tag)) {
                    out.append("~~");
                } else if ("blockquote".equals(tag)) {
                    blockquoteDepth++;
                    ensureBlankLine(out, blockquoteDepth - 1);
                    appendBlockquotePrefix(out, blockquoteDepth);
                } else if ("ul".equals(tag)) {
                    listStack.push("ul");
                    ensureNewline(out, blockquoteDepth);
                } else if ("ol".equals(tag)) {
                    listStack.push("ol");
                    olCounterStack.push(1);
                    ensureNewline(out, blockquoteDepth);
                } else if ("li".equals(tag)) {
                    ensureNewline(out, blockquoteDepth);
                    int indent = Math.max(0, listStack.size() - 1);
                    for (int i = 0; i < indent; i++) {
                        out.append("  ");
                    }
                    if (!listStack.isEmpty() && "ol".equals(listStack.peek()) && !olCounterStack.isEmpty()) {
                        int num = olCounterStack.pop();
                        out.append(num).append(". ");
                        olCounterStack.push(num + 1);
                    } else {
                        out.append("- ");
                    }
                } else if ("pre".equals(tag)) {
                    inPre = true;
                    ensureBlankLine(out, blockquoteDepth);
                    out.append("```\n");
                } else if ("code".equals(tag)) {
                    if (!inPre) {
                        inCode = true;
                        out.append('`');
                    }
                } else if ("a".equals(tag)) {
                    String href = getAttr(attrs, "href");
                    if (href == null || href.isEmpty()) {
                        href = getAttr(attrs, "data-href");
                    }
                    href = decodeEntities(href == null ? "" : href.trim());
                    if (href.startsWith("http://") || href.startsWith("https://")) {
                        pendingLinkHref = href;
                        linkTextStart = out.length();
                        out.append('[');
                    }
                } else if ("img".equals(tag)) {
                    String imgUrl = getAttr(attrs, "data-src");
                    if (imgUrl == null || imgUrl.trim().isEmpty()) {
                        imgUrl = getAttr(attrs, "src");
                    }
                    imgUrl = decodeEntities(imgUrl == null ? "" : imgUrl.trim());
                    if (imgUrl.startsWith("//")) {
                        imgUrl = "https:" + imgUrl;
                    }
                    if (imgUrl.startsWith("http://") || imgUrl.startsWith("https://")) {
                        String finalUrl = resolver != null ? resolver.resolve(imgUrl) : imgUrl;
                        if (finalUrl != null && !finalUrl.trim().isEmpty()) {
                            String alt = decodeEntities(getAttr(attrs, "alt") == null ? "" : getAttr(attrs, "alt").trim());
                            if (!inTableCell) {
                                ensureBlankLine(out, blockquoteDepth);
                            }
                            out.append("![").append(alt).append("](").append(finalUrl.trim()).append(')');
                            if (!inTableCell) {
                                out.append("\n\n");
                            }
                        }
                    }
                } else if ("video".equals(tag) || "source".equals(tag)) {
                    String vidUrl = getAttr(attrs, "data-src");
                    if (vidUrl == null || vidUrl.trim().isEmpty()) {
                        vidUrl = getAttr(attrs, "src");
                    }
                    vidUrl = normalizeVideoUrl(vidUrl);
                    if (!vidUrl.isEmpty()) {
                        ensureBlankLine(out, blockquoteDepth);
                        out.append("[🎬 观看视频](").append(vidUrl).append(")\n\n");
                    }
                } else if ("iframe".equals(tag)) {
                    String frameUrl = getAttr(attrs, "data-src");
                    if (frameUrl == null || frameUrl.trim().isEmpty()) {
                        frameUrl = getAttr(attrs, "src");
                    }
                    frameUrl = normalizeVideoUrl(frameUrl);
                    if (!frameUrl.isEmpty()) {
                        ensureBlankLine(out, blockquoteDepth);
                        String label = frameUrl.contains("v.qq.com") ? "🎬 观看腾讯视频" : "🎬 观看内嵌视频";
                        out.append('[').append(label).append("](").append(frameUrl).append(")\n\n");
                    }
                } else if ("mp-common-videosnap".equals(tag)) {
                    String desc = decodeEntities(getAttr(attrs, "data-desc") == null ? "" : getAttr(attrs, "data-desc").trim());
                    String snapUrl = normalizeVideoUrl(getAttr(attrs, "data-url"));
                    ensureBlankLine(out, blockquoteDepth);
                    if (!snapUrl.isEmpty()) {
                        String title = desc.isEmpty() ? "观看内嵌视频号" : desc;
                        out.append("[🎬 视频号：").append(title).append("](").append(snapUrl).append(")\n\n");
                    } else {
                        out.append("> 🎬 视频号");
                        if (!desc.isEmpty()) {
                            out.append("：").append(desc);
                        }
                        out.append("（需在微信原文中观看）\n\n");
                    }
                } else if ("table".equals(tag)) {
                    ensureBlankLine(out, blockquoteDepth);
                } else if ("tr".equals(tag)) {
                    currentRowCells = 0;
                    headerRowPendingSep = false;
                    ensureNewline(out, blockquoteDepth);
                } else if ("th".equals(tag) || "td".equals(tag)) {
                    inTableCell = true;
                    currentRowCells++;
                    if ("th".equals(tag)) {
                        headerRowPendingSep = true;
                    }
                    out.append("| ");
                }

                if (selfClosing && "img".equals(tag)) {
                    // img 已处理
                }
            } else {
                if ("h1".equals(tag) || "h2".equals(tag) || "h3".equals(tag)
                        || "h4".equals(tag) || "h5".equals(tag) || "h6".equals(tag)) {
                    out.append("\n\n");
                } else if ("p".equals(tag) || "section".equals(tag) || "div".equals(tag)) {
                    if (!inTableCell) {
                        ensureBlankLine(out, blockquoteDepth);
                    }
                } else if ("strong".equals(tag) || "b".equals(tag)) {
                    out.append("**");
                } else if ("em".equals(tag) || "i".equals(tag)) {
                    out.append('*');
                } else if ("del".equals(tag) || "s".equals(tag) || "strike".equals(tag)) {
                    out.append("~~");
                } else if ("blockquote".equals(tag)) {
                    blockquoteDepth = Math.max(0, blockquoteDepth - 1);
                    out.append("\n\n");
                } else if ("ul".equals(tag)) {
                    if (!listStack.isEmpty()) {
                        listStack.pop();
                    }
                    ensureBlankLine(out, blockquoteDepth);
                } else if ("ol".equals(tag)) {
                    if (!listStack.isEmpty()) {
                        listStack.pop();
                    }
                    if (!olCounterStack.isEmpty()) {
                        olCounterStack.pop();
                    }
                    ensureBlankLine(out, blockquoteDepth);
                } else if ("li".equals(tag)) {
                    ensureNewline(out, blockquoteDepth);
                } else if ("pre".equals(tag)) {
                    inPre = false;
                    if (out.length() > 0 && out.charAt(out.length() - 1) != '\n') {
                        out.append('\n');
                    }
                    out.append("```\n\n");
                } else if ("code".equals(tag)) {
                    if (inCode && !inPre) {
                        inCode = false;
                        out.append('`');
                    }
                } else if ("a".equals(tag)) {
                    if (pendingLinkHref != null && linkTextStart >= 0 && linkTextStart < out.length()) {
                        String inner = out.substring(linkTextStart + 1).trim();
                        if (inner.isEmpty()) {
                            out.setLength(linkTextStart);
                        } else {
                            out.append("](").append(pendingLinkHref).append(')');
                        }
                    }
                    pendingLinkHref = null;
                    linkTextStart = -1;
                } else if ("th".equals(tag) || "td".equals(tag)) {
                    inTableCell = false;
                    out.append(' ');
                } else if ("tr".equals(tag)) {
                    if (currentRowCells > 0) {
                        out.append("|\n");
                        if (headerRowPendingSep) {
                            for (int i = 0; i < currentRowCells; i++) {
                                out.append("| --- ");
                            }
                            out.append("|\n");
                            headerRowPendingSep = false;
                        }
                    }
                } else if ("table".equals(tag)) {
                    ensureBlankLine(out, blockquoteDepth);
                }
            }
        }

        if (cursor < html.length()) {
            appendText(out, html.substring(cursor), inPre, blockquoteDepth);
        }

        return normalizeMarkdown(out.toString());
    }

    /**
     * 组装发送到自建 Memos 的完整 Markdown 文档（含标题、公众号来源、原文链接、正文与标签）。
     */
    public static String composeMemoMarkdown(String title, String author, String publishTime,
                                             String sourceUrl, String bodyMarkdown, String tags) {
        StringBuilder sb = new StringBuilder();
        if (title != null && !title.trim().isEmpty()) {
            sb.append("# ").append(title.trim()).append("\n\n");
        }
        List<String> meta = new ArrayList<>();
        if (author != null && !author.trim().isEmpty()) {
            meta.add("来源：" + author.trim());
        }
        if (publishTime != null && !publishTime.trim().isEmpty()) {
            meta.add("时间：" + publishTime.trim());
        }
        if (!meta.isEmpty()) {
            sb.append("> ").append(String.join(" · ", meta)).append("\n");
        }
        if (sourceUrl != null && !sourceUrl.trim().isEmpty()) {
            sb.append("> 原文：").append(sourceUrl.trim()).append("\n");
        }
        if (!meta.isEmpty() || (sourceUrl != null && !sourceUrl.trim().isEmpty())) {
            sb.append("\n---\n\n");
        }
        if (bodyMarkdown != null && !bodyMarkdown.trim().isEmpty()) {
            sb.append(bodyMarkdown.trim()).append("\n\n");
        }
        if (tags != null && !tags.trim().isEmpty()) {
            sb.append(tags.trim());
        }
        return sb.toString().trim();
    }

    private static void appendText(StringBuilder out, String raw, boolean inPre, int blockquoteDepth) {
        String decoded = decodeEntities(raw);
        if (inPre) {
            out.append(decoded);
            return;
        }
        String collapsed = decoded.replace('\r', ' ').replace('\n', ' ').replaceAll("\\s{2,}", " ");
        if (collapsed.trim().isEmpty()) {
            return;
        }
        if (out.length() > 0 && out.charAt(out.length() - 1) == '\n' && blockquoteDepth > 0) {
            appendBlockquotePrefix(out, blockquoteDepth);
        }
        out.append(collapsed);
    }

    private static void ensureNewline(StringBuilder out, int blockquoteDepth) {
        if (out.length() == 0) {
            return;
        }
        if (out.charAt(out.length() - 1) != '\n') {
            out.append('\n');
            appendBlockquotePrefix(out, blockquoteDepth);
        }
    }

    private static void ensureBlankLine(StringBuilder out, int blockquoteDepth) {
        if (out.length() == 0) {
            return;
        }
        int len = out.length();
        if (len >= 2 && out.charAt(len - 1) == '\n' && out.charAt(len - 2) == '\n') {
            return;
        }
        if (out.charAt(len - 1) == '\n') {
            out.append('\n');
        } else {
            out.append("\n\n");
        }
        if (blockquoteDepth > 0) {
            appendBlockquotePrefix(out, blockquoteDepth);
        }
    }

    private static void appendBlockquotePrefix(StringBuilder out, int depth) {
        for (int i = 0; i < depth; i++) {
            out.append("> ");
        }
    }

    private static String normalizeMarkdown(String md) {
        String[] lines = md.split("\n", -1);
        StringBuilder sb = new StringBuilder(md.length());
        int blankCount = 0;
        for (String line : lines) {
            String trimmedRight = line.replaceAll("\\s+$", "");
            // 清理空的加粗/斜体残留
            trimmedRight = trimmedRight.replace("****", "").replace("~~~~", "");
            if (trimmedRight.trim().isEmpty() || trimmedRight.trim().equals(">")) {
                blankCount++;
                if (blankCount <= 1 && sb.length() > 0) {
                    sb.append('\n');
                }
            } else {
                blankCount = 0;
                sb.append(trimmedRight).append('\n');
            }
        }
        return sb.toString().trim();
    }

    private static String extractDivById(String html, String id) {
        Pattern startPattern = Pattern.compile("(?is)<div[^>]+id=[\"']" + Pattern.quote(id) + "[\"'][^>]*>");
        Matcher m = startPattern.matcher(html);
        if (!m.find()) {
            return "";
        }
        int contentStart = m.end();
        int depth = 1;
        Pattern divTag = Pattern.compile("(?is)<(/?)div\\b[^>]*>");
        Matcher inner = divTag.matcher(html);
        inner.region(contentStart, html.length());
        while (inner.find()) {
            if ("/".equals(inner.group(1))) {
                depth--;
                if (depth == 0) {
                    return html.substring(contentStart, inner.start());
                }
            } else if (!inner.group(0).trim().endsWith("/>")) {
                depth++;
            }
        }
        return html.substring(contentStart);
    }

    private static String extractTagInner(String html, String tagName) {
        Pattern p = Pattern.compile("(?is)<" + tagName + "\\b[^>]*>(.*?)</" + tagName + ">");
        Matcher m = p.matcher(html);
        return m.find() ? m.group(1) : "";
    }

    private static String matchFirst(Pattern pattern, String input) {
        Matcher m = pattern.matcher(input);
        return m.find() && m.group(1) != null ? m.group(1).trim() : "";
    }

    private static String cleanInlineText(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        return decodeEntities(raw.replaceAll("(?is)<[^>]+>", "")).replaceAll("\\s+", " ").trim();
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

    public static String decodeEntities(String input) {
        if (input == null || input.isEmpty() || !input.contains("&")) {
            return input == null ? "" : input;
        }
        String s = input
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&mdash;", "—")
                .replace("&ndash;", "–")
                .replace("&hellip;", "…")
                .replace("&ldquo;", "“")
                .replace("&rdquo;", "”")
                .replace("&lsquo;", "‘")
                .replace("&rsquo;", "’");

        Matcher dec = NUM_ENTITY_DEC.matcher(s);
        StringBuffer sb1 = new StringBuffer();
        while (dec.find()) {
            try {
                int code = Integer.parseInt(dec.group(1));
                dec.appendReplacement(sb1, Matcher.quoteReplacement(new String(Character.toChars(code))));
            } catch (Exception e) {
                dec.appendReplacement(sb1, Matcher.quoteReplacement(dec.group(0)));
            }
        }
        dec.appendTail(sb1);

        Matcher hex = NUM_ENTITY_HEX.matcher(sb1.toString());
        StringBuffer sb2 = new StringBuffer();
        while (hex.find()) {
            try {
                int code = Integer.parseInt(hex.group(1), 16);
                hex.appendReplacement(sb2, Matcher.quoteReplacement(new String(Character.toChars(code))));
            } catch (Exception e) {
                hex.appendReplacement(sb2, Matcher.quoteReplacement(hex.group(0)));
            }
        }
        hex.appendTail(sb2);
        return sb2.toString();
    }

    /**
     * 按 UTF-8 字节上限将长 Markdown 安全切分为多段（优先段落边界，其次行边界，最后字符边界），
     * 最多返回 10 段，用于兼容 Memos 默认 8KB 单条长度配额。
     */
    public static List<String> splitMarkdownByUtf8Bytes(String markdown, int maxBytes) {
        List<String> rawParts = new ArrayList<>();
        if (markdown == null || markdown.isEmpty()) {
            return rawParts;
        }
        int safeLimit = Math.max(512, maxBytes - 80); // 预留尾部序号标注字节
        if (markdown.getBytes(StandardCharsets.UTF_8).length <= maxBytes) {
            rawParts.add(markdown);
            return rawParts;
        }

        String[] paragraphs = markdown.split("\n\n");
        StringBuilder current = new StringBuilder();
        for (String para : paragraphs) {
            String candidate = current.length() == 0 ? para : (current + "\n\n" + para);
            if (candidate.getBytes(StandardCharsets.UTF_8).length <= safeLimit) {
                current.setLength(0);
                current.append(candidate);
                continue;
            }
            if (current.length() > 0) {
                rawParts.add(current.toString().trim());
                current.setLength(0);
            }
            if (para.getBytes(StandardCharsets.UTF_8).length <= safeLimit) {
                current.append(para);
            } else {
                // 单段超限：按单行切分
                String[] lines = para.split("\n");
                for (String line : lines) {
                    String lineCand = current.length() == 0 ? line : (current + "\n" + line);
                    if (lineCand.getBytes(StandardCharsets.UTF_8).length <= safeLimit) {
                        current.setLength(0);
                        current.append(lineCand);
                    } else {
                        if (current.length() > 0) {
                            rawParts.add(current.toString().trim());
                            current.setLength(0);
                        }
                        if (line.getBytes(StandardCharsets.UTF_8).length <= safeLimit) {
                            current.append(line);
                        } else {
                            // 单行仍超限：按 UTF-8 字符安全累加切分
                            StringBuilder charBuf = new StringBuilder();
                            int bytesAcc = 0;
                            for (int i = 0; i < line.length(); i++) {
                                char c = line.charAt(i);
                                int charBytes = String.valueOf(c).getBytes(StandardCharsets.UTF_8).length;
                                if (bytesAcc + charBytes > safeLimit && charBuf.length() > 0) {
                                    rawParts.add(charBuf.toString().trim());
                                    charBuf.setLength(0);
                                    bytesAcc = 0;
                                }
                                charBuf.append(c);
                                bytesAcc += charBytes;
                            }
                            if (charBuf.length() > 0) {
                                current.append(charBuf);
                            }
                        }
                    }
                }
            }
        }
        if (current.length() > 0) {
            rawParts.add(current.toString().trim());
        }

        // 上限 10 段，多余部分合并截断到第 10 段或直接限制 10 段
        if (rawParts.size() > 10) {
            rawParts = new ArrayList<>(rawParts.subList(0, 10));
        }
        if (rawParts.size() <= 1) {
            return rawParts;
        }

        List<String> labeled = new ArrayList<>(rawParts.size());
        int total = rawParts.size();
        for (int i = 0; i < total; i++) {
            String part = rawParts.get(i);
            String marker = (i == 0)
                    ? ("\n\n> （第 1/" + total + " 段）")
                    : ("（续 " + (i + 1) + "/" + total + "）\n\n");
            String finalPart = (i == 0) ? (part + marker) : (marker + part);
            // 兜底确保加上序号后仍不超 maxBytes
            while (finalPart.getBytes(StandardCharsets.UTF_8).length > maxBytes && part.length() > 10) {
                part = part.substring(0, part.length() - 20);
                finalPart = (i == 0) ? (part + marker) : (marker + part);
            }
            labeled.add(finalPart);
        }
        return labeled;
    }
}
