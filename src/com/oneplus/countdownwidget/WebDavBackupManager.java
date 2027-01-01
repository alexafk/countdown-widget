package com.oneplus.countdownwidget;

import android.content.Context;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * WebDAV 加密云备份管理器：
 * - 导出/恢复核心配置（吉利 refreshToken/deviceSN/VIN/XCHANGER 会话/车载蓝牙 + NotifyHub/Memos 配置）；
 * - 上传前本地 AES-256-GCM 加密，下载后本地解密并校验；
 * - 支持在 Token 滚动续期或重新登录时后台静默自动备份（60 秒防抖）。
 */
public final class WebDavBackupManager {

    private static final int SCHEMA_VERSION = 1;
    private static final long AUTO_BACKUP_COOLDOWN_MS = 60_000L;
    private static final AtomicBoolean UPLOADING = new AtomicBoolean(false);
    private static volatile long lastAutoBackupAtMs = 0L;

    private WebDavBackupManager() {
    }

    /**
     * 将本机核心账号与功能配置导出为 JSON 字符串（不含诊断日志与缓存列表）。
     */
    public static String exportConfigJson(Context context) {
        Context appCtx = context.getApplicationContext();
        try {
            JSONObject root = new JSONObject();
            root.put("schemaVersion", SCHEMA_VERSION);
            root.put("exportedAt", System.currentTimeMillis());

            JSONObject geely = new JSONObject();
            geely.put("phone", GeelyPreferences.getPhone(appCtx));
            geely.put("deviceSn", GeelyPreferences.getOrCreateDeviceSn(appCtx));
            geely.put("token", GeelyPreferences.getToken(appCtx));
            geely.put("refreshToken", GeelyPreferences.getRefreshToken(appCtx));
            geely.put("expireAt", GeelyPreferences.getExpireAt(appCtx));
            geely.put("userId", GeelyPreferences.getUserId(appCtx));
            geely.put("vin", GeelyPreferences.getVin(appCtx));
            geely.put("vehicleName", GeelyPreferences.getVehicleName(appCtx));
            geely.put("useXchanger", GeelyPreferences.isUseXchanger(appCtx));
            geely.put("xchangerJwt", GeelyPreferences.getXchangerJwt(appCtx));
            geely.put("xchangerUid", GeelyPreferences.getXchangerUserId(appCtx));
            geely.put("xchangerExpireAt", GeelyPreferences.getXchangerExpireAt(appCtx));
            geely.put("refreshIntervalMin", GeelyPreferences.getRefreshIntervalMinutes(appCtx));
            geely.put("carBtAddress", GeelyPreferences.getCarBtAddress(appCtx));
            geely.put("carBtName", GeelyPreferences.getCarBtName(appCtx));
            root.put("geely", geely);

            NotifyHubConfig nh = NotifyHubPreferences.load(appCtx);
            JSONObject nhObj = new JSONObject();
            nhObj.put("hookUrl", nh.hookUrl);
            nhObj.put("token", nh.token);
            nhObj.put("tags", nh.tags);
            nhObj.put("autoForward", nh.autoForward);
            nhObj.put("memosUrl", nh.memosUrl);
            root.put("notifyHub", nhObj);

            return root.toString();
        } catch (Exception e) {
            throw new IllegalStateException("导出配置 JSON 失败", e);
        }
    }

    /**
     * 解析解密后的备份摘要（用于在恢复确认弹窗中展示，不含任何 Token/密码明文）。
     */
    public static String parseBackupSummary(String plaintextJson) {
        try {
            JSONObject root = new JSONObject(plaintextJson);
            long exportedAt = root.optLong("exportedAt", 0L);
            StringBuilder sb = new StringBuilder();
            if (exportedAt > 0L) {
                SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());
                sb.append("备份时间：").append(fmt.format(new Date(exportedAt))).append("\n");
            }
            JSONObject geely = root.optJSONObject("geely");
            if (geely != null) {
                boolean hasToken = !geely.optString("refreshToken", "").trim().isEmpty();
                String carName = geely.optString("vehicleName", "吉利星愿");
                String btName = geely.optString("carBtName", "");
                sb.append("车辆配置：").append(hasToken ? ("已包含 " + carName + " 登录凭证") : "未包含登录凭证");
                if (!btName.isEmpty()) {
                    sb.append(" · 蓝牙 ").append(btName);
                }
                sb.append("\n");
            }
            JSONObject nh = root.optJSONObject("notifyHub");
            if (nh != null) {
                boolean hasHook = !nh.optString("hookUrl", "").trim().isEmpty();
                sb.append("NotifyHub：").append(hasHook ? "已包含转发与 Memos 配置" : "未配置");
            }
            return sb.toString().trim();
        } catch (Exception e) {
            return "备份文件解析成功，是否覆盖恢复本机配置？";
        }
    }

    /**
     * 将解密后的明文 JSON 恢复至本机 SharedPreferences 并刷新桌面小组件。
     */
    public static void applyConfigJson(Context context, String plaintextJson) {
        Context appCtx = context.getApplicationContext();
        try {
            JSONObject root = new JSONObject(plaintextJson);
            JSONObject geely = root.optJSONObject("geely");
            if (geely != null) {
                GeelyPreferences.restoreFullConfig(
                        appCtx,
                        geely.optString("phone", ""),
                        geely.optString("deviceSn", ""),
                        geely.optString("token", ""),
                        geely.optString("refreshToken", ""),
                        geely.optLong("expireAt", 0L),
                        geely.optString("userId", ""),
                        geely.optString("vin", ""),
                        geely.optString("vehicleName", "吉利星愿"),
                        geely.optBoolean("useXchanger", false),
                        geely.optString("xchangerJwt", ""),
                        geely.optString("xchangerUid", ""),
                        geely.optLong("xchangerExpireAt", 0L),
                        geely.optInt("refreshIntervalMin", GeelyPreferences.DEFAULT_REFRESH_MINUTES),
                        geely.optString("carBtAddress", ""),
                        geely.optString("carBtName", "")
                );
            }
            JSONObject nh = root.optJSONObject("notifyHub");
            if (nh != null) {
                NotifyHubConfig nhCfg = new NotifyHubConfig(
                        nh.optString("hookUrl", NotifyHubConfig.DEFAULT_HOOK_URL),
                        nh.optString("token", ""),
                        nh.optString("tags", NotifyHubConfig.DEFAULT_TAGS),
                        nh.optBoolean("autoForward", true),
                        nh.optString("memosUrl", NotifyHubConfig.DEFAULT_MEMOS_PAGE_URL)
                );
                NotifyHubPreferences.save(appCtx, nhCfg);
            }
            CarRangeWidgetRenderer.renderAllFromCache(appCtx);
            AlarmMonitorService.syncState(appCtx);
            ScreenRefreshMonitor.ensureRegistered(appCtx);
        } catch (Exception e) {
            throw new IllegalArgumentException("恢复配置失败：" + safeMsg(e), e);
        }
    }

    /**
     * 阻塞执行一次全量加密上传备份。
     */
    public static void uploadNowBlocking(Context context, WebDavConfig cfg) throws Exception {
        Context appCtx = context.getApplicationContext();
        if (cfg == null || !cfg.isConfigured()) {
            throw new IllegalArgumentException("请先填写完整的 WebDAV 地址、账号、密码和加密口令");
        }
        String plainJson = exportConfigJson(appCtx);
        String cipherText = BackupCrypto.encrypt(plainJson, cfg.encryptionKey);
        WebDavClient.uploadEncrypted(cfg, cipherText);
        WebDavBackupPreferences.saveBackupResult(appCtx, System.currentTimeMillis(), "上传成功");
    }

    /**
     * 阻塞下载并解密云端备份，返回明文 JSON（需用户确认后再调用 applyConfigJson）。
     */
    public static String downloadAndDecryptBlocking(Context context, WebDavConfig cfg) throws Exception {
        if (cfg == null || !cfg.isConfigured()) {
            throw new IllegalArgumentException("请先填写完整的 WebDAV 地址、账号、密码和加密口令");
        }
        String cipherText = WebDavClient.downloadEncrypted(cfg);
        return BackupCrypto.decrypt(cipherText, cfg.encryptionKey);
    }

    /**
     * 若已启用自动备份且配置完整，则在后台静默加密上传（带 60 秒防抖）。
     */
    public static void autoBackupIfEnabledAsync(Context context, final String reason) {
        final Context appCtx = context.getApplicationContext();
        final WebDavConfig cfg = WebDavBackupPreferences.load(appCtx);
        if (!cfg.autoBackup || !cfg.isConfigured()) {
            return;
        }
        long now = System.currentTimeMillis();
        if ((now - lastAutoBackupAtMs) < AUTO_BACKUP_COOLDOWN_MS) {
            return;
        }
        if (!UPLOADING.compareAndSet(false, true)) {
            return;
        }
        lastAutoBackupAtMs = now;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    uploadNowBlocking(appCtx, cfg);
                    RefreshDiagnostics.recordEvent(appCtx, "WEBDAV", "自动加密备份成功（" + reason + "）");
                } catch (Exception e) {
                    String msg = safeMsg(e);
                    WebDavBackupPreferences.saveBackupResult(appCtx, 0L, "自动备份失败：" + msg);
                    RefreshDiagnostics.recordEvent(appCtx, "WEBDAV", "自动备份失败：" + msg);
                } finally {
                    UPLOADING.set(false);
                }
            }
        }).start();
    }

    private static String safeMsg(Exception e) {
        String msg = e.getMessage();
        return (msg == null || msg.trim().isEmpty()) ? e.getClass().getSimpleName() : msg.trim();
    }
}
