package com.oneplus.countdownwidget;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.webkit.MimeTypeMap;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 系统分享接收入口：处理微信/其他应用通过 ACTION_SEND / ACTION_SEND_MULTIPLE 转发来的
 * 公众号链接、视频号链接、网页链接、文本、图片及视频，并自动保存到 App 私有目录。
 */
public class ShareReceiveActivity extends Activity {

    private static final long MAX_MEDIA_BYTES = 200L * 1024L * 1024L;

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
        tip.setText("正在保存到 B倒计时…");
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
                final int savedCount = handleShareIntent(intent);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (savedCount > 0) {
                            Toast.makeText(ShareReceiveActivity.this,
                                    "已保存 " + savedCount + " 条转发内容", Toast.LENGTH_SHORT).show();
                            Intent main = new Intent(ShareReceiveActivity.this, MainActivity.class);
                            main.putExtra(MainActivity.EXTRA_OPEN_TAB, MainActivity.TAB_SHARED);
                            main.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                            startActivity(main);
                        } else {
                            Toast.makeText(ShareReceiveActivity.this,
                                    "未识别到可保存的内容", Toast.LENGTH_SHORT).show();
                        }
                        finish();
                    }
                });
            }
        }).start();
    }

    private int handleShareIntent(Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return 0;
        }
        String action = intent.getAction();
        String mimeType = intent.getType() == null ? "" : intent.getType().toLowerCase();
        String subject = intent.getStringExtra(Intent.EXTRA_SUBJECT);
        CharSequence sharedTextCs = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        String sharedText = sharedTextCs == null ? "" : sharedTextCs.toString();

        List<SharedItem> items = new ArrayList<>();
        long now = System.currentTimeMillis();

        if (Intent.ACTION_VIEW.equals(action)) {
            String dataUrl = intent.getDataString();
            if (dataUrl != null && !dataUrl.trim().isEmpty()) {
                items.add(createTextItem(subject, dataUrl, now));
            }
        } else if (Intent.ACTION_SEND.equals(action)) {
            Uri streamUri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (streamUri != null) {
                SharedItem mediaItem = saveMediaUri(streamUri, mimeType, subject, sharedText, now);
                if (mediaItem != null) {
                    items.add(mediaItem);
                }
            } else if (!sharedText.trim().isEmpty() || (subject != null && !subject.trim().isEmpty())) {
                items.add(createTextItem(subject, sharedText, now));
            }
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            ArrayList<Uri> uris = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (uris != null) {
                for (int i = 0; i < uris.size(); i++) {
                    Uri uri = uris.get(i);
                    if (uri == null) {
                        continue;
                    }
                    SharedItem mediaItem = saveMediaUri(uri, mimeType, subject, sharedText, now + i);
                    if (mediaItem != null) {
                        items.add(mediaItem);
                    }
                }
            }
            if (items.isEmpty() && !sharedText.trim().isEmpty()) {
                items.add(createTextItem(subject, sharedText, now));
            }
        }

        if (!items.isEmpty()) {
            SharedItemStore.prepend(this, items);
        }
        return items.size();
    }

    private SharedItem createTextItem(String subject, String rawText, long timestamp) {
        SharedItemParser.ParsedText parsed = SharedItemParser.parseText(subject, rawText);
        return new SharedItem(
                UUID.randomUUID().toString(),
                parsed.type,
                parsed.title,
                parsed.text,
                parsed.url,
                "",
                timestamp
        );
    }

    private SharedItem saveMediaUri(Uri uri, String intentMime, String subject, String rawText, long timestamp) {
        String resolvedMime = intentMime;
        try {
            String queried = getContentResolver().getType(uri);
            if (queried != null && !queried.isEmpty()) {
                resolvedMime = queried.toLowerCase();
            }
        } catch (Exception ignored) {
        }

        boolean isVideo = resolvedMime.startsWith("video/");
        boolean isImage = resolvedMime.startsWith("image/");
        String displayName = queryDisplayName(uri);
        if (!isVideo && !isImage) {
            String lowerName = displayName.toLowerCase();
            if (lowerName.endsWith(".mp4") || lowerName.endsWith(".mov")
                    || lowerName.endsWith(".mkv") || lowerName.endsWith(".webm")) {
                isVideo = true;
            } else {
                isImage = true;
            }
        }

        String ext = guessExtension(resolvedMime, displayName, isVideo);
        File targetFile = new File(SharedItemStore.getMediaDir(this), UUID.randomUUID().toString() + ext);
        long copiedBytes = 0L;

        try (InputStream in = getContentResolver().openInputStream(uri);
             FileOutputStream out = new FileOutputStream(targetFile)) {
            if (in == null) {
                return null;
            }
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) != -1) {
                copiedBytes += n;
                if (copiedBytes > MAX_MEDIA_BYTES) {
                    out.close();
                    targetFile.delete();
                    return null;
                }
                out.write(buf, 0, n);
            }
            out.flush();
        } catch (Exception e) {
            if (targetFile.exists()) {
                targetFile.delete();
            }
            return null;
        }

        String type = isVideo ? SharedItemParser.TYPE_VIDEO : SharedItemParser.TYPE_IMAGE;
        String title = (subject != null && !subject.trim().isEmpty())
                ? subject.trim()
                : (!displayName.isEmpty() ? displayName : (isVideo ? "微信视频" : "微信图片"));
        return new SharedItem(
                UUID.randomUUID().toString(),
                type,
                title,
                rawText == null ? "" : rawText.trim(),
                "",
                targetFile.getAbsolutePath(),
                timestamp
        );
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

    private String guessExtension(String mimeType, String displayName, boolean isVideo) {
        if (displayName != null) {
            int dot = displayName.lastIndexOf('.');
            if (dot >= 0 && dot < displayName.length() - 1) {
                String ext = displayName.substring(dot).toLowerCase();
                if (ext.length() <= 6) {
                    return ext;
                }
            }
        }
        if (mimeType != null && !mimeType.isEmpty()) {
            String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType);
            if (ext != null && !ext.isEmpty()) {
                return "." + ext;
            }
        }
        return isVideo ? ".mp4" : ".jpg";
    }
}
