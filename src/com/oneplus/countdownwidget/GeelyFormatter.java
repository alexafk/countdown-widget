package com.oneplus.countdownwidget;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * 吉利银河/星愿数据格式化与阿里云 API Gateway 签名纯 Java 工具类（零 Android 依赖，便于离线单元测试）。
 */
public final class GeelyFormatter {

    public static final int UNKNOWN_INT = -1;
    public static final double UNKNOWN_TEMP = Double.NaN;
    public static final long ALERT_DURATION_MS = 5L * 60_000L;

    public static final int COLOR_BATTERY_LOW = 0xFFEF4444;
    public static final int COLOR_BATTERY_MID = 0xFFF59E0B;
    public static final int COLOR_BATTERY_HIGH = 0xFF10B981;
    public static final int COLOR_BATTERY_UNKNOWN = 0xFF64748B;
    public static final int COLOR_ALERT_RED = 0xFFEF4444;
    public static final int COLOR_STATUS_OK = 0xFF10B981;

    /**
     * 根据电量百分比返回语义化颜色：0-20% 红标，21-40% 橙标，41-100% 绿标，未知灰标。
     */
    public static int getBatteryColor(int batteryPercent) {
        if (batteryPercent < 0) {
            return COLOR_BATTERY_UNKNOWN;
        }
        if (batteryPercent <= 20) {
            return COLOR_BATTERY_LOW;
        }
        if (batteryPercent <= 40) {
            return COLOR_BATTERY_MID;
        }
        return COLOR_BATTERY_HIGH;
    }

    /**
     * 车辆状态数据快照。
     */
    public static final class VehicleStatus {
        public final int rangeKm;
        public final int batteryPercent;
        public final int minutesToFull;
        public final int odometerKm;
        public final double interiorTemp;
        public final double exteriorTemp;
        public final long fetchedAt;
        public final boolean parkedOff;
        public final boolean unlocked;
        public final boolean unclosed;
        public final boolean winOpen;
        public final boolean trunkOpen;
        public final boolean hoodOpen;
        public final String safetySummary;

        public VehicleStatus(int rangeKm, int batteryPercent, int minutesToFull,
                             int odometerKm, double interiorTemp, double exteriorTemp,
                             long fetchedAt) {
            this(rangeKm, batteryPercent, minutesToFull, odometerKm,
                    interiorTemp, exteriorTemp, fetchedAt, false, false, false, "", false, false, false);
        }

        public VehicleStatus(int rangeKm, int batteryPercent, int minutesToFull,
                             int odometerKm, double interiorTemp, double exteriorTemp,
                             long fetchedAt, boolean parkedOff, boolean unlocked, boolean unclosed) {
            this(rangeKm, batteryPercent, minutesToFull, odometerKm,
                    interiorTemp, exteriorTemp, fetchedAt, parkedOff, unlocked, unclosed, "", unclosed, false, false);
        }

        public VehicleStatus(int rangeKm, int batteryPercent, int minutesToFull,
                             int odometerKm, double interiorTemp, double exteriorTemp,
                             long fetchedAt, boolean parkedOff, boolean unlocked, boolean unclosed,
                             String safetySummary) {
            this(rangeKm, batteryPercent, minutesToFull, odometerKm,
                    interiorTemp, exteriorTemp, fetchedAt, parkedOff, unlocked, unclosed,
                    safetySummary, unclosed, false, false);
        }

        public VehicleStatus(int rangeKm, int batteryPercent, int minutesToFull,
                             int odometerKm, double interiorTemp, double exteriorTemp,
                             long fetchedAt, boolean parkedOff, boolean unlocked, boolean unclosed,
                             String safetySummary, boolean winOpen, boolean trunkOpen, boolean hoodOpen) {
            this.rangeKm = rangeKm;
            this.batteryPercent = batteryPercent;
            this.minutesToFull = minutesToFull;
            this.odometerKm = odometerKm;
            this.interiorTemp = interiorTemp;
            this.exteriorTemp = exteriorTemp;
            this.fetchedAt = fetchedAt;
            this.parkedOff = parkedOff;
            this.unlocked = unlocked;
            this.unclosed = unclosed;
            this.safetySummary = safetySummary == null ? "" : safetySummary;
            this.winOpen = winOpen;
            this.trunkOpen = trunkOpen;
            this.hoodOpen = hoodOpen;
        }

        public boolean hasRange() {
            return rangeKm >= 0;
        }

        public boolean isCharging() {
            return minutesToFull > 0;
        }
    }

    /**
     * 判断车辆是否处于熄火停放状态。
     */
    public static boolean isEngineOffParked(String engineStatus, double speedKmh, String parkBrakeStatus) {
        if (!Double.isNaN(speedKmh) && speedKmh > 1.0) {
            return false;
        }
        String eng = engineStatus == null ? "" : engineStatus.trim().toLowerCase(Locale.US);
        if ("engine_off".equals(eng) || "off".equals(eng) || "0".equals(eng) || "stopped".equals(eng)) {
            return true;
        }
        if ("engine_running".equals(eng) || "running".equals(eng) || "1".equals(eng) || "on".equals(eng)) {
            return false;
        }
        if (eng.isEmpty() && !Double.isNaN(speedKmh) && speedKmh <= 0.5) {
            String pb = parkBrakeStatus == null ? "" : parkBrakeStatus.trim();
            return "1".equals(pb) || "3".equals(pb);
        }
        return false;
    }

    /**
     * 判断车辆是否处于静止停放状态（兼容纯电车型未锁车时保持便利电/上电的场景）。
     */
    public static boolean isStationaryParked(
            String engineStatus, String usageMode, double speedKmh, String parkBrakeStatus, boolean charging) {
        if (!Double.isNaN(speedKmh) && speedKmh > 1.0) {
            return false;
        }
        String um = usageMode == null ? "" : usageMode.trim().toLowerCase(Locale.US);
        if ("13".equals(um) || "driving".equals(um) || "drive".equals(um)) {
            return false;
        }
        if (charging) {
            return true;
        }
        String eng = engineStatus == null ? "" : engineStatus.trim().toLowerCase(Locale.US);
        if ("engine_off".equals(eng) || "off".equals(eng) || "0".equals(eng)
                || "stopped".equals(eng) || "stop".equals(eng) || "false".equals(eng)) {
            return true;
        }
        if ("0".equals(um) || "1".equals(um) || "2".equals(um)
                || "abandoned".equals(um) || "inactive".equals(um)
                || "convenience".equals(um) || "parked".equals(um)) {
            return true;
        }
        String pb = parkBrakeStatus == null ? "" : parkBrakeStatus.trim().toLowerCase(Locale.US);
        if ("1".equals(pb) || "3".equals(pb) || "engaged".equals(pb) || "applied".equals(pb)) {
            return true;
        }
        if (!Double.isNaN(speedKmh) && speedKmh <= 0.5) {
            return true;
        }
        return false;
    }

    /**
     * 计算告警持续起始时间戳（支持借用可靠的车载蓝牙离车时间，避免熄屏离车后重新从 0 计时）。
     */
    public static long resolveAlertSince(
            boolean active, long prevSinceMs, long leftCarAtMs, long lastNormalAtMs, long nowMillis) {
        if (!active) {
            return 0L;
        }
        if (prevSinceMs > 0L) {
            return prevSinceMs;
        }
        if (leftCarAtMs > 0L && leftCarAtMs <= nowMillis && leftCarAtMs > lastNormalAtMs
                && (nowMillis - leftCarAtMs) <= 24L * 3600_000L) {
            return leftCarAtMs;
        }
        return nowMillis;
    }

    /**
     * 判断 XCHANGER 平台门锁是否未落锁（"0"=未锁，"1"/"2"=已锁）。
     */
    public static boolean isXchangerUnlocked(String centralLockingStatus, String driverDoorLockStatus) {
        String cl = centralLockingStatus == null ? "" : centralLockingStatus.trim();
        String dl = driverDoorLockStatus == null ? "" : driverDoorLockStatus.trim();
        return "0".equals(cl) || "0".equals(dl);
    }

    /**
     * 判断 XCHANGER 平台四门车窗是否有未关闭项。
     */
    public static boolean isXchangerWindowOpen(String[] winStatuses, int[] winPositions) {
        if (winStatuses != null) {
            for (String ws : winStatuses) {
                if (ws != null && "1".equals(ws.trim())) {
                    return true;
                }
            }
        }
        if (winPositions != null) {
            for (int pos : winPositions) {
                if (pos > 0 && pos <= 100) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 判断 XCHANGER 平台四门车窗、后备箱或前机盖是否有未关闭项。
     */
    public static boolean isXchangerUnclosed(
            String[] winStatuses, int[] winPositions, String trunkOpenStatus, String hoodOpenStatus) {
        if (isXchangerWindowOpen(winStatuses, winPositions)) {
            return true;
        }
        String trunk = trunkOpenStatus == null ? "" : trunkOpenStatus.trim();
        if ("1".equals(trunk)) {
            return true;
        }
        String hood = hoodOpenStatus == null ? "" : hoodOpenStatus.trim();
        return "1".equals(hood);
    }

    /**
     * 构造 XCHANGER 远程控车（锁车/关窗/关尾门）标准请求 JSON 体。
     */
    public static String buildXchangerCommandBody(
            String serviceId, String command, String paramKey, String paramValue,
            String userId, long timestampMs) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"command\":\"").append(escapeJson(command)).append("\",");
        sb.append("\"creator\":\"tc\",");
        sb.append("\"latest\":false,");
        sb.append("\"operationScheduling\":{\"duration\":0,\"interval\":0,\"occurs\":1,\"recurrentOperation\":false},");
        sb.append("\"serviceId\":\"").append(escapeJson(serviceId)).append("\",");
        sb.append("\"serviceParameters\":[");
        if (paramKey != null && !paramKey.trim().isEmpty()) {
            sb.append("{\"key\":\"").append(escapeJson(paramKey.trim()))
                    .append("\",\"value\":\"").append(escapeJson(paramValue)).append("\"}");
        }
        sb.append("],");
        sb.append("\"timestamp\":\"").append(timestampMs).append("\",");
        sb.append("\"userId\":\"").append(escapeJson(userId)).append("\"}");
        return sb.toString();
    }

    private static String escapeJson(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\\' || c == '"') {
                out.append('\\').append(c);
            } else if (c == '\n') {
                out.append("\\n");
            } else if (c == '\r') {
                out.append("\\r");
            } else if (c == '\t') {
                out.append("\\t");
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    /**
     * 更新告警持续起始时间（状态恢复正常返回 0L；首次异常记录 nowMillis；持续异常保持原起点）。
     */
    public static long updateAlertSince(boolean active, long prevSinceMs, long nowMillis) {
        if (!active) {
            return 0L;
        }
        return prevSinceMs > 0L ? prevSinceMs : nowMillis;
    }

    /**
     * 判断异常持续时间是否已达到提醒阈值（如 5 分钟）。
     */
    public static boolean isAlertTriggered(long sinceMs, long nowMillis, long thresholdMs) {
        return sinceMs > 0L && (nowMillis - sinceMs) >= thresholdMs;
    }

    /**
     * 生成跟在 KM 后面的安全提醒标记文案。
     */
    public static String formatAlertTag(boolean showUnlockedAlert, boolean showUnclosedAlert) {
        if (showUnlockedAlert && showUnclosedAlert) {
            return "未锁车 未关窗";
        }
        if (showUnlockedAlert) {
            return "未锁车";
        }
        if (showUnclosedAlert) {
            return "未关窗";
        }
        return "";
    }

    private GeelyFormatter() {
    }

    /**
     * 格式化主数字：剩余续航里程（不含单位）。
     */
    public static String formatRangeNumber(int rangeKm) {
        if (rangeKm < 0) {
            return "--";
        }
        return Integer.toString(rangeKm);
    }

    /**
     * 格式化充电剩余时间，例如：45分、1小时15分、2小时。
     */
    public static String formatChargeRemaining(int minutesToFull) {
        if (minutesToFull <= 0) {
            return "";
        }
        int hours = minutesToFull / 60;
        int mins = minutesToFull % 60;
        if (hours <= 0) {
            return mins + "分";
        }
        if (mins == 0) {
            return hours + "小时";
        }
        return hours + "小时" + mins + "分";
    }

    /**
     * 格式化小组件副行文案：
     * - 未充电：仅显示电量，例如 "82%"；
     * - 充电中：在充电剩余时间前加闪电符号，例如 "82% ⚡ 45分"；
     * - 无数据时返回 "--%"。
     */
    public static String formatSubLine(int batteryPercent, int minutesToFull) {
        String soc = batteryPercent >= 0 ? (batteryPercent + "%") : "--%";
        if (minutesToFull > 0) {
            return soc + " ⚡ " + formatChargeRemaining(minutesToFull);
        }
        return soc;
    }

    /**
     * 格式化 RFC1123 GMT 时间头与秒级精度的毫秒时间戳字符串。
     */
    public static String[] formatDateAndTimestamp(long nowMillis) {
        long truncatedSecMillis = (nowMillis / 1000L) * 1000L;
        SimpleDateFormat sdf = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US);
        sdf.setTimeZone(TimeZone.getTimeZone("GMT"));
        return new String[] {
                sdf.format(new Date(truncatedSecMillis)),
                Long.toString(truncatedSecMillis)
        };
    }

    /**
     * 格式化吉利 iOS 网关所需的 GMT+8 时间头。
     */
    public static String formatIosDateGmt8(long nowMillis) {
        SimpleDateFormat sdf = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT+8'", Locale.US);
        sdf.setTimeZone(TimeZone.getTimeZone("GMT+8"));
        return sdf.format(new Date(nowMillis));
    }

    /**
     * 计算吉利 iOS 通道阿里云 API Gateway 签名（与 evse-hub-ha sms_auth.py 严格一致）。
     */
    public static String calculateIosGalaxySignature(
            String method,
            String accept,
            String contentMd5,
            String contentType,
            String date,
            String appKey,
            String nonce,
            String timestamp,
            String glUserId,
            String token,
            String path,
            String appSecret) {
        String safeMd5 = (contentMd5 == null || contentMd5.isEmpty())
                ? "1B2M2Y8AsgTpgAmY7PhCfg=="
                : contentMd5;
        String safeUserId = glUserId == null ? "" : glUserId;
        StringBuilder sb = new StringBuilder();
        sb.append(method).append('\n');
        sb.append(accept).append('\n');
        sb.append(safeMd5).append('\n');
        sb.append(contentType).append('\n');
        sb.append(date).append('\n');
        sb.append("X-Ca-Key:").append(appKey).append('\n');
        sb.append("X-Ca-Nonce:").append(nonce).append('\n');
        sb.append("X-Ca-Signature-Method:HmacSHA256\n");
        sb.append("X-Ca-Timestamp:").append(timestamp).append('\n');
        sb.append("X-Ca-Version:1\n");
        sb.append("gl_user_id:").append(safeUserId).append('\n');
        if (token != null && !token.isEmpty()) {
            sb.append("token:").append(token).append('\n');
        }
        sb.append(sortQueryParams(path));

        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(appSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] raw = mac.doFinal(sb.toString().getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(raw);
        } catch (Exception e) {
            throw new IllegalStateException("iOS HMAC-SHA256 签名计算失败", e);
        }
    }

    /**
     * 对 URL path 中的查询参数按字典序排序，以符合阿里云 API Gateway 签名规范。
     */
    public static String sortQueryParams(String path) {
        if (path == null) {
            return "";
        }
        int qIdx = path.indexOf('?');
        if (qIdx < 0) {
            return path;
        }
        String base = path.substring(0, qIdx);
        String query = path.substring(qIdx + 1);
        if (query.isEmpty()) {
            return base;
        }
        String[] parts = query.split("&");
        Arrays.sort(parts);
        StringBuilder sb = new StringBuilder(base).append('?');
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                sb.append('&');
            }
            sb.append(parts[i]);
        }
        return sb.toString();
    }

    /**
     * 计算请求体 Content-MD5（Base64 编码）。
     */
    public static String calculateContentMd5(String body) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest((body == null ? "" : body).getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (Exception e) {
            throw new IllegalStateException("MD5 计算失败", e);
        }
    }

    /**
     * 计算阿里云 API Gateway X-Ca-Signature（HMAC-SHA256 + Base64）。
     */
    public static String calculateSignature(
            String method,
            String accept,
            String contentMd5,
            String contentType,
            String date,
            String appCode,
            String appKey,
            String nonce,
            String timestamp,
            String path,
            String appSecret) {
        StringBuilder sb = new StringBuilder();
        sb.append(method).append('\n');
        sb.append(accept).append('\n');
        sb.append(contentMd5 == null ? "" : contentMd5).append('\n');
        sb.append(contentType).append('\n');
        sb.append(date).append('\n');
        if (appCode != null && !appCode.isEmpty()) {
            sb.append("x-ca-appcode:").append(appCode).append('\n');
        }
        sb.append("x-ca-key:").append(appKey).append('\n');
        sb.append("x-ca-nonce:").append(nonce).append('\n');
        sb.append("x-ca-timestamp:").append(timestamp).append('\n');
        sb.append(sortQueryParams(path));

        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(appSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] raw = mac.doFinal(sb.toString().getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(raw);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 签名计算失败", e);
        }
    }

    /**
     * 判断吉利接口错误码/消息是否属于登录态失效，需要自动触发 refreshToken 续期。
     */
    public static boolean isAuthFailure(String code, String message) {
        String c = code == null ? "" : code.trim().toLowerCase(Locale.US);
        if ("401".equals(c) || "403".equals(c)
                || "a00004".equals(c) || "a00005".equals(c) || "1402".equals(c)) {
            return true;
        }
        if (c.contains("expired") || c.contains("invalid")
                || c.contains("unauth") || c.contains("token") || c.contains("login")) {
            return true;
        }
        String m = message == null ? "" : message.trim();
        if (m.contains("过期") || m.contains("失效") || m.contains("未登录") || m.contains("重新登录")) {
            return true;
        }
        String ml = m.toLowerCase(Locale.US);
        return ml.contains("expired") || ml.contains("invalid");
    }

    /**
     * 归一化 Token 过期时间戳为毫秒 epoch（兼容缺失、相对秒数、10位秒与13位毫秒）。
     */
    public static long normalizeExpireAtMillis(long rawExpireAt, long nowMillis) {
        if (rawExpireAt <= 0L) {
            return nowMillis + 25L * 60_000L;
        }
        if (rawExpireAt < 1_000_000_000L) {
            return nowMillis + rawExpireAt * 1000L;
        }
        if (rawExpireAt < 100_000_000_000L) {
            return rawExpireAt * 1000L;
        }
        return rawExpireAt;
    }

    /**
     * 清洗充电剩余分钟数：将 <=0 或 >=2000（如 2047/65535 等未充电无效哨兵值）规整为 0。
     */
    public static int sanitizeMinutesToFull(int rawMinutes) {
        if (rawMinutes <= 0 || rawMinutes >= 2000) {
            return 0;
        }
        return rawMinutes;
    }

    /**
     * 计算 XCHANGER 平台 HMAC-SHA1 签名（对齐 lyj5812/geely-galaxy _xchanger_sign）。
     */
    public static String calculateXchangerSignature(
            String method,
            String path,
            String timestamp,
            String nonce,
            String body,
            String signSecret) {
        String accept = "application/json;responseformat=3";
        String contentMd5 = calculateContentMd5(body == null ? "" : body);
        String basePath = path == null ? "" : path;
        String sortedQuery = "";
        int qIdx = basePath.indexOf('?');
        if (qIdx >= 0) {
            String query = basePath.substring(qIdx + 1);
            basePath = basePath.substring(0, qIdx);
            if (!query.isEmpty()) {
                String[] parts = query.split("&");
                Arrays.sort(parts);
                StringBuilder qb = new StringBuilder();
                for (int i = 0; i < parts.length; i++) {
                    if (i > 0) {
                        qb.append('&');
                    }
                    qb.append(parts[i]);
                }
                sortedQuery = qb.toString();
            }
        }
        String stringToSign = accept + "\n"
                + "x-api-signature-nonce:" + nonce + "\n"
                + "x-api-signature-version:1.0\n\n"
                + sortedQuery + "\n"
                + contentMd5 + "\n"
                + timestamp + "\n"
                + method + "\n"
                + basePath;
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(signSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
            byte[] raw = mac.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(raw);
        } catch (Exception e) {
            throw new IllegalStateException("XCHANGER HMAC-SHA1 签名计算失败", e);
        }
    }

    /**
     * 计算 MD5 小写 hex 字符串（用于生成 deviceId）。
     */
    public static String md5Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest((input == null ? "" : input).getBytes(StandardCharsets.UTF_8));
            char[] hex = "0123456789abcdef".toCharArray();
            char[] out = new char[digest.length * 2];
            for (int i = 0; i < digest.length; i++) {
                int v = digest[i] & 0xFF;
                out[i * 2] = hex[v >>> 4];
                out[i * 2 + 1] = hex[v & 0x0F];
            }
            return new String(out);
        } catch (Exception e) {
            throw new IllegalStateException("MD5 hex 计算失败", e);
        }
    }
}
