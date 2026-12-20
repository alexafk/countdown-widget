package com.oneplus.countdownwidget;

/**
 * 自建 Memos 与视频号解析服务配置模型。
 */
public final class MemosConfig {

    public static final String API_AUTO = "AUTO";
    public static final String API_V2 = "V2"; // v0.22+ (/api/v1/memos & /api/v1/resources)
    public static final String API_V1 = "V1"; // v0.21 及更早 (/api/v1/memo & /api/v1/resource/blob)

    public static final String VIS_PRIVATE = "PRIVATE";
    public static final String VIS_PROTECTED = "PROTECTED";
    public static final String VIS_PUBLIC = "PUBLIC";

    public static final String DEFAULT_TAGS = "#微信收藏";

    public final String serverUrl;
    public final String accessToken;
    public final String visibility;
    public final String apiMode;
    public final String tags;
    public final boolean autoSync;
    public final boolean uploadImages;
    public final String sphParserUrl;
    public final String sphParserToken;

    public MemosConfig(String serverUrl, String accessToken, String visibility,
                       String apiMode, String tags, boolean autoSync, boolean uploadImages) {
        this(serverUrl, accessToken, visibility, apiMode, tags, autoSync, uploadImages, "", "");
    }

    public MemosConfig(String serverUrl, String accessToken, String visibility,
                       String apiMode, String tags, boolean autoSync, boolean uploadImages,
                       String sphParserUrl, String sphParserToken) {
        this.serverUrl = normalizeUrl(serverUrl);
        this.accessToken = accessToken == null ? "" : accessToken.trim();
        this.visibility = normalizeVisibility(visibility);
        this.apiMode = normalizeApiMode(apiMode);
        this.tags = (tags == null || tags.trim().isEmpty()) ? DEFAULT_TAGS : tags.trim();
        this.autoSync = autoSync;
        this.uploadImages = uploadImages;
        this.sphParserUrl = normalizeUrl(sphParserUrl);
        this.sphParserToken = sphParserToken == null ? "" : sphParserToken.trim();
    }

    public boolean isConfigured() {
        return !serverUrl.isEmpty() && !accessToken.isEmpty();
    }

    public boolean hasSphParser() {
        return !sphParserUrl.isEmpty();
    }

    public static String normalizeUrl(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    private static String normalizeVisibility(String v) {
        if (VIS_PUBLIC.equals(v) || VIS_PROTECTED.equals(v)) {
            return v;
        }
        return VIS_PRIVATE;
    }

    private static String normalizeApiMode(String m) {
        if (API_V2.equals(m) || API_V1.equals(m)) {
            return m;
        }
        return API_AUTO;
    }
}
