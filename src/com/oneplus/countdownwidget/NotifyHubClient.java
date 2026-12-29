package com.oneplus.countdownwidget;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 斯巴达 NotifyHub 极简 HTTP 客户端：仅负责将分享链接转发到 /hook/{slug} 并验证连通性，
 * 公众号正文抓取、图片转存与视频号无水印解析全部交由服务端 NotifyHub 完成。
 */
public final class NotifyHubClient {

    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 15_000;

    public static final class SendResult {
        public final String messageId;
        public final int queuedActions;
        public final String summary;

        public SendResult(String messageId, int queuedActions, String summary) {
            this.messageId = messageId == null ? "" : messageId;
            this.queuedActions = queuedActions;
            this.summary = summary == null ? "" : summary;
        }
    }

    private static final class HttpResponse {
        final int code;
        final String body;

        HttpResponse(int code, String body) {
            this.code = code;
            this.body = body == null ? "" : body;
        }
    }

    private NotifyHubClient() {
    }

    /**
     * 将单条分享链接或文本转发到 NotifyHub Hook 接口。
     */
    public static SendResult sendItem(NotifyHubConfig cfg, SharedItem item) throws Exception {
        if (cfg == null || !cfg.isConfigured()) {
            throw new IllegalStateException("请先配置 NotifyHub Hook 推送地址");
        }
        if (item == null) {
            throw new IllegalArgumentException("转发内容为空");
        }

        String title = item.title == null ? "" : item.title.trim();
        if (title.isEmpty()) {
            title = SharedItemParser.getTypeLabel(item.type);
        }

        String content;
        if (item.hasUrl()) {
            content = title.isEmpty() ? item.url : (title + "\n" + item.url);
        } else {
            content = item.text == null ? title : item.text;
        }

        JSONArray tagsArr = new JSONArray();
        List<String> parsedTags = NotifyHubConfig.parseTags(cfg.tags);
        for (String t : parsedTags) {
            tagsArr.put(t);
        }
        String typeTag = resolveTypeTag(item.type);
        if (!typeTag.isEmpty() && !parsedTags.contains(typeTag)) {
            tagsArr.put(typeTag);
        }

        JSONObject extra = new JSONObject();
        extra.put("type", item.type == null ? "" : item.type);
        extra.put("fromApp", "countdown-widget");
        if (item.hasUrl()) {
            extra.put("url", item.url);
            JSONArray urlsArr = new JSONArray();
            urlsArr.put(item.url);
            extra.put("urls", urlsArr);
        }
        if (item.text != null && !item.text.trim().isEmpty()) {
            extra.put("rawText", item.text);
        }

        JSONObject payload = new JSONObject();
        payload.put("title", title);
        payload.put("content", content);
        payload.put("level", "info");
        payload.put("tags", tagsArr);
        payload.put("extra", extra);

        HttpResponse resp = requestJson("POST", cfg.hookUrl, cfg.token, payload.toString());
        if (resp.code == 401 || resp.code == 403) {
            throw new RuntimeException("Token 校验失败 (HTTP " + resp.code + ")，请检查 NotifyHub 接口 Token");
        }
        if (resp.code == 404) {
            throw new RuntimeException("Hook 地址不存在 (HTTP 404)，请确认路径为 /hook/wechat");
        }
        if (resp.code < 200 || resp.code >= 300) {
            throw new RuntimeException("转发失败 (HTTP " + resp.code + ")：" + extractError(resp.body));
        }

        String msgId = "";
        int queued = 0;
        try {
            JSONObject obj = new JSONObject(resp.body);
            JSONObject msgObj = obj.optJSONObject("message");
            if (msgObj != null) {
                msgId = msgObj.optString("id", "");
            }
            if (msgId.isEmpty()) {
                msgId = obj.optString("id", "");
            }
            queued = obj.optInt("queuedActions", 0);
        } catch (Exception ignored) {
        }

        String summary = queued > 0
                ? ("已转发至 NotifyHub，服务端已触发 " + queued + " 个采集/推送动作")
                : "已转发至 NotifyHub（未命中启用规则，请检查规则引擎配置）";
        return new SendResult(msgId, queued, summary);
    }

    /**
     * 测试 NotifyHub 服务健康状态与 Hook 推送鉴权（测试消息不含链接，服务端不会写入垃圾 Memo）。
     */
    public static String testConnection(NotifyHubConfig cfg) throws Exception {
        if (cfg == null || !cfg.isConfigured()) {
            throw new IllegalStateException("请先填写 NotifyHub Hook 推送地址");
        }

        String healthUrl = NotifyHubConfig.buildHealthUrl(cfg.hookUrl);
        if (!healthUrl.isEmpty()) {
            HttpResponse healthResp = requestJson("GET", healthUrl, "", null);
            if (healthResp.code < 200 || healthResp.code >= 300) {
                throw new RuntimeException("健康检查失败 (HTTP " + healthResp.code + ")：" + healthUrl);
            }
        }

        JSONObject extra = new JSONObject();
        extra.put("fromApp", "countdown-widget");
        extra.put("test", true);

        JSONObject payload = new JSONObject();
        payload.put("title", "1倒计时连通测试");
        payload.put("content", "NotifyHub 连接与鉴权校验正常（不含链接，不会写入 Memos）");
        payload.put("level", "debug");
        payload.put("tags", new JSONArray().put("test"));
        payload.put("extra", extra);

        HttpResponse resp = requestJson("POST", cfg.hookUrl, cfg.token, payload.toString());
        if (resp.code == 401 || resp.code == 403) {
            throw new RuntimeException("Token 校验失败 (HTTP " + resp.code + ")，请从 NotifyHub 控制台复制接口 Token");
        }
        if (resp.code == 404) {
            throw new RuntimeException("未找到 Hook 接口 (HTTP 404)，请确认地址为 /hook/wechat");
        }
        if (resp.code < 200 || resp.code >= 300) {
            throw new RuntimeException("Hook 校验失败 (HTTP " + resp.code + ")：" + extractError(resp.body));
        }

        int matchedCount = 0;
        int queued = 0;
        try {
            JSONObject obj = new JSONObject(resp.body);
            JSONArray matched = obj.optJSONArray("matchedRules");
            if (matched != null) {
                matchedCount = matched.length();
            }
            queued = obj.optInt("queuedActions", 0);
        } catch (Exception ignored) {
        }
        return "连接与鉴权成功（命中规则 " + matchedCount + " 条，入队动作 " + queued + " 个；无链接测试消息不会产生 Memo）";
    }

    private static String resolveTypeTag(String type) {
        if (SharedItemParser.TYPE_WECHAT_ARTICLE.equals(type)) {
            return "公众号";
        }
        if (SharedItemParser.TYPE_WECHAT_VIDEO.equals(type)) {
            return "视频号";
        }
        if (SharedItemParser.TYPE_LINK.equals(type)) {
            return "网页";
        }
        return "";
    }

    private static String extractError(String rawBody) {
        if (rawBody == null || rawBody.trim().isEmpty()) {
            return "空响应";
        }
        try {
            JSONObject obj = new JSONObject(rawBody);
            String err = obj.optString("error", "");
            if (!err.isEmpty()) {
                return err;
            }
        } catch (Exception ignored) {
        }
        String clean = rawBody.trim().replaceAll("\\s+", " ");
        return clean.length() > 120 ? clean.substring(0, 120) : clean;
    }

    private static HttpResponse requestJson(String method, String urlStr, String bearerToken, String jsonBody) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
        conn.setReadTimeout(READ_TIMEOUT_MS);
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("User-Agent", "CountdownWidget-NotifyHub/1.0");
        if (bearerToken != null && !bearerToken.trim().isEmpty()) {
            conn.setRequestProperty("Authorization", "Bearer " + bearerToken.trim());
        }
        if (jsonBody != null) {
            byte[] data = jsonBody.getBytes(StandardCharsets.UTF_8);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setFixedLengthStreamingMode(data.length);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(data);
            }
        }
        try {
            int code = conn.getResponseCode();
            InputStream is = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
            String body = readAll(is);
            return new HttpResponse(code, body);
        } finally {
            conn.disconnect();
        }
    }

    private static String readAll(InputStream is) {
        if (is == null) {
            return "";
        }
        try (InputStream in = is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                bos.write(buf, 0, n);
                if (bos.size() > 64 * 1024) {
                    break;
                }
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }
}
