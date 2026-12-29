package com.oneplus.countdownwidget;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 使用 Android 原生 org.json 将接收到的微信分享内容持久化到 App 私有目录。
 */
public final class SharedItemStore {

    private static final String INDEX_FILE = "shared_items.json";
    private static final String MEDIA_DIR = "shared_media";
    private static final String DEBUG_PREF = "shared_receive_debug";
    private static final String KEY_LAST_LOG = "last_receive_log";
    private static final int MAX_ITEMS = 200;

    private SharedItemStore() {
    }

    public static File getMediaDir(Context context) {
        File dir = new File(context.getFilesDir(), MEDIA_DIR);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    public static synchronized List<SharedItem> loadAll(Context context) {
        List<SharedItem> items = new ArrayList<>();
        File file = new File(context.getFilesDir(), INDEX_FILE);
        if (!file.exists()) {
            return items;
        }
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            JSONArray arr = new JSONArray(new String(bos.toByteArray(), StandardCharsets.UTF_8));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                items.add(new SharedItem(
                        o.optString("id", ""),
                        o.optString("type", SharedItemParser.TYPE_TEXT),
                        o.optString("title", ""),
                        o.optString("text", ""),
                        o.optString("url", ""),
                        o.optString("filePath", ""),
                        o.optLong("createdAt", 0L),
                        o.optString("memosStatus", SharedItem.SYNC_NONE),
                        o.optString("memosMessage", ""),
                        o.optString("memosName", ""),
                        o.optString("videoUrl", "")
                ));
            }
        } catch (Exception ignored) {
        }
        return items;
    }

    public static synchronized int prependUniqueByUrl(Context context, List<SharedItem> newItems) {
        if (newItems == null || newItems.isEmpty()) {
            return 0;
        }
        List<SharedItem> existing = loadAll(context);
        List<SharedItem> added = new ArrayList<>();
        for (SharedItem candidate : newItems) {
            boolean duplicate = false;
            if (candidate.hasUrl()) {
                String candKey = SharedItemParser.normalizeWeChatUrl(candidate.url);
                for (SharedItem old : existing) {
                    if (old.hasUrl() && candKey.equals(SharedItemParser.normalizeWeChatUrl(old.url))) {
                        duplicate = true;
                        break;
                    }
                }
                if (!duplicate) {
                    for (SharedItem justAdded : added) {
                        if (justAdded.hasUrl() && candKey.equals(SharedItemParser.normalizeWeChatUrl(justAdded.url))) {
                            duplicate = true;
                            break;
                        }
                    }
                }
            }
            if (!duplicate) {
                added.add(candidate);
            }
        }
        if (added.isEmpty()) {
            return 0;
        }
        List<SharedItem> merged = new ArrayList<>(added);
        merged.addAll(existing);
        while (merged.size() > MAX_ITEMS) {
            SharedItem removed = merged.remove(merged.size() - 1);
            deleteMediaFile(removed);
        }
        saveAll(context, merged);
        return added.size();
    }

    public static synchronized void prepend(Context context, List<SharedItem> newItems) {
        if (newItems == null || newItems.isEmpty()) {
            return;
        }
        List<SharedItem> all = new ArrayList<>(newItems);
        all.addAll(loadAll(context));
        while (all.size() > MAX_ITEMS) {
            SharedItem removed = all.remove(all.size() - 1);
            deleteMediaFile(removed);
        }
        saveAll(context, all);
    }

    public static synchronized void updateSyncStatus(Context context, String id,
                                                     String status, String message, String memosName) {
        updateSyncResult(context, id, status, message, memosName, "");
    }

    public static synchronized void updateSyncResult(Context context, String id,
                                                     String status, String message,
                                                     String memosName, String videoUrl) {
        List<SharedItem> all = loadAll(context);
        boolean changed = false;
        String cleanVideoUrl = videoUrl == null ? "" : videoUrl.trim();
        for (int i = 0; i < all.size(); i++) {
            SharedItem item = all.get(i);
            if (item.id.equals(id)) {
                all.set(i, item.withSyncResult(status, message, memosName, cleanVideoUrl));
                changed = true;
                break;
            }
        }
        // 当服务端识别出同一视频号并回传相同直链时，合并移除旧的重复卡片，仅保留当前最新一条
        if (changed && !cleanVideoUrl.isEmpty()) {
            List<SharedItem> deduped = new ArrayList<>(all.size());
            for (SharedItem item : all) {
                if (!item.id.equals(id) && cleanVideoUrl.equals(item.videoUrl == null ? "" : item.videoUrl.trim())) {
                    deleteMediaFile(item);
                    continue;
                }
                deduped.add(item);
            }
            all = deduped;
        }
        if (changed) {
            saveAll(context, all);
        }
    }

    public static synchronized SharedItem findByUrl(Context context, String url) {
        if (url == null || url.trim().isEmpty()) {
            return null;
        }
        String target = SharedItemParser.normalizeWeChatUrl(url);
        for (SharedItem item : loadAll(context)) {
            if (item.hasUrl() && target.equals(SharedItemParser.normalizeWeChatUrl(item.url))) {
                return item;
            }
        }
        return null;
    }

    public static synchronized void deleteById(Context context, String id) {
        List<SharedItem> all = loadAll(context);
        List<SharedItem> kept = new ArrayList<>();
        for (SharedItem item : all) {
            if (item.id.equals(id)) {
                deleteMediaFile(item);
            } else {
                kept.add(item);
            }
        }
        saveAll(context, kept);
    }

    public static synchronized void clearAll(Context context) {
        List<SharedItem> all = loadAll(context);
        for (SharedItem item : all) {
            deleteMediaFile(item);
        }
        saveAll(context, new ArrayList<SharedItem>());
    }

    private static void deleteMediaFile(SharedItem item) {
        if (item.filePath != null && !item.filePath.isEmpty()) {
            File f = new File(item.filePath);
            if (f.exists()) {
                f.delete();
            }
        }
    }

    public static void saveLastReceiveLog(Context context, String log) {
        SharedPreferences sp = context.getSharedPreferences(DEBUG_PREF, Context.MODE_PRIVATE);
        sp.edit().putString(KEY_LAST_LOG, log == null ? "" : log).apply();
    }

    public static String loadLastReceiveLog(Context context) {
        SharedPreferences sp = context.getSharedPreferences(DEBUG_PREF, Context.MODE_PRIVATE);
        return sp.getString(KEY_LAST_LOG, "");
    }

    private static void saveAll(Context context, List<SharedItem> items) {
        JSONArray arr = new JSONArray();
        try {
            for (SharedItem item : items) {
                JSONObject o = new JSONObject();
                o.put("id", item.id);
                o.put("type", item.type);
                o.put("title", item.title);
                o.put("text", item.text);
                o.put("url", item.url);
                o.put("filePath", item.filePath);
                o.put("createdAt", item.createdAt);
                o.put("memosStatus", item.memosStatus);
                o.put("memosMessage", item.memosMessage);
                o.put("memosName", item.memosName);
                o.put("videoUrl", item.videoUrl);
                arr.put(o);
            }
            byte[] data = arr.toString().getBytes(StandardCharsets.UTF_8);
            File file = new File(context.getFilesDir(), INDEX_FILE);
            File tmp = new File(context.getFilesDir(), INDEX_FILE + ".tmp");
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(data);
                fos.getFD().sync();
            }
            if (!tmp.renameTo(file)) {
                if (file.exists()) {
                    file.delete();
                }
                if (!tmp.renameTo(file)) {
                    try (FileOutputStream fos = new FileOutputStream(file, false)) {
                        fos.write(data);
                        fos.getFD().sync();
                    }
                    tmp.delete();
                }
            }
        } catch (Exception ignored) {
        }
    }
}
