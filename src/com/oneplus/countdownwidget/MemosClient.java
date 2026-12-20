package com.oneplus.countdownwidget;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/**
 * 自建 Memos API 客户端（零第三方依赖）。
 * 自动兼容：
 * - Memos 26.10+ 新路径（/api/auth/me、/api/memos、/api/attachments）
 * - Memos v0.22~v0.25（/api/v1/memos、/api/v1/attachments、/api/v1/resources）
 * - Memos v0.21 旧版（/api/v1/memo、/api/v1/resource/blob）
 * 内置 HTTP 429 限流识别与退避重试，避免回退探测放大请求量。
 */
public final class MemosClient {

    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 20_000;

    public static final class ResourceRef {
        public final String name;        // e.g. "attachments/xxx" or "resources/xxx"
        public final String markdownUrl; // 写入 Markdown 的图片 URL
        public final long id;            // v0.21 resourceId
        public final boolean isAttachment;

        public ResourceRef(String name, String markdownUrl, long id) {
            this(name, markdownUrl, id, false);
        }

        public ResourceRef(String name, String markdownUrl, long id, boolean isAttachment) {
            this.name = name;
            this.markdownUrl = markdownUrl;
            this.id = id;
            this.isAttachment = isAttachment;
        }
    }

    public static final class UploadResult {
        public final ResourceRef ref;
        public final boolean rateLimited;
        public final int httpCode;

        public UploadResult(ResourceRef ref, boolean rateLimited, int httpCode) {
            this.ref = ref;
            this.rateLimited = rateLimited;
            this.httpCode = httpCode;
        }
    }

    public static final class CreateResult {
        public final boolean success;
        public final String memoName;
        public final String message;

        public CreateResult(boolean success, String memoName, String message) {
            this.success = success;
            this.memoName = memoName;
            this.message = message;
        }
    }

    private MemosClient() {
    }

    /**
     * 测试自建 Memos 服务器连通性与 Token 有效性。
     */
    public static String testConnection(MemosConfig config) throws Exception {
        if (!config.isConfigured()) {
            throw new Exception("请先填写服务器地址和 Access Token");
        }
        String[] endpoints;
        if (MemosConfig.API_V1.equals(config.apiMode)) {
            endpoints = new String[] {
                    "/api/v1/user/me",
                    "/api/v1/status"
            };
        } else {
            endpoints = new String[] {
                    "/api/auth/me",
                    "/api/memos?pageSize=1",
                    "/api/v1/auth/status",
                    "/api/v1/memos?pageSize=1",
                    "/api/v1/user/me",
                    "/api/v1/status"
            };
        }

        Exception lastErr = null;
        for (String ep : endpoints) {
            HttpResp resp;
            try {
                resp = sendRequest("GET", config.serverUrl + ep, config.accessToken, null, null);
            } catch (Exception e) {
                lastErr = e;
                continue;
            }
            if (resp.code >= 200 && resp.code < 300) {
                String apiHint;
                if (ep.startsWith("/api/auth") || ep.startsWith("/api/memos")) {
                    apiHint = "新版 /api/ 接口正常";
                } else if (ep.contains("auth/status") || ep.startsWith("/api/v1/memos")) {
                    apiHint = "v0.22+ /api/v1/ 接口正常";
                } else {
                    apiHint = "接口连接正常";
                }
                return apiHint + " (HTTP " + resp.code + ")";
            }
            if (resp.code == 401 || resp.code == 403) {
                throw new Exception("Token 无效或无权限 (HTTP " + resp.code + ")");
            }
            lastErr = new Exception(ep + " 返回 HTTP " + resp.code);
        }
        throw lastErr != null ? lastErr : new Exception("无法连接 Memos 服务器");
    }

    /**
     * 兼容旧签名的上传方法。
     */
    public static ResourceRef uploadResource(MemosConfig config, byte[] data,
                                             String filename, String mimeType) {
        return uploadResourceDetailed(config, data, filename, mimeType).ref;
    }

    /**
     * 上传图片资源到 Memos 服务器（含 HTTP 429 识别与防放大保护，仅在 404/405/410 时回退旧版端点）。
     */
    public static UploadResult uploadResourceDetailed(MemosConfig config, byte[] data,
                                                      String filename, String mimeType) {
        if (MemosConfig.API_V1.equals(config.apiMode)) {
            return uploadResourceV1(config, data, filename, mimeType);
        }
        // 1) Memos 26.10+ (/api/attachments)
        UploadResult r = uploadResourceJsonWithCode(config, "/api/attachments", data, filename, mimeType, true);
        if (r.ref != null || !isVersionFallbackCode(r.httpCode)) {
            return r;
        }
        // 2) Memos v0.25 (/api/v1/attachments)
        r = uploadResourceJsonWithCode(config, "/api/v1/attachments", data, filename, mimeType, true);
        if (r.ref != null || !isVersionFallbackCode(r.httpCode)) {
            return r;
        }
        // 3) Memos v0.22~v0.24 (/api/v1/resources)
        r = uploadResourceJsonWithCode(config, "/api/v1/resources", data, filename, mimeType, false);
        if (r.ref != null || !isVersionFallbackCode(r.httpCode)) {
            return r;
        }
        if (MemosConfig.API_AUTO.equals(config.apiMode)) {
            return uploadResourceV1(config, data, filename, mimeType);
        }
        return r;
    }

    private static UploadResult uploadResourceJsonWithCode(MemosConfig config, String path, byte[] data,
                                                           String filename, String mimeType, boolean isAttachment) {
        try {
            JSONObject body = new JSONObject();
            body.put("filename", filename);
            body.put("type", mimeType);
            body.put("content", Base64.encodeToString(data, Base64.NO_WRAP));
            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);

            HttpResp resp = sendRequest("POST", config.serverUrl + path,
                    config.accessToken, "application/json; charset=UTF-8", payload);
            if (resp.code == 429) {
                long waitMs = resp.retryAfterSeconds > 0 ? resp.retryAfterSeconds * 1000L : 2500L;
                sleepQuietly(waitMs);
                resp = sendRequest("POST", config.serverUrl + path,
                        config.accessToken, "application/json; charset=UTF-8", payload);
                if (resp.code == 429) {
                    return new UploadResult(null, true, 429);
                }
            }
            if (resp.code < 200 || resp.code >= 300) {
                return new UploadResult(null, resp.code == 429, resp.code);
            }
            JSONObject json = new JSONObject(resp.body);
            String name = json.optString("name", "");
            String respFilename = json.optString("filename", filename);
            // 使用相对路径（如 /file/attachments/...），兼容 Memos 26.10+ 未配置 instanceUrl 的校验，
            // 且后续变更域名或局域网 IP 时图片链接依然有效
            String url = !name.isEmpty()
                    ? "/file/" + name + "/" + respFilename
                    : "";
            return new UploadResult(new ResourceRef(name, url, 0L, isAttachment), false, resp.code);
        } catch (Exception e) {
            return new UploadResult(null, false, 0);
        }
    }

    private static UploadResult uploadResourceV1(MemosConfig config, byte[] data,
                                                 String filename, String mimeType) {
        String boundary = "----BCountdown" + UUID.randomUUID().toString().replace("-", "");
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            DataOutputStream dos = new DataOutputStream(bos);
            dos.writeBytes("--" + boundary + "\r\n");
            dos.writeBytes("Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n");
            dos.writeBytes("Content-Type: " + mimeType + "\r\n\r\n");
            dos.write(data);
            dos.writeBytes("\r\n--" + boundary + "--\r\n");
            dos.flush();

            HttpResp resp = sendRequest("POST", config.serverUrl + "/api/v1/resource/blob",
                    config.accessToken, "multipart/form-data; boundary=" + boundary, bos.toByteArray());
            if (resp.code == 429) {
                return new UploadResult(null, true, 429);
            }
            if (resp.code < 200 || resp.code >= 300) {
                return new UploadResult(null, false, resp.code);
            }
            JSONObject json = new JSONObject(resp.body);
            long id = json.optLong("id", 0L);
            String name = json.optString("name", "");
            String url = id > 0 ? "/o/r/" + id : "";
            return new UploadResult(new ResourceRef(name, url, id, false), false, resp.code);
        } catch (Exception e) {
            return new UploadResult(null, false, 0);
        }
    }

    /**
     * 在自建 Memos 中创建一条 Markdown 笔记。
     */
    public static CreateResult createMemo(MemosConfig config, String markdownContent,
                                          List<ResourceRef> resources) {
        if (!config.isConfigured()) {
            return new CreateResult(false, "", "请先在 Memos 设置中填写服务器地址和 Token");
        }
        if (MemosConfig.API_V1.equals(config.apiMode)) {
            return createMemoV1(config, markdownContent, resources);
        }
        // 1) Memos 26.10+ 新路径 (/api/memos)
        CreateResult latest = createMemoModern(config, "/api/memos", markdownContent, resources);
        if (latest.success) {
            return latest;
        }
        if (!isFallbackCode(latest.message)) {
            return latest;
        }
        // 2) Memos v0.22~v0.25 (/api/v1/memos)
        CreateResult v2 = createMemoModern(config, "/api/v1/memos", markdownContent, resources);
        if (v2.success || MemosConfig.API_V2.equals(config.apiMode)) {
            return v2;
        }
        // 3) AUTO 模式下若新接口 404/405/410，自动回退旧版 v0.21 (/api/v1/memo)
        if (isFallbackCode(v2.message)) {
            return createMemoV1(config, markdownContent, resources);
        }
        return v2;
    }

    private static boolean isVersionFallbackCode(int code) {
        return code == 404 || code == 405 || code == 410;
    }

    private static boolean isFallbackCode(String msg) {
        return msg != null && (msg.contains("HTTP 404") || msg.contains("HTTP 405") || msg.contains("HTTP 410"));
    }

    private static CreateResult createMemoModern(MemosConfig config, String path,
                                                 String markdownContent, List<ResourceRef> resources) {
        try {
            JSONObject body = new JSONObject();
            body.put("content", markdownContent);
            body.put("visibility", config.visibility);
            boolean hasRefs = false;
            if (resources != null && !resources.isEmpty()) {
                JSONArray attArr = new JSONArray();
                JSONArray resArr = new JSONArray();
                for (ResourceRef r : resources) {
                    if (r.name == null || r.name.isEmpty()) {
                        continue;
                    }
                    JSONObject ro = new JSONObject();
                    ro.put("name", r.name);
                    if (r.isAttachment || r.name.startsWith("attachments/")) {
                        attArr.put(ro);
                    } else {
                        resArr.put(ro);
                    }
                }
                if (attArr.length() > 0) {
                    body.put("attachments", attArr);
                    hasRefs = true;
                }
                if (resArr.length() > 0) {
                    body.put("resources", resArr);
                    hasRefs = true;
                }
            }
            HttpResp resp = sendPostWith429Retry(config.serverUrl + path, config.accessToken,
                    "application/json; charset=UTF-8", body.toString().getBytes(StandardCharsets.UTF_8));
            if (resp.code >= 200 && resp.code < 300) {
                return buildSuccessResult(resp.body, "已发送到 Memos");
            }

            // 容错 1：部分 Memos 26.10+ / v0.25 版本对 attachments/resources 嵌套格式校验严格，
            // 图片已作为 ![](url) 内联在 Markdown 正文中，去掉关联字段再重试一次
            if (hasRefs && resp.code == 400) {
                JSONObject retryBody = new JSONObject();
                retryBody.put("content", markdownContent);
                retryBody.put("visibility", config.visibility);
                HttpResp retryResp = sendPostWith429Retry(config.serverUrl + path, config.accessToken,
                        "application/json; charset=UTF-8", retryBody.toString().getBytes(StandardCharsets.UTF_8));
                if (retryResp.code >= 200 && retryResp.code < 300) {
                    return buildSuccessResult(retryResp.body, "已发送到 Memos");
                }
                resp = retryResp;
            }

            // 容错 2：若遇到 Memos 26.10+ 默认 8KB 单条长度配额 (HTTP 429 QUOTA_EXCEEDED) 或 HTTP 400/413，
            // 自动按段落切分为 ≤ 7000 UTF-8 字节的多条连续 Memo 发送（一字不丢）
            int utf8Bytes = markdownContent.getBytes(StandardCharsets.UTF_8).length;
            boolean isQuotaOversize = (resp.code == 429 && isQuotaExceededBody(resp.body) && utf8Bytes > 7200)
                    || ((resp.code == 400 || resp.code == 413) && utf8Bytes > 7200);
            if (isQuotaOversize) {
                List<String> chunks = WeChatHtmlToMarkdown.splitMarkdownByUtf8Bytes(markdownContent, 7000);
                if (chunks.size() > 1) {
                    String firstMemoName = "";
                    int sentCount = 0;
                    for (int i = 0; i < chunks.size(); i++) {
                        if (i > 0) {
                            sleepQuietly(300L);
                        }
                        JSONObject chunkBody = new JSONObject();
                        chunkBody.put("content", chunks.get(i));
                        chunkBody.put("visibility", config.visibility);
                        if (i == 0 && hasRefs && body.has("attachments")) {
                            chunkBody.put("attachments", body.getJSONArray("attachments"));
                        }
                        if (i == 0 && hasRefs && body.has("resources")) {
                            chunkBody.put("resources", body.getJSONArray("resources"));
                        }
                        HttpResp chunkResp = sendPostWith429Retry(config.serverUrl + path, config.accessToken,
                                "application/json; charset=UTF-8",
                                chunkBody.toString().getBytes(StandardCharsets.UTF_8));
                        if (i == 0 && hasRefs && chunkResp.code == 400) {
                            JSONObject plainChunk = new JSONObject();
                            plainChunk.put("content", chunks.get(i));
                            plainChunk.put("visibility", config.visibility);
                            chunkResp = sendPostWith429Retry(config.serverUrl + path, config.accessToken,
                                    "application/json; charset=UTF-8",
                                    plainChunk.toString().getBytes(StandardCharsets.UTF_8));
                        }
                        if (chunkResp.code >= 200 && chunkResp.code < 300) {
                            sentCount++;
                            if (firstMemoName.isEmpty()) {
                                firstMemoName = buildSuccessResult(chunkResp.body, "").memoName;
                            }
                        } else {
                            resp = chunkResp;
                            break;
                        }
                    }
                    if (sentCount > 0) {
                        return new CreateResult(true, firstMemoName,
                                "已分 " + sentCount + "/" + chunks.size()
                                        + " 段发送到 Memos（可在 Memos 后台 Usage limits 调大单条上限）");
                    }
                }
            }

            return new CreateResult(false, "", formatHttpError(resp.code, resp.body));
        } catch (Exception e) {
            return new CreateResult(false, "", "发送失败: " + e.getMessage());
        }
    }

    private static CreateResult createMemoV1(MemosConfig config, String markdownContent,
                                             List<ResourceRef> resources) {
        try {
            JSONObject body = new JSONObject();
            body.put("content", markdownContent);
            body.put("visibility", config.visibility);
            if (resources != null && !resources.isEmpty()) {
                JSONArray ids = new JSONArray();
                for (ResourceRef r : resources) {
                    if (r.id > 0) {
                        ids.put(r.id);
                    }
                }
                if (ids.length() > 0) {
                    body.put("resourceIdList", ids);
                }
            }
            HttpResp resp = sendPostWith429Retry(config.serverUrl + "/api/v1/memo", config.accessToken,
                    "application/json; charset=UTF-8", body.toString().getBytes(StandardCharsets.UTF_8));
            if (resp.code >= 200 && resp.code < 300) {
                return buildSuccessResult(resp.body, "已发送到 Memos (v0.21)");
            }
            return new CreateResult(false, "", formatHttpError(resp.code, resp.body));
        } catch (Exception e) {
            return new CreateResult(false, "", "发送失败: " + e.getMessage());
        }
    }

    private static HttpResp sendPostWith429Retry(String urlStr, String token,
                                                 String contentType, byte[] payload) throws Exception {
        long[] backoffsMs = new long[] { 2000L, 5000L, 10000L };
        HttpResp resp = sendRequest("POST", urlStr, token, contentType, payload);
        for (int attempt = 0; attempt < backoffsMs.length && resp.code == 429; attempt++) {
            // Memos 单条长度配额超限 (QUOTA_EXCEEDED) 且请求体 > 7200 字节时无需空等重试，立即交由上层分片
            if (payload != null && payload.length > 7200 && isQuotaExceededBody(resp.body)) {
                break;
            }
            long waitMs = resp.retryAfterSeconds > 0
                    ? resp.retryAfterSeconds * 1000L
                    : backoffsMs[attempt];
            sleepQuietly(waitMs);
            resp = sendRequest("POST", urlStr, token, contentType, payload);
        }
        return resp;
    }

    private static boolean isQuotaExceededBody(String body) {
        if (body == null) {
            return false;
        }
        String lower = body.toLowerCase();
        return lower.contains("quota_exceeded") || lower.contains("quota exceeded");
    }

    private static CreateResult buildSuccessResult(String respBody, String message) {
        String memoName = "";
        try {
            JSONObject obj = new JSONObject(respBody);
            memoName = obj.optString("name", obj.optString("id", ""));
        } catch (Exception ignored) {
        }
        return new CreateResult(true, memoName, message);
    }

    private static String formatHttpError(int code, String respBody) {
        String detail = "";
        if (respBody != null) {
            String trimmed = respBody.replaceAll("\\s+", " ").trim();
            if (!trimmed.isEmpty()) {
                detail = trimmed.length() > 220 ? trimmed.substring(0, 220) + "…" : trimmed;
            }
        }
        if (code == 429) {
            String prefix = isQuotaExceededBody(respBody)
                    ? "HTTP 429 (触发 Memos 单条长度配额，请在 Memos 后台 Settings -> Usage limits 调大上限)"
                    : "HTTP 429 (触发 Memos 速率限流，请稍后重试)";
            return detail.isEmpty() ? prefix : (prefix + ": " + detail);
        }
        return detail.isEmpty() ? ("Memos 返回 HTTP " + code) : ("HTTP " + code + ": " + detail);
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    private static final class HttpResp {
        final int code;
        final String body;
        final int retryAfterSeconds;

        HttpResp(int code, String body, int retryAfterSeconds) {
            this.code = code;
            this.body = body;
            this.retryAfterSeconds = retryAfterSeconds;
        }
    }

    private static HttpURLConnection open(String urlStr, String method, String token, String contentType)
            throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
        conn.setReadTimeout(READ_TIMEOUT_MS);
        conn.setRequestMethod(method);
        conn.setRequestProperty("Authorization", "Bearer " + token);
        conn.setRequestProperty("Accept", "application/json");
        if (contentType != null) {
            conn.setRequestProperty("Content-Type", contentType);
        }
        return conn;
    }

    private static HttpResp sendRequest(String method, String urlStr, String token,
                                        String contentType, byte[] payload) throws Exception {
        HttpURLConnection conn = open(urlStr, method, token, contentType);
        try {
            if (payload != null) {
                conn.setDoOutput(true);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(payload);
                    os.flush();
                }
            }
            int code = conn.getResponseCode();
            int retryAfter = parseRetryAfter(conn.getHeaderField("Retry-After"));
            InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
            String body = "";
            if (is != null) {
                try (InputStream in = is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        bos.write(buf, 0, n);
                    }
                    body = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                }
            }
            return new HttpResp(code, body, retryAfter);
        } finally {
            conn.disconnect();
        }
    }

    private static int parseRetryAfter(String header) {
        if (header == null || header.trim().isEmpty()) {
            return 0;
        }
        try {
            int val = Integer.parseInt(header.trim());
            if (val < 1) {
                return 0;
            }
            return Math.min(val, 15);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
