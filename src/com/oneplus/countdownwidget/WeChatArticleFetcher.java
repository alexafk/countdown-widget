package com.oneplus.countdownwidget;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * 使用原生 HttpURLConnection 抓取微信公众号 HTML 及下载正文图片（带 Referer 绕过防盗链）。
 */
public final class WeChatArticleFetcher {

    private static final String MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36 "
            + "MicroMessenger/8.0.50.2701";

    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 15_000;
    private static final int MAX_HTML_BYTES = 5 * 1024 * 1024;
    private static final int MAX_IMAGE_BYTES = 10 * 1024 * 1024;

    public static final class ImageData {
        public final byte[] bytes;
        public final String mimeType;
        public final String filename;

        public ImageData(byte[] bytes, String mimeType, String filename) {
            this.bytes = bytes;
            this.mimeType = mimeType;
            this.filename = filename;
        }
    }

    private WeChatArticleFetcher() {
    }

    public static String fetchHtml(String urlStr) throws Exception {
        HttpURLConnection conn = openConnection(urlStr, "https://mp.weixin.qq.com/");
        try {
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new Exception("抓取失败 HTTP " + code);
            }
            byte[] bytes = readAll(conn.getInputStream(), MAX_HTML_BYTES);
            return new String(bytes, StandardCharsets.UTF_8);
        } finally {
            conn.disconnect();
        }
    }

    public static ImageData downloadImage(String imageUrl, int index) {
        HttpURLConnection conn = null;
        try {
            conn = openConnection(imageUrl, "https://mp.weixin.qq.com/");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                return null;
            }
            String contentType = conn.getContentType();
            String mime = (contentType == null || contentType.isEmpty())
                    ? guessImageMime(imageUrl)
                    : contentType.split(";")[0].trim().toLowerCase();
            if (!mime.startsWith("image/")) {
                mime = guessImageMime(imageUrl);
            }
            byte[] bytes = readAll(conn.getInputStream(), MAX_IMAGE_BYTES);
            if (bytes.length < 256) {
                return null;
            }
            String ext = mimeToExt(mime);
            return new ImageData(bytes, mime, "wx_img_" + index + ext);
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static HttpURLConnection openConnection(String urlStr, String referer) throws Exception {
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
        conn.setReadTimeout(READ_TIMEOUT_MS);
        conn.setRequestMethod("GET");
        conn.setRequestProperty("User-Agent", MOBILE_UA);
        conn.setRequestProperty("Accept", "text/html,application/xhtml+xml,image/*,*/*;q=0.8");
        conn.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9");
        if (referer != null && !referer.isEmpty()) {
            conn.setRequestProperty("Referer", referer);
        }
        return conn;
    }

    private static byte[] readAll(InputStream in, int maxBytes) throws Exception {
        try (InputStream is = in; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[16 * 1024];
            int n;
            int total = 0;
            while ((n = is.read(buf)) != -1) {
                total += n;
                if (total > maxBytes) {
                    throw new Exception("响应体积超过上限");
                }
                bos.write(buf, 0, n);
            }
            return bos.toByteArray();
        }
    }

    private static String guessImageMime(String url) {
        String lower = url.toLowerCase();
        if (lower.contains("wx_fmt=png") || lower.endsWith(".png")) {
            return "image/png";
        }
        if (lower.contains("wx_fmt=gif") || lower.endsWith(".gif")) {
            return "image/gif";
        }
        if (lower.contains("wx_fmt=webp") || lower.endsWith(".webp")) {
            return "image/webp";
        }
        return "image/jpeg";
    }

    private static String mimeToExt(String mime) {
        if ("image/png".equals(mime)) {
            return ".png";
        }
        if ("image/gif".equals(mime)) {
            return ".gif";
        }
        if ("image/webp".equals(mime)) {
            return ".webp";
        }
        return ".jpg";
    }
}
