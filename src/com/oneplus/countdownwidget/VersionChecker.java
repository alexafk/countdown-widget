package com.oneplus.countdownwidget;

/**
 * 纯 Java 语义化版本号比较工具（零 Android 依赖，便于离线单元测试）。
 */
public final class VersionChecker {

    private VersionChecker() {
    }

    /**
     * 判断 remoteTag（可带前导 v/V 或预发布后缀）是否严格高于 currentVersion。
     */
    public static boolean isNewerVersion(String remoteTag, String currentVersion) {
        int[] r = parseParts(remoteTag);
        int[] c = parseParts(currentVersion);
        if (r.length == 0 || c.length == 0) {
            return false;
        }
        int maxLen = Math.max(r.length, c.length);
        for (int i = 0; i < maxLen; i++) {
            int rv = i < r.length ? r[i] : 0;
            int cv = i < c.length ? c[i] : 0;
            if (rv != cv) {
                return rv > cv;
            }
        }
        return false;
    }

    private static int[] parseParts(String version) {
        if (version == null) {
            return new int[0];
        }
        String s = version.trim();
        if (s.startsWith("v") || s.startsWith("V")) {
            s = s.substring(1).trim();
        }
        int dash = s.indexOf('-');
        if (dash >= 0) {
            s = s.substring(0, dash);
        }
        if (s.isEmpty()) {
            return new int[0];
        }
        String[] raw = s.split("\\.");
        int[] parts = new int[raw.length];
        for (int i = 0; i < raw.length; i++) {
            try {
                parts[i] = Integer.parseInt(raw[i].trim());
            } catch (NumberFormatException e) {
                return new int[0];
            }
        }
        return parts;
    }
}
