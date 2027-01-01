package com.oneplus.countdownwidget;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * 标准 WebDAV HTTP 客户端（仅使用 Android 原生支持的 HEAD / GET / PUT 方法与 Basic Auth）。
 */
public final class WebDavClient {

    private static final int TIMEOUT_MS = 15_000;

    private WebDavClient() {
    }

    /**
     * 测试 WebDAV 连通性与账号鉴权状态。
     */
    public static String testConnection(WebDavConfig cfg) throws IOException {
        if (cfg.targetUrl.isEmpty() || cfg.username.isEmpty() || cfg.password.isEmpty()) {
            throw new IOException("请先填写 WebDAV 地址、用户名和密码");
        }
        HttpURLConnection conn = open(cfg.targetUrl, "HEAD", cfg);
        try {
            int code = conn.getResponseCode();
            if (code == 405) {
                conn.disconnect();
                return testWithGet(cfg);
            }
            return interpretTestCode(code);
        } finally {
            conn.disconnect();
        }
    }

    private static String testWithGet(WebDavConfig cfg) throws IOException {
        HttpURLConnection conn = open(cfg.targetUrl, "GET", cfg);
        try {
            int code = conn.getResponseCode();
            return interpretTestCode(code);
        } finally {
            conn.disconnect();
        }
    }

    private static String interpretTestCode(int code) throws IOException {
        if (code >= 200 && code < 300) {
            return "连接与鉴权成功（云端已有备份文件）";
        }
        if (code == 404) {
            return "连接与鉴权成功（云端暂无备份，可直接加密上传）";
        }
        if (code == 401 || code == 403) {
            throw new IOException("账号或应用密码错误 (HTTP " + code + ")");
        }
        throw new IOException("服务端返回异常状态 (HTTP " + code + ")");
    }

    /**
     * 上传 AES-256-GCM 密文信封至 WebDAV 目标文件。
     */
    public static void uploadEncrypted(WebDavConfig cfg, String cipherText) throws IOException {
        byte[] payload = (cipherText == null ? "" : cipherText).getBytes(StandardCharsets.UTF_8);
        HttpURLConnection conn = open(cfg.targetUrl, "PUT", cfg);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/octet-stream");
        conn.setFixedLengthStreamingMode(payload.length);
        try {
            try (OutputStream os = conn.getOutputStream()) {
                os.write(payload);
                os.flush();
            }
            int code = conn.getResponseCode();
            if (code == 200 || code == 201 || code == 204) {
                return;
            }
            if (code == 401 || code == 403) {
                throw new IOException("账号或应用密码错误 (HTTP " + code + ")");
            }
            if (code == 404 || code == 409) {
                throw new IOException("目标目录不存在，请先在网盘中创建对应目录 (HTTP " + code + ")");
            }
            throw new IOException("上传失败 (HTTP " + code + ")");
        } finally {
            conn.disconnect();
        }
    }

    /**
     * 从 WebDAV 下载加密备份文件文本。
     */
    public static String downloadEncrypted(WebDavConfig cfg) throws IOException {
        HttpURLConnection conn = open(cfg.targetUrl, "GET", cfg);
        try {
            int code = conn.getResponseCode();
            if (code == 404) {
                throw new IOException("云端尚未找到备份文件，请先上传一次备份");
            }
            if (code == 401 || code == 403) {
                throw new IOException("账号或应用密码错误 (HTTP " + code + ")");
            }
            if (code < 200 || code >= 300) {
                throw new IOException("下载失败 (HTTP " + code + ")");
            }
            InputStream in = conn.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            in.close();
            return out.toString("UTF-8");
        } finally {
            conn.disconnect();
        }
    }

    private static HttpURLConnection open(String targetUrl, String method, WebDavConfig cfg) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(targetUrl).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(TIMEOUT_MS);
        conn.setReadTimeout(TIMEOUT_MS);
        conn.setInstanceFollowRedirects(true);
        String rawCred = cfg.username + ":" + cfg.password;
        String auth = "Basic " + Base64.getEncoder().encodeToString(rawCred.getBytes(StandardCharsets.UTF_8));
        conn.setRequestProperty("Authorization", auth);
        conn.setRequestProperty("Cache-Control", "no-cache");
        return conn;
    }
}
