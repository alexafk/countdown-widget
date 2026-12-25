package com.oneplus.countdownwidget;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import java.io.File;

/**
 * 全屏预览已保存的图片或直接在 App 内播放视频。
 */
public class SharePreviewActivity extends Activity {

    public static final String EXTRA_TYPE = "extra_type";
    public static final String EXTRA_PATH = "extra_path";
    public static final String EXTRA_TITLE = "extra_title";

    private VideoView videoView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String type = getIntent().getStringExtra(EXTRA_TYPE);
        String filePath = getIntent().getStringExtra(EXTRA_PATH);
        String title = getIntent().getStringExtra(EXTRA_TITLE);

        if (filePath == null || filePath.isEmpty() || !new File(filePath).exists()) {
            Toast.makeText(this, "文件不存在或已被清理", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        if (SharedItemParser.TYPE_VIDEO.equals(type)) {
            videoView = new VideoView(this);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER
            );
            videoView.setLayoutParams(lp);
            MediaController controller = new MediaController(this);
            controller.setAnchorView(videoView);
            videoView.setMediaController(controller);
            videoView.setVideoURI(Uri.fromFile(new File(filePath)));
            videoView.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer mp) {
                    mp.setLooping(false);
                    videoView.start();
                }
            });
            videoView.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer mp, int what, int extra) {
                    Toast.makeText(SharePreviewActivity.this, "视频无法播放", Toast.LENGTH_SHORT).show();
                    return true;
                }
            });
            root.addView(videoView);
        } else {
            ImageView imageView = new ImageView(this);
            imageView.setLayoutParams(new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
            ));
            imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            Bitmap bmp = decodeSampledBitmap(filePath, 1920, 1920);
            if (bmp != null) {
                imageView.setImageBitmap(bmp);
            }
            imageView.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });
            root.addView(imageView);
        }

        // 顶部半透明关闭栏
        TextView closeBtn = new TextView(this);
        closeBtn.setText("×  " + (title == null ? "预览" : title));
        closeBtn.setTextColor(Color.WHITE);
        closeBtn.setTextSize(15f);
        closeBtn.setBackgroundColor(0x66000000);
        int pad = Math.round(14 * getResources().getDisplayMetrics().density);
        closeBtn.setPadding(pad, pad, pad, pad);
        closeBtn.setFitsSystemWindows(true);
        closeBtn.setSingleLine(true);
        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
        );
        closeBtn.setLayoutParams(topLp);
        closeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        root.addView(closeBtn);

        setContentView(root);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (videoView != null && videoView.isPlaying()) {
            videoView.pause();
        }
    }

    public static Bitmap decodeSampledBitmap(String path, int reqW, int reqH) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);

            int inSampleSize = 1;
            if (bounds.outHeight > reqH || bounds.outWidth > reqW) {
                int halfH = bounds.outHeight / 2;
                int halfW = bounds.outWidth / 2;
                while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                    inSampleSize *= 2;
                }
            }

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = inSampleSize;
            return BitmapFactory.decodeFile(path, opts);
        } catch (Throwable t) {
            return null;
        }
    }
}
