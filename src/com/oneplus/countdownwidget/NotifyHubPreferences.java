package com.oneplus.countdownwidget;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 基于 SharedPreferences 持久化斯巴达 NotifyHub 转发设置（不含任何硬编码密钥）。
 */
public final class NotifyHubPreferences {

    private static final String PREF_NAME = "notifyhub_settings";
    private static final String KEY_HOOK_URL = "hook_url";
    private static final String KEY_TOKEN = "hook_token";
    private static final String KEY_TAGS = "tags";
    private static final String KEY_AUTO_FORWARD = "auto_forward";
    private static final String KEY_MEMOS_URL = "memos_url";

    private NotifyHubPreferences() {
    }

    private static SharedPreferences getPrefs(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static void save(Context context, NotifyHubConfig config) {
        getPrefs(context).edit()
                .putString(KEY_HOOK_URL, config.hookUrl)
                .putString(KEY_TOKEN, config.token)
                .putString(KEY_TAGS, config.tags)
                .putBoolean(KEY_AUTO_FORWARD, config.autoForward)
                .putString(KEY_MEMOS_URL, config.memosUrl)
                .commit();
    }

    public static NotifyHubConfig load(Context context) {
        SharedPreferences p = getPrefs(context);
        return new NotifyHubConfig(
                p.getString(KEY_HOOK_URL, NotifyHubConfig.DEFAULT_HOOK_URL),
                p.getString(KEY_TOKEN, ""),
                p.getString(KEY_TAGS, NotifyHubConfig.DEFAULT_TAGS),
                p.getBoolean(KEY_AUTO_FORWARD, true),
                p.getString(KEY_MEMOS_URL, NotifyHubConfig.DEFAULT_MEMOS_PAGE_URL)
        );
    }
}
