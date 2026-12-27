package com.oneplus.countdownwidget;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.ProgressBar;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 基于 GitHub Releases 的应用内自动检查更新、下载与调起安装器工具类（零第三方依赖）。
 */
public final class AppUpdater {

    private static final String LATEST_RELEASE_API =
            "https://api.github.com/repos/alexafk/countdown-widget/releases/latest";
    private static final String PREF_NAME = "app_updater_prefs";
    private static final String KEY_LAST_AUTO_CHECK_MS = "last_auto_check_ms";
    private static final long AUTO_CHECK_INTERVAL_MS = 24 * 60 * 60_000L;
    private static final int TIMEOUT_MS = 15_000;

    private AppUpdater() {
    }

    /**
     * 启动时静默检查更新（每 24 小时最多自动检查一次，无更新或网络失败时不打扰用户）。
     */
    public static void checkAuto(Activity activity) {
        if (activity == null || activity.isFinishing()) {
            return;
        }
        SharedPreferences sp = activity.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        long lastCheck = sp.getLong(KEY_LAST_AUTO_CHECK_MS, 0L);
        long now = System.currentTimeMillis();
        if (now - lastCheck < AUTO_CHECK_INTERVAL_MS) {
            return;
        }
        sp.edit().putLong(KEY_LAST_AUTO_CHECK_MS, now).apply();
        checkInternal(activity, false);
    }

    /**
     * 用户手动点击“检查更新”按钮：忽略冷却时间并弹出明确结果提示。
     */
    public static void checkManual(Activity activity) {
        if (activity == null || activity.isFinishing()) {
            return;
        }
        Toast.makeText(activity, "正在检查 GitHub 最新版本…", Toast.LENGTH_SHORT).show();
        checkInternal(activity, true);
    }

    private static void checkInternal(final Activity activity, final boolean manual) {
        final String currentVersion = getCurrentVersionName(activity);
        new Thread(new Runnable() {
            @Override
            public void run() {
                HttpURLConnection conn = null;
                try {
                    conn = (HttpURLConnection) new URL(LATEST_RELEASE_API).openConnection();
                    conn.setRequestMethod("GET");
                    conn.setConnectTimeout(TIMEOUT_MS);
                    conn.setReadTimeout(TIMEOUT_MS);
                    conn.setRequestProperty("Accept", "application/vnd.github+json");
                    conn.setRequestProperty("User-Agent", "countdown-widget-updater/" + currentVersion);
                    int code = conn.getResponseCode();
                    if (code < 200 || code >= 300) {
                        throw new Exception("HTTP " + code);
                    }
                    String json = readUtf8(conn.getInputStream());
                    JSONObject obj = new JSONObject(json);
                    final String tagName = obj.optString("tag_name", "").trim();
                    final String notes = obj.optString("body", "").trim();
                    final String downloadUrl = findApkDownloadUrl(obj.optJSONArray("assets"));

                    if (!VersionChecker.isNewerVersion(tagName, currentVersion)) {
                        if (manual) {
                            runOnUi(activity, new Runnable() {
                                @Override
                                public void run() {
                                    Toast.makeText(activity,
                                            "当前已是最新版本（v" + currentVersion + "）",
                                            Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                        return;
                    }
                    if (downloadUrl.isEmpty()) {
                        if (manual) {
                            runOnUi(activity, new Runnable() {
                                @Override
                                public void run() {
                                    Toast.makeText(activity,
                                            "发现新版本 " + tagName + "，但未找到 APK 附件",
                                            Toast.LENGTH_LONG).show();
                                }
                            });
                        }
                        return;
                    }

                    runOnUi(activity, new Runnable() {
                        @Override
                        public void run() {
                            showUpdateDialog(activity, currentVersion, tagName, notes, downloadUrl);
                        }
                    });
                } catch (final Exception e) {
                    if (manual) {
                        runOnUi(activity, new Runnable() {
                            @Override
                            public void run() {
                                String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                                Toast.makeText(activity, "检查更新失败：" + msg, Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                } finally {
                    if (conn != null) {
                        conn.disconnect();
                    }
                }
            }
        }).start();
    }

    private static String findApkDownloadUrl(JSONArray assets) {
        if (assets == null) {
            return "";
        }
        String fallbackApkUrl = "";
        for (int i = 0; i < assets.length(); i++) {
            JSONObject a = assets.optJSONObject(i);
            if (a == null) {
                continue;
            }
            String name = a.optString("name", "").trim();
            String url = a.optString("browser_download_url", "").trim();
            if ("countdown-widget-debug.apk".equalsIgnoreCase(name) && !url.isEmpty()) {
                return url;
            }
            if (name.toLowerCase().endsWith(".apk") && !url.isEmpty() && fallbackApkUrl.isEmpty()) {
                fallbackApkUrl = url;
            }
        }
        return fallbackApkUrl;
    }

    private static void showUpdateDialog(
            final Activity activity,
            String currentVersion,
            final String tagName,
            String notes,
            final String downloadUrl) {
        StringBuilder msg = new StringBuilder();
        msg.append("当前版本：v").append(currentVersion).append("\n");
        msg.append("最新版本：").append(tagName);
        if (!notes.isEmpty()) {
            msg.append("\n\n更新内容：\n").append(notes);
        }
        new AlertDialog.Builder(activity)
                .setTitle("发现新版本")
                .setMessage(msg.toString())
                .setNegativeButton("稍后再说", null)
                .setPositiveButton("立即更新", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        startDownloadAndInstall(activity, tagName, downloadUrl);
                    }
                })
                .show();
    }

    private static void startDownloadAndInstall(
            final Activity activity, final String tagName, final String downloadUrl) {
        float density = activity.getResources().getDisplayMetrics().density;
        int pad = Math.round(20 * density);

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad, pad, pad);

        final TextView statusText = new TextView(activity);
        statusText.setText("正在连接 GitHub 下载 " + tagName + "…");
        statusText.setTextSize(14f);
        box.addView(statusText);

        final ProgressBar bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setIndeterminate(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Math.round(12 * density);
        bar.setLayoutParams(lp);
        box.addView(bar);

        final AlertDialog progressDialog = new AlertDialog.Builder(activity)
                .setTitle("正在下载更新")
                .setView(box)
                .setCancelable(false)
                .create();
        progressDialog.show();

        new Thread(new Runnable() {
            @Override
            public void run() {
                HttpURLConnection conn = null;
                File outFile = null;
                try {
                    File dir = ApkFileProvider.getUpdatesDir(activity);
                    cleanOldApks(dir);
                    outFile = new File(dir, "update-" + sanitizeName(tagName) + ".apk");

                    conn = openFollowRedirects(downloadUrl, 5);
                    int code = conn.getResponseCode();
                    if (code < 200 || code >= 300) {
                        throw new Exception("下载失败 HTTP " + code);
                    }
                    final long total = conn.getContentLengthLong();
                    long received = 0L;
                    byte[] buf = new byte[8192];
                    int n;
                    try (InputStream in = conn.getInputStream();
                         FileOutputStream fos = new FileOutputStream(outFile)) {
                        while ((n = in.read(buf)) != -1) {
                            fos.write(buf, 0, n);
                            received += n;
                            if (total > 0) {
                                final int pct = (int) Math.min(100L, (received * 100L) / total);
                                final String text = "已下载 " + pct + "%（" + (received / 1024) + " KB）";
                                runOnUi(activity, new Runnable() {
                                    @Override
                                    public void run() {
                                        bar.setIndeterminate(false);
                                        bar.setProgress(pct);
                                        statusText.setText(text);
                                    }
                                });
                            }
                        }
                        fos.flush();
                    }

                    final File readyApk = outFile;
                    runOnUi(activity, new Runnable() {
                        @Override
                        public void run() {
                            if (progressDialog.isShowing()) {
                                progressDialog.dismiss();
                            }
                            installApk(activity, readyApk);
                        }
                    });
                } catch (final Exception e) {
                    if (outFile != null && outFile.exists()) {
                        outFile.delete();
                    }
                    runOnUi(activity, new Runnable() {
                        @Override
                        public void run() {
                            if (progressDialog.isShowing()) {
                                progressDialog.dismiss();
                            }
                            String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                            Toast.makeText(activity, "更新下载失败：" + msg, Toast.LENGTH_LONG).show();
                        }
                    });
                } finally {
                    if (conn != null) {
                        conn.disconnect();
                    }
                }
            }
        }).start();
    }

    private static void installApk(Activity activity, File apkFile) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(activity, "请先允许“安装未知应用”，然后再次点击安装", Toast.LENGTH_LONG).show();
            try {
                Intent perm = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
                perm.setData(Uri.parse("package:" + activity.getPackageName()));
                activity.startActivity(perm);
            } catch (Exception ignored) {
            }
            return;
        }
        try {
            Uri uri = ApkFileProvider.getUriForFile(apkFile);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(activity, "调起系统安装器失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private static HttpURLConnection openFollowRedirects(String urlStr, int maxRedirects) throws Exception {
        String current = urlStr;
        for (int i = 0; i <= maxRedirects; i++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(30_000);
            conn.setRequestProperty("User-Agent", "countdown-widget-updater");
            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == HttpURLConnection.HTTP_SEE_OTHER
                    || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.trim().isEmpty()) {
                    throw new Exception("重定向地址为空");
                }
                current = new URL(new URL(current), loc).toString();
                continue;
            }
            return conn;
        }
        throw new Exception("重定向次数过多");
    }

    private static void cleanOldApks(File dir) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File f : files) {
            if (f.isFile() && f.getName().endsWith(".apk")) {
                f.delete();
            }
        }
    }

    private static String sanitizeName(String tag) {
        if (tag == null) {
            return "latest";
        }
        String cleaned = tag.replaceAll("[^0-9A-Za-z._-]", "_");
        return cleaned.isEmpty() ? "latest" : cleaned;
    }

    private static String getCurrentVersionName(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return info.versionName == null ? "0.0.0" : info.versionName;
        } catch (Exception e) {
            return "0.0.0";
        }
    }

    private static String readUtf8(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
        }
        in.close();
        return out.toString("UTF-8");
    }

    private static void runOnUi(final Activity activity, final Runnable r) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (!activity.isFinishing() && !activity.isDestroyed()) {
                    r.run();
                }
            }
        });
    }
}
