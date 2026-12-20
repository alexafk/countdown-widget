package com.oneplus.countdownwidget;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 基于 SharedPreferences 持久化自建 Memos 服务器及视频号解析服务设置。
 */
public final class MemosPreferences {

    private static final String PREF_NAME = "memos_settings";
    private static final String KEY_URL = "server_url";
    private static final String KEY_TOKEN = "access_token";
    private static final String KEY_VIS = "visibility";
    private static final String KEY_API_MODE = "api_mode";
    private static final String KEY_TAGS = "tags";
    private static final String KEY_AUTO_SYNC = "auto_sync";
    private static final String KEY_UPLOAD_IMAGES = "upload_images";
    private static final String KEY_SPH_PARSER_URL = "sph_parser_url";
    private static final String KEY_SPH_PARSER_TOKEN = "sph_parser_token";

    private MemosPreferences() {
    }

    private static SharedPreferences getPrefs(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static void save(Context context, MemosConfig config) {
        getPrefs(context).edit()
                .putString(KEY_URL, config.serverUrl)
                .putString(KEY_TOKEN, config.accessToken)
                .putString(KEY_VIS, config.visibility)
                .putString(KEY_API_MODE, config.apiMode)
                .putString(KEY_TAGS, config.tags)
                .putBoolean(KEY_AUTO_SYNC, config.autoSync)
                .putBoolean(KEY_UPLOAD_IMAGES, config.uploadImages)
                .putString(KEY_SPH_PARSER_URL, SphMetaParser.normalizeParseEndpoint(config.sphParserUrl))
                .putString(KEY_SPH_PARSER_TOKEN, config.sphParserToken)
                .commit();
    }

    public static MemosConfig load(Context context) {
        SharedPreferences p = getPrefs(context);
        return new MemosConfig(
                p.getString(KEY_URL, ""),
                p.getString(KEY_TOKEN, ""),
                p.getString(KEY_VIS, MemosConfig.VIS_PRIVATE),
                p.getString(KEY_API_MODE, MemosConfig.API_AUTO),
                p.getString(KEY_TAGS, MemosConfig.DEFAULT_TAGS),
                p.getBoolean(KEY_AUTO_SYNC, true),
                p.getBoolean(KEY_UPLOAD_IMAGES, true),
                p.getString(KEY_SPH_PARSER_URL, ""),
                p.getString(KEY_SPH_PARSER_TOKEN, "")
        );
    }
}
