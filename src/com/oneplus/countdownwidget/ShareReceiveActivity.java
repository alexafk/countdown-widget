package com.oneplus.countdownwidget;

import android.app.Activity;
import android.content.ClipData;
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
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 系统/微信分享接收入口：
 * - 统一收集 data / EXTRA_STREAM / ClipData 中的全部 URI（兼容 Android 14~15）
 * - 通过文件头魔数识别 ZIP 并流式读取所有 .txt（支持 UTF-8 与 GBK 自动回退），忽略图片/视频附件
 * - 同时解析直接分享或浏览器打开的链接与文本，并记录最近接收诊断信息
 */
public class ShareReceiveActivity extends Activity {

    private static final int MAX_TXT_BYTES = 2 * 1024 * 1024; // 单个 txt 上限 2MB

    private static final class HandleResult {
        final int addedCount;
        final int foundCount;
        final int retriggeredCount;
        final boolean fromZip;
        final String errorHint;

        HandleResult(int addedCount, int foundCount, int retriggeredCount, boolean fromZip, String errorHint) {
            this.addedCount = addedCount;
            this.foundCount = foundCount;
            this.retriggeredCount = retriggeredCount;
            this.fromZip = fromZip;
            this.errorHint = errorHint == null ? "" : errorHint;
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
                            msg = "已提取并保存 " + result.addedCount + " 条链接";
                        } else if (result.retriggeredCount > 0) {
                            msg = "链接已存在，正在重新解析无水印直链并同步到 Memos";
                        } else if (result.foundCount > 0) {
                            msg = "链接已存在，未重复添加";
                        } else if (!result.errorHint.isEmpty()) {
                            msg = "解析失败：" + result.errorHint;
                        } else if (result.fromZip) {
                            msg = "压缩包中未发现公众号或视频号链接（已忽略图片/视频）";
                        } else {
                            msg = "未发现可保存的链接";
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
            SharedItemStore.saveLastReceiveLog(this, "收到空 Intent");
            return new HandleResult(0, 0, 0, false, "空 Intent");
        }
        String action = intent.getAction();
        String mimeType = intent.getType() == null ? "" : intent.getType().toLowerCase();
        String subject = intent.getStringExtra(Intent.EXTRA_SUBJECT);
        CharSequence sharedTextCs = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        String sharedText = sharedTextCs == null ? "" : sharedTextCs.toString();

        List<SharedItem> items = new ArrayList<>();
        StringBuilder diag = new StringBuilder();
        String timeStr = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        diag.append(timeStr).append(" | ").append(shortAction(action))
                .append(" | mime=").append(mimeType.isEmpty() ? "(empty)" : mimeType);

        long now = System.currentTimeMillis();
        boolean fromZip = false;
        String firstError = "";

        // 1) 若 ACTION_VIEW 携带 http/https URL，直接按链接提取
        if (Intent.ACTION_VIEW.equals(action)) {
            Uri dataUri = intent.getData();
            if (dataUri != null) {
                String scheme = dataUri.getScheme() == null ? "" : dataUri.getScheme().toLowerCase();
                if ("http".equals(scheme) || "https".equals(scheme)) {
                    addLinksFromDirectText(items, subject, dataUri.toString(), now);
                }
            }
        }

        // 2) 收集 data / EXTRA_STREAM / ClipData 中的全部文件 URI（不再因 mime 判断而短路跳过）
        List<Uri> fileUris = collectAllUris(intent);
        diag.append(" | uris=").append(fileUris.size());
        int totalTxtCount = 0;

        for (int i = 0; i < fileUris.size(); i++) {
            Uri uri = fileUris.get(i);
            String[] errHolder = new String[1];
            int[] txtCountHolder = new int[1];
            boolean[] isZipHolder = new boolean[1];
            extractFromUri(uri, mimeType, items, now + i * 10L, isZipHolder, txtCountHolder, errHolder);
            if (isZipHolder[0]) {
                fromZip = true;
            }
            totalTxtCount += txtCountHolder[0];
            if (errHolder[0] != null && !errHolder[0].isEmpty() && firstError.isEmpty()) {
                firstError = errHolder[0];
            }
        }
        if (fromZip) {
            diag.append(" | txt=").append(totalTxtCount);
        }

        // 3) 无论是否处理了文件 URI，若 EXTRA_TEXT / EXTRA_SUBJECT 非空，再提取其中的链接
        if (!sharedText.trim().isEmpty() || (subject != null && !subject.trim().isEmpty())) {
            addLinksFromDirectText(items, subject, sharedText, now + 500L);
        }

        int added = SharedItemStore.prependUniqueByUrl(this, items);
        diag.append(" | 提取=").append(items.size()).append(" | 新增=").append(added);
        if (!firstError.isEmpty()) {
            diag.append(" | err=").append(firstError);
        }
        SharedItemStore.saveLastReceiveLog(this, diag.toString());

        int retriggered = 0;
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
        } else if (!items.isEmpty()) {
            MemosConfig memosCfg = MemosPreferences.load(this);
            if (memosCfg.isConfigured() && memosCfg.autoSync) {
                for (SharedItem candidate : items) {
                    if (SharedItemParser.TYPE_WECHAT_VIDEO.equals(candidate.type) && candidate.hasUrl()) {
                        SharedItem existing = SharedItemStore.findByUrl(this, candidate.url);
                        if (existing != null && !existing.hasVideoUrl()) {
                            MemosSyncManager.syncItemAsync(this, existing, null);
                            retriggered++;
                        }
                    }
                }
            }
        }
        return new HandleResult(added, items.size(), retriggered, fromZip, firstError);
    }

    private List<Uri> collectAllUris(Intent intent) {
        Set<String> seen = new LinkedHashSet<>();
        List<Uri> result = new ArrayList<>();

        Uri dataUri = intent.getData();
        if (dataUri != null) {
            String scheme = dataUri.getScheme() == null ? "" : dataUri.getScheme().toLowerCase();
            if (!"http".equals(scheme) && !"https".equals(scheme)) {
                addUniqueUri(result, seen, dataUri);
            }
        }

        Uri singleStream = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        addUniqueUri(result, seen, singleStream);

        ArrayList<Uri> multiStreams = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
        if (multiStreams != null) {
            for (Uri u : multiStreams) {
                addUniqueUri(result, seen, u);
            }
        }

        ClipData clipData = intent.getClipData();
        if (clipData != null) {
            for (int i = 0; i < clipData.getItemCount(); i++) {
                ClipData.Item ci = clipData.getItemAt(i);
                if (ci != null && ci.getUri() != null) {
                    Uri u = ci.getUri();
                    String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase();
                    if (!"http".equals(scheme) && !"https".equals(scheme)) {
                        addUniqueUri(result, seen, u);
                    }
                }
            }
        }
        return result;
    }

    private void addUniqueUri(List<Uri> list, Set<String> seen, Uri uri) {
        if (uri == null) {
            return;
        }
        String key = uri.toString();
        if (seen.add(key)) {
            list.add(uri);
        }
    }

    private void addLinksFromDirectText(List<SharedItem> out, String subject, String rawText, long timestamp) {
        List<SharedItemParser.ParsedText> multi = SharedItemParser.parseWeChatChatLog(rawText);
        if (!multi.isEmpty()) {
            for (int i = 0; i < multi.size(); i++) {
                SharedItemParser.ParsedText p = multi.get(i);
                out.add(new SharedItem(
                        UUID.randomUUID().toString(),
                        p.type,
                        p.title,
                        p.text,
                        p.url,
                        "",
                        timestamp + i
                ));
            }
            return;
        }
        SharedItemParser.ParsedText parsed = SharedItemParser.parseText(subject, rawText);
        if (!parsed.url.isEmpty()) {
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

    private void extractFromUri(Uri uri, String intentMime, List<SharedItem> out, long baseTimestamp,
                                boolean[] isZipOut, int[] txtCountOut, String[] errorOut) {
        byte[] header = new byte[4];
        int headerLen = 0;
        try (InputStream headIn = getContentResolver().openInputStream(uri)) {
            if (headIn == null) {
                errorOut[0] = "无法打开文件流";
                return;
            }
            while (headerLen < 4) {
                int r = headIn.read(header, headerLen, 4 - headerLen);
                if (r <= 0) {
                    break;
                }
                headerLen += r;
            }
        } catch (Exception e) {
            errorOut[0] = e.getClass().getSimpleName() + ": " + e.getMessage();
            return;
        }

        boolean looksLikeZip = isZipMagic(header, headerLen) || isZipNameOrMime(uri, intentMime);
        if (looksLikeZip) {
            isZipOut[0] = true;
            // 先按 UTF-8 读取 ZIP 目录；若遇非 UTF-8 文件名抛异常或未读到 txt，再回退 GBK 重试
            int txtCount = readZipWithCharset(uri, StandardCharsets.UTF_8, out, baseTimestamp, errorOut);
            if (txtCount <= 0) {
                try {
                    Charset gbk = Charset.forName("GBK");
                    String[] gbkErr = new String[1];
                    int gbkTxtCount = readZipWithCharset(uri, gbk, out, baseTimestamp, gbkErr);
                    if (gbkTxtCount > 0) {
                        txtCount = gbkTxtCount;
                        errorOut[0] = "";
                    } else if (errorOut[0] == null || errorOut[0].isEmpty()) {
                        errorOut[0] = gbkErr[0];
                    }
                } catch (Exception ignored) {
                }
            }
            txtCountOut[0] = txtCount;
            return;
        }

        // 非 ZIP 的文本文件（如单独分享 .txt）回退解析
        String name = queryDisplayName(uri).toLowerCase();
        String resolvedMime = "";
        try {
            String m = getContentResolver().getType(uri);
            resolvedMime = m == null ? "" : m.toLowerCase();
        } catch (Exception ignored) {
        }
        if (name.endsWith(".txt") || intentMime.startsWith("text/") || resolvedMime.startsWith("text/")) {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in != null) {
                    byte[] raw = readStreamBytes(in, MAX_TXT_BYTES);
                    String text = SharedItemParser.decodeTextBytes(raw);
                    addLinksFromDirectText(out, "", text, baseTimestamp);
                }
            } catch (Exception e) {
                errorOut[0] = e.getClass().getSimpleName() + ": " + e.getMessage();
            }
        }
    }

    private int readZipWithCharset(Uri uri, Charset entryCharset, List<SharedItem> out,
                                   long baseTimestamp, String[] errorOut) {
        int txtCount = 0;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) {
                return 0;
            }
            try (ZipInputStream zis = new ZipInputStream(in, entryCharset)) {
                ZipEntry entry;
                long offset = 0L;
                while ((entry = zis.getNextEntry()) != null) {
                    String name = entry.getName() == null ? "" : entry.getName().toLowerCase();
                    if (!entry.isDirectory() && name.endsWith(".txt")) {
                        txtCount++;
                        byte[] raw = readStreamBytes(zis, MAX_TXT_BYTES);
                        String text = SharedItemParser.decodeTextBytes(raw);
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
        } catch (Exception e) {
            errorOut[0] = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        return txtCount;
    }

    private boolean isZipMagic(byte[] h, int len) {
        if (len < 4) {
            return false;
        }
        // PK\x03\x04 或 PK\x05\x06 (空 zip)
        return h[0] == 0x50 && h[1] == 0x4B
                && ((h[2] == 0x03 && h[3] == 0x04) || (h[2] == 0x05 && h[3] == 0x06));
    }

    private boolean isZipNameOrMime(Uri uri, String intentMime) {
        if (intentMime.contains("zip")) {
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

    private byte[] readStreamBytes(InputStream is, int maxBytes) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        int total = 0;
        try {
            while ((n = is.read(buf)) != -1) {
                int toWrite = Math.min(n, maxBytes - total);
                if (toWrite > 0) {
                    bos.write(buf, 0, toWrite);
                    total += toWrite;
                }
                if (total >= maxBytes) {
                    break;
                }
            }
        } catch (Exception ignored) {
        }
        return bos.toByteArray();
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

    private String shortAction(String action) {
        if (Intent.ACTION_SEND.equals(action)) {
            return "SEND";
        }
        if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            return "SEND_MULTI";
        }
        if (Intent.ACTION_VIEW.equals(action)) {
            return "VIEW";
        }
        return action;
    }
}
