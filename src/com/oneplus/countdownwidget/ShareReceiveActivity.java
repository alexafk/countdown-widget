package com.oneplus.countdownwidget;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 系统/微信分享接收入口：
 * - 接收微信转发的 聊天记录_*.zip（流式读取 聊天记录.txt，不解压图片/视频，仅提取公众号和视频号链接）
 * - 接收直接分享或浏览器打开的公众号/视频号链接与文本
 */
public class ShareReceiveActivity extends Activity {

    private static final int MAX_TXT_BYTES = 2 * 1024 * 1024; // 单个 txt 上限 2MB

    private static final class HandleResult {
        final int addedCount;
        final int foundWeChatCount;
        final boolean fromZip;

        HandleResult(int addedCount, int foundWeChatCount, boolean fromZip) {
            this.addedCount = addedCount;
            this.foundWeChatCount = foundWeChatCount;
            this.fromZip = fromZip;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setBackgroundColor(getColor(R.color.window_bg));
        int pad = Math.round(24 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);

        ProgressBar pb = new ProgressBar(this);
        TextView tip = new TextView(this);
        tip.setText("正在解析公众号与视频号链接…");
        tip.setTextSize(15f);
        tip.setTextColor(getColor(R.color.text_primary));
        tip.setPadding(0, Math.round(12 * getResources().getDisplayMetrics().density), 0, 0);
        layout.addView(pb);
        layout.addView(tip);
        setContentView(layout);

        final Intent intent = getIntent();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final HandleResult result = handleShareIntent(intent);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        String msg;
                        if (result.addedCount > 0) {
                            msg = "已提取并保存 " + result.addedCount + " 条公众号/视频号链接";
                        } else if (result.foundWeChatCount > 0) {
                            msg = "链接已存在，未重复添加";
                        } else if (result.fromZip) {
                            msg = "压缩包中未发现公众号或视频号链接（已忽略图片/视频）";
                        } else {
                            msg = "未发现公众号或视频号链接";
                        }
                        Toast.makeText(ShareReceiveActivity.this, msg, Toast.LENGTH_LONG).show();

                        Intent main = new Intent(ShareReceiveActivity.this, MainActivity.class);
                        main.putExtra(MainActivity.EXTRA_OPEN_TAB, MainActivity.TAB_SHARED);
                        main.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                        startActivity(main);
                        finish();
                    }
                });
            }
        }).start();
    }

    private HandleResult handleShareIntent(Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return new HandleResult(0, 0, false);
        }
        String action = intent.getAction();
        String mimeType = intent.getType() == null ? "" : intent.getType().toLowerCase();
        String subject = intent.getStringExtra(Intent.EXTRA_SUBJECT);
        CharSequence sharedTextCs = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        String sharedText = sharedTextCs == null ? "" : sharedTextCs.toString();

        List<SharedItem> items = new ArrayList<>();
        long now = System.currentTimeMillis();
        boolean fromZip = false;

        if (Intent.ACTION_VIEW.equals(action)) {
            Uri dataUri = intent.getData();
            if (dataUri != null) {
                String scheme = dataUri.getScheme() == null ? "" : dataUri.getScheme().toLowerCase();
                if ("http".equals(scheme) || "https".equals(scheme)) {
                    addIfWeChatLink(items, subject, dataUri.toString(), now);
                } else {
                    fromZip = true;
                    extractWeChatLinksFromZipUri(dataUri, items, now);
                }
            }
        } else if (Intent.ACTION_SEND.equals(action)) {
            Uri streamUri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (streamUri != null && isZipUri(streamUri, mimeType)) {
                fromZip = true;
                extractWeChatLinksFromZipUri(streamUri, items, now);
            } else if (!sharedText.trim().isEmpty() || (subject != null && !subject.trim().isEmpty())) {
                addIfWeChatLink(items, subject, sharedText, now);
            } else if (streamUri != null) {
                // 部分应用可能未标记 zip MIME，直接尝试按 zip 解析
                fromZip = true;
                extractWeChatLinksFromZipUri(streamUri, items, now);
            }
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            ArrayList<Uri> uris = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (uris != null) {
                for (int i = 0; i < uris.size(); i++) {
                    Uri uri = uris.get(i);
                    if (uri == null) {
                        continue;
                    }
                    if (isZipUri(uri, mimeType)) {
                        fromZip = true;
                        extractWeChatLinksFromZipUri(uri, items, now + i * 10L);
                    }
                }
            }
            if (items.isEmpty() && !sharedText.trim().isEmpty()) {
                addIfWeChatLink(items, subject, sharedText, now);
            }
        }

        int added = SharedItemStore.prependUniqueByUrl(this, items);
        if (added > 0) {
            MemosConfig memosCfg = MemosPreferences.load(this);
            if (memosCfg.isConfigured() && memosCfg.autoSync) {
                List<SharedItem> latest = SharedItemStore.loadAll(this);
                int triggered = 0;
                for (SharedItem item : latest) {
                    if (triggered >= added) {
                        break;
                    }
                    if (item.hasUrl()) {
                        MemosSyncManager.syncItemAsync(this, item, null);
                        triggered++;
                    }
                }
            }
        }
        return new HandleResult(added, items.size(), fromZip);
    }

    private void addIfWeChatLink(List<SharedItem> out, String subject, String rawText, long timestamp) {
        SharedItemParser.ParsedText parsed = SharedItemParser.parseText(subject, rawText);
        if (parsed.isWeChatLink() && !parsed.url.isEmpty()) {
            out.add(new SharedItem(
                    UUID.randomUUID().toString(),
                    parsed.type,
                    parsed.title,
                    parsed.text,
                    parsed.url,
                    "",
                    timestamp
            ));
        }
    }

    private boolean isZipUri(Uri uri, String intentMime) {
        if (intentMime.contains("zip") || intentMime.contains("octet-stream")) {
            return true;
        }
        String name = queryDisplayName(uri).toLowerCase();
        if (name.endsWith(".zip")) {
            return true;
        }
        String path = uri.getLastPathSegment();
        if (path != null && path.toLowerCase().endsWith(".zip")) {
            return true;
        }
        try {
            String resolvedMime = getContentResolver().getType(uri);
            if (resolvedMime != null && resolvedMime.toLowerCase().contains("zip")) {
                return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    /**
     * 流式读取 zip 中所有 .txt 文件（如 聊天记录.txt），跳过图片和视频等附件以节省空间与时间。
     */
    private void extractWeChatLinksFromZipUri(Uri uri, List<SharedItem> out, long baseTimestamp) {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) {
                return;
            }
            try (ZipInputStream zis = new ZipInputStream(in)) {
                ZipEntry entry;
                long offset = 0L;
                while ((entry = zis.getNextEntry()) != null) {
                    String name = entry.getName() == null ? "" : entry.getName().toLowerCase();
                    if (!entry.isDirectory() && name.endsWith(".txt")) {
                        String text = readEntryText(zis);
                        List<SharedItemParser.ParsedText> parsedList =
                                SharedItemParser.parseWeChatChatLog(text);
                        for (SharedItemParser.ParsedText p : parsedList) {
                            out.add(new SharedItem(
                                    UUID.randomUUID().toString(),
                                    p.type,
                                    p.title,
                                    p.text,
                                    p.url,
                                    "",
                                    baseTimestamp + offset++
                            ));
                        }
                    }
                    zis.closeEntry();
                }
            }
        } catch (Exception ignored) {
        }
    }

    private String readEntryText(ZipInputStream zis) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        int total = 0;
        try {
            while ((n = zis.read(buf)) != -1) {
                total += n;
                if (total > MAX_TXT_BYTES) {
                    break;
                }
                bos.write(buf, 0, n);
            }
        } catch (Exception ignored) {
        }
        return new String(bos.toByteArray(), StandardCharsets.UTF_8);
    }

    private String queryDisplayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(
                uri, new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String name = cursor.getString(idx);
                    return name == null ? "" : name;
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }
}
