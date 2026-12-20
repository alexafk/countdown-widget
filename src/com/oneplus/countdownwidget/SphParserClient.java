package com.oneplus.countdownwidget;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * 视频号解析客户端：
 * 1) 若配置了自建解析 Webhook (sphParserUrl)，优先 POST {"url": sphUrl} 获取无水印视频直链、封面与文案；
 * 2) 未配置或调用失败时，自动降级抓取 weixin.qq.com/sph/... 公开预览页元数据。
 */
public final class SphParserClient {

    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 90_000;

    private SphParserClient() {
    }

    public static SphMetaParser.Meta resolve(MemosConfig config, String sphUrl) {
        String webhookError = "";
        if (config != null && config.hasSphParser()) {
            try {
                SphMetaParser.Meta m = callWebhook(config.sphParserUrl, config.sphParserToken, sphUrl);
                if (!m.videoUrl.isEmpty() || !m.title.isEmpty() || !m.coverUrl.isEmpty() || !m.description.isEmpty()) {
                    return m;
                }
                webhookError = "解析服务未返回有效数据";
            } catch (Exception e) {
                webhookError = e.getMessage() == null ? "调用失败" : e.getMessage();
            }
        }

        // 降级抓取公开预览页元数据
        try {
            String html = WeChatArticleFetcher.fetchHtml(sphUrl);
            SphMetaParser.Meta preview = SphMetaParser.parsePublicPreviewHtml(html);
            if (!webhookError.isEmpty()) {
                return new SphMetaParser.Meta(
                        preview.title,
                        preview.author,
                        preview.description,
                        preview.coverUrl,
                        "",
                        "视频号解析服务调用失败（" + webhookError + "），已降级抓取公开预览信息。"
                );
            }
            return preview;
        } catch (Exception e) {
            String note = webhookError.isEmpty()
                    ? ("抓取视频号公开页失败（" + e.getMessage() + "），已保存原始链接。")
                    : ("视频号解析服务失败（" + webhookError + "），公开页抓取失败，已保存原始链接。");
            return new SphMetaParser.Meta("", "", "", "", "", note);
        }
    }

    public static SphMetaParser.Meta callWebhook(String parserUrl, String token, String sphUrl) throws Exception {
        String endpoint = SphMetaParser.normalizeParseEndpoint(parserUrl);
        if (endpoint.isEmpty()) {
            throw new Exception("未配置视频号解析服务地址");
        }
        JSONObject reqBody = new JSONObject();
        reqBody.put("url", sphUrl);
        byte[] payload = reqBody.toString().getBytes(StandardCharsets.UTF_8);

        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
        conn.setReadTimeout(READ_TIMEOUT_MS);
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setRequestProperty("Accept", "application/json");
        if (token != null && !token.trim().isEmpty()) {
            conn.setRequestProperty("Authorization", "Bearer " + token.trim());
        }

        try {
            try (OutputStream os = conn.getOutputStream()) {
                os.write(payload);
                os.flush();
            }
            int code = conn.getResponseCode();
            String respBody = readBody(code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream());
            if (code == 401 || code == 403) {
                throw new Exception("解析服务 Token 无效 (HTTP " + code + ")");
            }
            if (code < 200 || code >= 300) {
                throw new Exception("HTTP " + code);
            }
            return parseWebhookJson(respBody);
        } finally {
            conn.disconnect();
        }
    }

    public static SphMetaParser.Meta parseWebhookJson(String jsonStr) throws Exception {
        JSONObject root = new JSONObject(jsonStr);
        JSONObject data = root.optJSONObject("data");
        JSONObject obj = data != null ? data : root;

        String title = firstNonEmpty(obj, "title");
        String author = firstNonEmpty(obj, "author", "nickname", "uploader");
        String desc = firstNonEmpty(obj, "description", "desc", "content");
        String cover = SphMetaParser.normalizeMediaUrl(
                firstNonEmpty(obj, "coverUrl", "cover_url", "cover", "thumb"));
        String video = SphMetaParser.normalizeMediaUrl(
                firstNonEmpty(obj, "videoUrl", "video_url", "download_url", "play_url"));
        String note = firstNonEmpty(obj, "note", "sourceNote");

        return new SphMetaParser.Meta(title, author, desc, cover, video, note);
    }

    public static String testParserConnection(MemosConfig config) throws Exception {
        if (config == null || !config.hasSphParser()) {
            throw new Exception("未配置视频号解析服务地址");
        }
        String healthUrl = SphMetaParser.buildHealthEndpoint(config.sphParserUrl);
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(healthUrl).openConnection();
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(10_000);
            conn.setRequestMethod("GET");
            if (!config.sphParserToken.isEmpty()) {
                conn.setRequestProperty("Authorization", "Bearer " + config.sphParserToken);
            }
            int code = conn.getResponseCode();
            String respBody = readBody(code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream());
            if (code == 401 || code == 403) {
                throw new Exception("解析服务 Token 无效 (HTTP " + code + ")");
            }
            if (code < 200 || code >= 300) {
                throw new Exception(healthUrl + " 返回 HTTP " + code);
            }
            try {
                JSONObject obj = new JSONObject(respBody);
                if (!"ok".equalsIgnoreCase(obj.optString("status", ""))) {
                    throw new Exception("status 非 ok");
                }
                boolean cookieOk = obj.optBoolean("cookieConfigured", false);
                if (cookieOk) {
                    return "视频号解析服务正常（已配置元宝 Cookie，可解析无水印 MP4）";
                }
                return "视频号解析服务已连通，但服务端未配置元宝 Cookie（仅返回封面与文案）";
            } catch (Exception jsonErr) {
                throw new Exception("目标地址不是视频号解析服务（请确认端口为 8787，如 http://43.143.1.177:8787/parse）");
            }
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String firstNonEmpty(JSONObject obj, String... keys) {
        for (String k : keys) {
            String v = obj.optString(k, "").trim();
            if (!v.isEmpty() && !"null".equalsIgnoreCase(v)) {
                return v;
            }
        }
        return "";
    }

    private static String readBody(InputStream is) {
        if (is == null) {
            return "";
        }
        try (InputStream in = is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }
}
