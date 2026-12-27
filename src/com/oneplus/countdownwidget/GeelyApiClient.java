package com.oneplus.countdownwidget;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.UUID;
import java.util.zip.GZIPInputStream;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * 吉利银河/星愿只读 API 客户端（零第三方依赖）。
 * 仅封装登录鉴权（极验 V4 校验 / 短信验证码 / Token 滚动刷新）及车辆状态查询，不含任何控车指令。
 */
public final class GeelyApiClient {

    public static final String GEETEST_CAPTCHA_ID = "2baef8ee692c27f1c8a0632e560242d7";
    public static final String GEETEST_BASE_URL = "https://captcha4.geely.com/";

    private static final String HOST_USER = "galaxy-user-api.geely.com";
    private static final String HOST_VC = "galaxy-vc.geely.com";

    private static final String APP_KEY_USER = "204179735";
    private static final String APP_SECRET_USER = "UhmsX3xStU4vrGHGYtqEXahtkYuQncMf";

    private static final String APP_KEY_USER_IOS = "204925390";
    private static final String APP_SECRET_USER_IOS = "bVy52qsT6U5ElPOZN4vTkhnMdzedMjx6";

    private static final String APP_KEY_VC = "204373120";
    private static final String APP_SECRET_VC = "XfH7OiOe07vorWwvGQdCqh6quYda9yGW";

    private static final String APP_VERSION = "1.56.1";
    private static final String DEVICE_MODEL = "HomeAssistant";
    private static final int TIMEOUT_MS = 15000;

    /**
     * 登录/刷新结果。
     */
    public static final class TokenResult {
        public final String token;
        public final String refreshToken;
        public final long expireAtMillis;
        public final String userId;

        public TokenResult(String token, String refreshToken, long expireAtMillis) {
            this(token, refreshToken, expireAtMillis, "");
        }

        public TokenResult(String token, String refreshToken, long expireAtMillis, String userId) {
            this.token = token;
            this.refreshToken = refreshToken;
            this.expireAtMillis = expireAtMillis;
            this.userId = userId == null ? "" : userId;
        }
    }

    /**
     * 车辆基本信息。
     */
    public static final class VehicleInfo {
        public final String vin;
        public final String name;

        public VehicleInfo(String vin, String name) {
            this.vin = vin;
            this.name = name;
        }
    }

    /**
     * 吉利 API 异常。
     */
    public static final class GeelyApiException extends IOException {
        public final String code;

        public GeelyApiException(String message) {
            super(message);
            this.code = "";
        }

        public GeelyApiException(String code, String message) {
            super(message);
            this.code = code == null ? "" : code;
        }

        public boolean isAuthError() {
            return "401".equals(code) || "403".equals(code)
                    || "A00004".equals(code) || "A00005".equals(code);
        }
    }

    private GeelyApiClient() {
    }

    /**
     * 调用吉利后端校验极验 V4 验证码结果，返回 certifyId。
     */
    public static String validateGeetest(
            String deviceSn,
            String lotNumber,
            String captchaOutput,
            String passToken,
            String genTime) throws IOException {
        String path = "/api/v1/security/geeTestV4/validate";
        String url = "https://" + HOST_USER + path;
        JSONObject bodyObj = new JSONObject();
        try {
            bodyObj.put("lotNumber", lotNumber);
            bodyObj.put("captchaOutput", captchaOutput);
            bodyObj.put("passToken", passToken);
            bodyObj.put("genTime", genTime);
            bodyObj.put("captchaId", GEETEST_CAPTCHA_ID);
        } catch (Exception e) {
            throw new GeelyApiException("构造极验请求失败");
        }
        String body = bodyObj.toString();
        String respText = executePost(url, path, body, APP_KEY_USER, APP_SECRET_USER, deviceSn, "");
        JSONObject root = parseBusinessOk(respText, "验证码校验失败");
        JSONObject data = root.optJSONObject("data");
        if (data != null) {
            String certifyId = data.optString("certifyId", "").trim();
            if (!certifyId.isEmpty()) {
                return certifyId;
            }
        }
        return lotNumber;
    }

    /**
     * 发送短信登录验证码。
     */
    public static void sendSmsCode(String deviceSn, String phone, String certifyId) throws IOException {
        String path = "/api/v1/login/sendSms";
        String url = "https://" + HOST_USER + path;
        JSONObject bodyObj = new JSONObject();
        try {
            bodyObj.put("mobile", phone);
            bodyObj.put("certifyId", certifyId);
        } catch (Exception e) {
            throw new GeelyApiException("构造短信请求失败");
        }
        String respText = executePost(url, path, bodyObj.toString(), APP_KEY_USER, APP_SECRET_USER, deviceSn, "");
        parseBusinessOk(respText, "发送验证码失败");
    }

    /**
     * 使用手机号 + 短信验证码登录。
     * 主通道对齐吉利银河官方 1.56.1 Android 契约（URL 仅带 mobile/verificationCode、空 body、设备与 certifyId 放 Header）；
     * 若主通道返回 fail 或系统繁忙，自动回退尝试 iOS 通道（evse-hub-ha/sms_auth.py）。
     */
    public static TokenResult smsLogin(
            String deviceSn, String phone, String smsCode, String certifyId) throws IOException {
        String deviceId = GeelyFormatter.md5Hex(deviceSn);
        String hwId = deviceSn.length() >= 16 ? deviceSn.substring(0, 16) : deviceSn;
        String path = "/api/v1/login/mobileCodeLogin?mobile=" + encode(phone)
                + "&verificationCode=" + encode(smsCode);
        String url = "https://" + HOST_USER + path;

        Map<String, String> extraHeaders = new HashMap<>();
        extraHeaders.put("deviceId", deviceId);
        extraHeaders.put("deviceModel", DEVICE_MODEL);
        extraHeaders.put("deviceType", "android");
        extraHeaders.put("hardwareDeviceId", hwId);
        extraHeaders.put("certifyId", certifyId == null ? "" : certifyId);
        extraHeaders.put("gl_user_id", "");

        try {
            String respText = executePost(url, path, "", APP_KEY_USER, APP_SECRET_USER, deviceSn, "", extraHeaders);
            JSONObject root = parseBusinessOk(respText, "短信登录失败");
            return extractTokenResult(root, "");
        } catch (GeelyApiException firstErr) {
            if (!"fail".equalsIgnoreCase(firstErr.code)
                    && (firstErr.getMessage() == null || !firstErr.getMessage().contains("系统繁忙"))) {
                throw firstErr;
            }
            // 回退尝试 iOS 通道（204925390）
            Map<String, String> iosExtra = new HashMap<>();
            iosExtra.put("deviceSN", deviceSn);
            iosExtra.put("hardwareDeviceId", hwId);
            iosExtra.put("deviceId", deviceId);
            iosExtra.put("certifyId", certifyId == null ? "" : certifyId);
            String respText = executeIosGalaxyPost(path, "", iosExtra);
            JSONObject root = parseBusinessOk(respText, "短信登录失败");
            return extractTokenResult(root, "");
        }
    }

    /**
     * 使用 refreshToken 滚动刷新 accessToken。
     */
    public static TokenResult refreshAccessToken(
            String deviceSn, String refreshToken, String currentToken) throws IOException {
        String path = "/api/v1/login/refresh?refreshToken=" + encode(refreshToken);
        String url = "https://" + HOST_USER + path;
        String respText = executeGet(url, path, APP_KEY_USER, APP_SECRET_USER, deviceSn, currentToken);
        JSONObject root = parseBusinessOk(respText, "刷新登录凭证失败");
        return extractTokenResult(root, refreshToken);
    }

    /**
     * 获取当前账号名下（含已接收车辆分享）的第一辆车信息。
     */
    public static VehicleInfo getPrimaryVehicle(String deviceSn, String token) throws IOException {
        String path = "/vc/app/v1/vehicle/control/myList";
        String url = "https://" + HOST_VC + path;
        String respText = executePost(url, path, "{}", APP_KEY_VC, APP_SECRET_VC, deviceSn, token);
        JSONObject root = parseBusinessOk(respText, "获取车辆列表失败");
        JSONArray list = root.optJSONArray("data");
        if (list == null || list.length() == 0) {
            throw new GeelyApiException("未找到绑定或分享的车辆");
        }
        JSONObject car = list.optJSONObject(0);
        if (car == null) {
            throw new GeelyApiException("车辆数据格式异常");
        }
        String vin = car.optString("vin", "").trim();
        if (vin.isEmpty()) {
            throw new GeelyApiException("车辆信息缺少 VIN");
        }
        String name = firstNonEmpty(
                car.optString("vehicleModelName", ""),
                car.optString("seriesName", ""),
                car.optString("modelName", ""),
                car.optString("nickName", ""),
                "吉利星愿"
        );
        return new VehicleInfo(vin, name);
    }

    /**
     * 查询指定 VIN 的实时车辆状态（只读）。
     */
    public static GeelyFormatter.VehicleStatus getVehicleStatus(
            String deviceSn, String token, String vin) throws IOException {
        return getVehicleStatus(deviceSn, token, vin, "");
    }

    /**
     * 查询指定 VIN 的实时车辆状态（只读，支持传入 1.56.1 所需的 openUserId）。
     */
    public static GeelyFormatter.VehicleStatus getVehicleStatus(
            String deviceSn, String token, String vin, String openUserId) throws IOException {
        String path = "/vc/app/v1/vehicle/control/status";
        String url = "https://" + HOST_VC + path;
        JSONObject bodyObj = new JSONObject();
        try {
            bodyObj.put("clientType", 2);
            bodyObj.put("statusType", "local");
            JSONArray types = new JSONArray();
            types.put("all");
            bodyObj.put("dataTypeList", types);
            bodyObj.put("vin", vin);
            if (openUserId != null && !openUserId.trim().isEmpty()) {
                bodyObj.put("openUserId", openUserId.trim());
            }
        } catch (Exception e) {
            throw new GeelyApiException("构造状态查询请求失败");
        }
        String respText = executePost(url, path, bodyObj.toString(), APP_KEY_VC, APP_SECRET_VC, deviceSn, token);
        JSONObject root = parseBusinessOk(respText, "获取车辆状态失败");
        JSONObject data = root.optJSONObject("data");
        if (data == null) {
            throw new GeelyApiException("车辆状态返回为空");
        }

        JSONObject basic = data.optJSONObject("basicVehicleStatus");
        JSONObject battery = data.optJSONObject("vehicleBatteryStatus");
        JSONObject env = data.optJSONObject("vehicleEnvironmentStatus");

        int rangeKm = readOptionalInt(basic, "distanceToEmptyOnBatteryOnly");
        int odometerKm = readOptionalInt(basic, "odometer");
        int batteryPercent = readOptionalInt(battery, "chargeLevel");
        int minutesToFull = readOptionalInt(battery, "timeToFullyCharged");
        if (minutesToFull < 0) {
            minutesToFull = 0;
        }
        double interiorTemp = readOptionalDouble(env, "interiorTemp");
        double exteriorTemp = readOptionalDouble(env, "exteriorTemp");

        return new GeelyFormatter.VehicleStatus(
                rangeKm, batteryPercent, minutesToFull, odometerKm,
                interiorTemp, exteriorTemp, System.currentTimeMillis()
        );
    }

    private static TokenResult extractTokenResult(JSONObject root, String fallbackRefreshToken) throws GeelyApiException {
        JSONObject data = root.optJSONObject("data");
        JSONObject dto = data != null ? data.optJSONObject("centerTokenDto") : null;
        if (dto == null) {
            throw new GeelyApiException("响应缺少 centerTokenDto");
        }
        String token = dto.optString("token", "").trim();
        String newRefresh = dto.optString("refreshToken", "").trim();
        if (newRefresh.isEmpty()) {
            newRefresh = fallbackRefreshToken == null ? "" : fallbackRefreshToken;
        }
        if (token.isEmpty()) {
            throw new GeelyApiException("响应缺少 access token");
        }
        long expireAt = dto.optLong("expireAt", 0L);
        if (expireAt <= 0L) {
            expireAt = System.currentTimeMillis() + 5400_000L;
        }
        String userId = "";
        JSONObject userDto = data.optJSONObject("centerUserInfoDto");
        if (userDto != null) {
            userId = userDto.optString("id", "").trim();
        }
        return new TokenResult(token, newRefresh, expireAt, userId);
    }

    private static JSONObject parseBusinessOk(String respText, String fallbackMsg) throws GeelyApiException {
        try {
            JSONObject root = new JSONObject(respText);
            String code = root.optString("code", "");
            if ("success".equalsIgnoreCase(code) || "0".equals(code)) {
                return root;
            }
            String msg = firstNonEmpty(root.optString("msg", ""), root.optString("message", ""), fallbackMsg);
            throw new GeelyApiException(code, msg + (code.isEmpty() ? "" : " (" + code + ")"));
        } catch (GeelyApiException e) {
            throw e;
        } catch (Exception e) {
            throw new GeelyApiException(fallbackMsg + "：响应解析失败");
        }
    }

    private static String executeGet(
            String urlStr, String path, String appKey, String appSecret,
            String deviceSn, String token) throws IOException {
        String[] dt = GeelyFormatter.formatDateAndTimestamp(System.currentTimeMillis());
        String date = dt[0];
        String timestamp = dt[1];
        String nonce = UUID.randomUUID().toString();
        String accept = "application/json; charset=utf-8";
        String contentType = "application/x-www-form-urlencoded; charset=utf-8";
        String sig = GeelyFormatter.calculateSignature(
                "GET", accept, "", contentType, date, null, appKey, nonce, timestamp, path, appSecret);

        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(TIMEOUT_MS);
        conn.setReadTimeout(TIMEOUT_MS);
        conn.setRequestProperty("date", date);
        conn.setRequestProperty("x-ca-signature", sig);
        conn.setRequestProperty("x-ca-nonce", nonce);
        conn.setRequestProperty("x-ca-key", appKey);
        conn.setRequestProperty("ca_version", "1");
        conn.setRequestProperty("accept", accept);
        conn.setRequestProperty("x-ca-timestamp", timestamp);
        conn.setRequestProperty("content-type", contentType);
        conn.setRequestProperty("user-agent", "ALIYUN-ANDROID-UA");
        conn.setRequestProperty("deviceSN", deviceSn);
        conn.setRequestProperty("txCookie", "");
        conn.setRequestProperty("appId", "galaxy-app");
        conn.setRequestProperty("appVersion", APP_VERSION);
        conn.setRequestProperty("platform", "Android");
        conn.setRequestProperty("Cache-Control", "no-cache");
        conn.setRequestProperty("Accept-Encoding", "gzip");
        if (APP_KEY_USER.equals(appKey)) {
            conn.setRequestProperty("usetoken", "true");
            conn.setRequestProperty("host", HOST_USER);
            conn.setRequestProperty("tenantId", "569001701001");
            conn.setRequestProperty("svcsid", "");
            conn.setRequestProperty("x-ca-signature-headers", "x-ca-key,x-ca-nonce,x-ca-timestamp");
            conn.setRequestProperty("gl_dev_id", deviceSn);
            conn.setRequestProperty("gl_dev_model", DEVICE_MODEL);
            conn.setRequestProperty("gl_dev_brand", DEVICE_MODEL);
            conn.setRequestProperty("gl_dev_platform", "android");
            conn.setRequestProperty("gl_app_version", APP_VERSION);
            conn.setRequestProperty("gl_os_version", "33");
            conn.setRequestProperty("gl_app_build", "146000098");
        } else {
            conn.setRequestProperty("usetoken", "1");
            conn.setRequestProperty("x-ca-signature-headers", "x-ca-nonce,x-ca-timestamp,x-ca-key");
            conn.setRequestProperty("x-refresh-token", "true");
        }
        if (token != null && !token.isEmpty()) {
            conn.setRequestProperty("token", token);
        }
        return readResponse(conn);
    }

    private static String executePost(
            String urlStr, String path, String body, String appKey, String appSecret,
            String deviceSn, String token) throws IOException {
        return executePost(urlStr, path, body, appKey, appSecret, deviceSn, token, null);
    }

    private static String executePost(
            String urlStr, String path, String body, String appKey, String appSecret,
            String deviceSn, String token, Map<String, String> extraHeaders) throws IOException {
        String safeBody = body == null ? "" : body;
        String[] dt = GeelyFormatter.formatDateAndTimestamp(System.currentTimeMillis());
        String date = dt[0];
        String timestamp = dt[1];
        String nonce = UUID.randomUUID().toString();
        String accept = "application/json; charset=utf-8";
        String contentType = "application/json; charset=utf-8";
        String contentMd5 = GeelyFormatter.calculateContentMd5(safeBody);
        String appCode = APP_KEY_VC.equals(appKey) ? "usp-gateway-code" : null;
        String sigHeaders;
        if (APP_KEY_VC.equals(appKey)) {
            sigHeaders = "x-ca-appcode,x-ca-nonce,x-ca-timestamp,x-ca-key";
        } else if (APP_KEY_USER.equals(appKey)) {
            sigHeaders = "x-ca-key,x-ca-nonce,x-ca-timestamp";
        } else {
            sigHeaders = "x-ca-nonce,x-ca-key,x-ca-timestamp";
        }
        String sig = GeelyFormatter.calculateSignature(
                "POST", accept, contentMd5, contentType, date, appCode, appKey, nonce, timestamp, path, appSecret);

        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(TIMEOUT_MS);
        conn.setReadTimeout(TIMEOUT_MS);
        conn.setRequestProperty("date", date);
        conn.setRequestProperty("x-ca-signature", sig);
        conn.setRequestProperty("x-ca-appcode", appCode != null ? appCode : "SWGeelyCode");
        conn.setRequestProperty("x-ca-nonce", nonce);
        conn.setRequestProperty("x-ca-key", appKey);
        conn.setRequestProperty("ca_version", "1");
        conn.setRequestProperty("accept", accept);
        conn.setRequestProperty("content-md5", contentMd5);
        conn.setRequestProperty("x-ca-timestamp", timestamp);
        conn.setRequestProperty("x-ca-signature-headers", sigHeaders);
        conn.setRequestProperty("user-agent", "ALIYUN-ANDROID-UA");
        conn.setRequestProperty("deviceSN", deviceSn);
        conn.setRequestProperty("txCookie", "");
        conn.setRequestProperty("appId", "galaxy-app");
        conn.setRequestProperty("appVersion", APP_VERSION);
        conn.setRequestProperty("platform", "Android");
        conn.setRequestProperty("Cache-Control", "no-cache");
        conn.setRequestProperty("sweet_security_info", "{\"appVersion\":\"" + APP_VERSION + "\",\"platform\":\"android\"}");
        conn.setRequestProperty("methodtype", "6");
        conn.setRequestProperty("contenttype", "application/json");
        conn.setRequestProperty("Content-Type", contentType);
        conn.setRequestProperty("Accept-Encoding", "gzip");
        if (APP_KEY_USER.equals(appKey)) {
            conn.setRequestProperty("usetoken", "true");
            conn.setRequestProperty("host", HOST_USER);
            conn.setRequestProperty("tenantId", "569001701001");
            conn.setRequestProperty("svcsid", "");
            conn.setRequestProperty("gl_dev_id", deviceSn);
            conn.setRequestProperty("gl_dev_model", DEVICE_MODEL);
            conn.setRequestProperty("gl_dev_brand", DEVICE_MODEL);
            conn.setRequestProperty("gl_dev_platform", "android");
            conn.setRequestProperty("gl_app_version", APP_VERSION);
            conn.setRequestProperty("gl_os_version", "33");
            conn.setRequestProperty("gl_app_build", "146000098");
        } else {
            conn.setRequestProperty("usetoken", "1");
            conn.setRequestProperty("x-refresh-token", "true");
            conn.setRequestProperty("host", HOST_VC);
        }
        if (token != null && !token.isEmpty()) {
            conn.setRequestProperty("token", token);
        }
        if (extraHeaders != null) {
            for (Map.Entry<String, String> entry : extraHeaders.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    conn.setRequestProperty(entry.getKey(), entry.getValue());
                }
            }
        }

        byte[] payload = safeBody.getBytes(StandardCharsets.UTF_8);
        conn.setFixedLengthStreamingMode(payload.length);
        try (OutputStream os = conn.getOutputStream()) {
            if (payload.length > 0) {
                os.write(payload);
            }
            os.flush();
        }
        return readResponse(conn);
    }

    /**
     * iOS 通道 POST 请求（对齐 evse-hub-ha/sms_auth.py），仅用作 mobileCodeLogin 兜底。
     */
    private static String executeIosGalaxyPost(
            String path, String body, Map<String, String> extraHeaders) throws IOException {
        String safeBody = body == null ? "" : body;
        String nonce = UUID.randomUUID().toString().toUpperCase(Locale.US);
        String timestamp = Long.toString(System.currentTimeMillis());
        SimpleDateFormat sdf = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT+8'", Locale.US);
        sdf.setTimeZone(TimeZone.getTimeZone("GMT+8"));
        String date = sdf.format(new Date());
        String accept = "application/json";
        String contentType = "application/json; charset=UTF-8";
        String contentMd5 = safeBody.isEmpty()
                ? "1B2M2Y8AsgTpgAmY7PhCfg=="
                : GeelyFormatter.calculateContentMd5(safeBody);
        String sigHeaders = "X-Ca-Key,X-Ca-Nonce,X-Ca-Signature-Method,X-Ca-Timestamp,X-Ca-Version,gl_user_id";
        String stringToSign = "POST\n" + accept + "\n" + contentMd5 + "\n" + contentType + "\n" + date + "\n"
                + "X-Ca-Key:" + APP_KEY_USER_IOS + "\n"
                + "X-Ca-Nonce:" + nonce + "\n"
                + "X-Ca-Signature-Method:HmacSHA256\n"
                + "X-Ca-Timestamp:" + timestamp + "\n"
                + "X-Ca-Version:1\n"
                + "gl_user_id:\n"
                + path;
        String sig;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(APP_SECRET_USER_IOS.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            sig = Base64.getEncoder().encodeToString(mac.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new GeelyApiException("iOS 通道签名计算失败");
        }

        HttpURLConnection conn = (HttpURLConnection) new URL("https://" + HOST_USER + path).openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(TIMEOUT_MS);
        conn.setReadTimeout(TIMEOUT_MS);
        conn.setRequestProperty("Host", HOST_USER);
        conn.setRequestProperty("User-Agent", "CA_iOS_SDK_2.0");
        conn.setRequestProperty("Accept", accept);
        conn.setRequestProperty("Content-Type", contentType);
        conn.setRequestProperty("Date", date);
        conn.setRequestProperty("Content-MD5", contentMd5);
        conn.setRequestProperty("X-Ca-Key", APP_KEY_USER_IOS);
        conn.setRequestProperty("X-Ca-Nonce", nonce);
        conn.setRequestProperty("X-Ca-Signature-Method", "HmacSHA256");
        conn.setRequestProperty("X-Ca-Timestamp", timestamp);
        conn.setRequestProperty("X-Ca-Version", "1");
        conn.setRequestProperty("gl_user_id", "");
        conn.setRequestProperty("X-Ca-Signature", sig);
        conn.setRequestProperty("X-Ca-Signature-Headers", sigHeaders);
        conn.setRequestProperty("appId", "galaxy-app");
        conn.setRequestProperty("appVersion", "1.53.0");
        conn.setRequestProperty("gl_app_version", "1.53.0");
        conn.setRequestProperty("gl_app_build", "15300087");
        conn.setRequestProperty("platform", "IOS");
        conn.setRequestProperty("deviceType", "IOS");
        conn.setRequestProperty("gl_dev_platform", "iOS");
        conn.setRequestProperty("gl_dev_brand", "Apple");
        conn.setRequestProperty("gl_dev_model", "iPhone 14 Pro");
        conn.setRequestProperty("gl_os_version", "26.5");
        conn.setRequestProperty("tenantId", "569001701001");
        conn.setRequestProperty("Accept-Language", "zh-CN,zh-Hans;q=0.9");
        conn.setRequestProperty("Accept-Encoding", "gzip");
        if (extraHeaders != null) {
            for (Map.Entry<String, String> entry : extraHeaders.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    conn.setRequestProperty(entry.getKey(), entry.getValue());
                }
            }
        }

        byte[] payload = safeBody.getBytes(StandardCharsets.UTF_8);
        conn.setFixedLengthStreamingMode(payload.length);
        try (OutputStream os = conn.getOutputStream()) {
            if (payload.length > 0) {
                os.write(payload);
            }
            os.flush();
        }
        return readResponse(conn);
    }

    private static String readResponse(HttpURLConnection conn) throws IOException {
        try {
            int code = conn.getResponseCode();
            InputStream raw = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
            if (raw == null) {
                throw new GeelyApiException("HTTP " + code + " 空响应");
            }
            String encoding = conn.getContentEncoding();
            InputStream in = (encoding != null && encoding.toLowerCase().contains("gzip"))
                    ? new GZIPInputStream(raw)
                    : raw;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            in.close();
            String text = out.toString("UTF-8");
            if (code < 200 || code >= 300) {
                throw new GeelyApiException("HTTP " + code);
            }
            return text;
        } finally {
            conn.disconnect();
        }
    }

    private static int readOptionalInt(JSONObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.isNull(key)) {
            return GeelyFormatter.UNKNOWN_INT;
        }
        try {
            Object v = obj.get(key);
            if (v instanceof Number) {
                return (int) Math.round(((Number) v).doubleValue());
            }
            String s = v.toString().trim();
            if (s.isEmpty()) {
                return GeelyFormatter.UNKNOWN_INT;
            }
            return (int) Math.round(Double.parseDouble(s));
        } catch (Exception e) {
            return GeelyFormatter.UNKNOWN_INT;
        }
    }

    private static double readOptionalDouble(JSONObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.isNull(key)) {
            return GeelyFormatter.UNKNOWN_TEMP;
        }
        try {
            Object v = obj.get(key);
            if (v instanceof Number) {
                return ((Number) v).doubleValue();
            }
            String s = v.toString().trim();
            return s.isEmpty() ? GeelyFormatter.UNKNOWN_TEMP : Double.parseDouble(s);
        } catch (Exception e) {
            return GeelyFormatter.UNKNOWN_TEMP;
        }
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value == null ? "" : value, "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    private static String firstNonEmpty(String... values) {
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) {
                return v.trim();
            }
        }
        return "";
    }
}
