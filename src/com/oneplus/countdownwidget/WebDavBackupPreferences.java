package com.oneplus.countdownwidget;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * WebDAV 加密云备份配置本地持久化（密码与加密口令仅存手机私有存储，绝不硬编码进仓库）。
 */
public final class WebDavBackupPreferences {

    private static final String PREF_NAME = "webdav_backup_prefs";

    private static final String KEY_URL = "url";
    private static final String KEY_USERNAME = "username";
    private static final String KEY_PASSWORD = "password";
    private static final String KEY_ENC_KEY = "enc_key";
    private static final String KEY_AUTO_BACKUP = "auto_backup";
    private static final String KEY_LAST_BACKUP_AT = "last_backup_at";
    private static final String KEY_LAST_STATUS = "last_status";

    private WebDavBackupPreferences() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static WebDavConfig load(Context context) {
        SharedPreferences sp = prefs(context);
        return new WebDavConfig(
                sp.getString(KEY_URL, WebDavConfig.DEFAULT_BASE_URL),
                sp.getString(KEY_USERNAME, ""),
                sp.getString(KEY_PASSWORD, ""),
                sp.getString(KEY_ENC_KEY, ""),
                sp.getBoolean(KEY_AUTO_BACKUP, true)
        );
    }

    public static void save(Context context, WebDavConfig config) {
        prefs(context).edit()
                .putString(KEY_URL, config.rawUrl)
                .putString(KEY_USERNAME, config.username)
                .putString(KEY_PASSWORD, config.password)
                .putString(KEY_ENC_KEY, config.encryptionKey)
                .putBoolean(KEY_AUTO_BACKUP, config.autoBackup)
                .apply();
    }

    public static void saveBackupResult(Context context, long atMillis, String status) {
        SharedPreferences.Editor ed = prefs(context).edit()
                .putString(KEY_LAST_STATUS, status == null ? "" : status);
        if (atMillis > 0L) {
            ed.putLong(KEY_LAST_BACKUP_AT, atMillis);
        }
        ed.apply();
    }

    public static long getLastBackupAt(Context context) {
        return prefs(context).getLong(KEY_LAST_BACKUP_AT, 0L);
    }

    public static String getLastStatus(Context context) {
        return prefs(context).getString(KEY_LAST_STATUS, "");
    }
}
