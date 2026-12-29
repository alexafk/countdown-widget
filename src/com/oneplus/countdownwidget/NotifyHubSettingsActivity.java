package com.oneplus.countdownwidget;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 斯巴达 NotifyHub 转发设置页：仅配置 Hook 地址、Token、默认标签与自动转发开关。
 */
public class NotifyHubSettingsActivity extends Activity {

    private EditText editHookUrl;
    private EditText editToken;
    private EditText editMemosUrl;
    private EditText editTags;
    private Switch switchAutoForward;
    private TextView txtTestResult;
    private Button btnTest;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_notifyhub_settings);

        editHookUrl = findViewById(R.id.edit_notifyhub_url);
        editToken = findViewById(R.id.edit_notifyhub_token);
        editMemosUrl = findViewById(R.id.edit_notifyhub_memos_url);
        editTags = findViewById(R.id.edit_notifyhub_tags);
        switchAutoForward = findViewById(R.id.switch_auto_forward);
        txtTestResult = findViewById(R.id.txt_test_result);
        btnTest = findViewById(R.id.btn_test_connection);

        NotifyHubConfig cfg = NotifyHubPreferences.load(this);
        editHookUrl.setText(cfg.hookUrl);
        editToken.setText(cfg.token);
        editMemosUrl.setText(cfg.memosUrl);
        editTags.setText(cfg.tags);
        switchAutoForward.setChecked(cfg.autoForward);

        btnTest.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                testConnection();
            }
        });

        findViewById(R.id.btn_cancel).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        findViewById(R.id.btn_save).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                NotifyHubConfig newCfg = readConfig();
                if (!newCfg.isConfigured()) {
                    Toast.makeText(NotifyHubSettingsActivity.this, "请输入 NotifyHub Hook 推送地址", Toast.LENGTH_SHORT).show();
                    return;
                }
                NotifyHubPreferences.save(NotifyHubSettingsActivity.this, newCfg);
                Toast.makeText(NotifyHubSettingsActivity.this, "已保存 NotifyHub 设置", Toast.LENGTH_SHORT).show();
                finish();
            }
        });
    }

    private NotifyHubConfig readConfig() {
        return new NotifyHubConfig(
                editHookUrl.getText() == null ? "" : editHookUrl.getText().toString(),
                editToken.getText() == null ? "" : editToken.getText().toString(),
                editTags.getText() == null ? "" : editTags.getText().toString(),
                switchAutoForward.isChecked(),
                editMemosUrl.getText() == null ? "" : editMemosUrl.getText().toString()
        );
    }

    private void testConnection() {
        final NotifyHubConfig cfg = readConfig();
        if (!cfg.isConfigured()) {
            txtTestResult.setTextColor(0xFFEF4444);
            txtTestResult.setText("✗ 请先填写 NotifyHub Hook 推送地址");
            return;
        }
        btnTest.setEnabled(false);
        txtTestResult.setTextColor(getColor(R.color.text_secondary));
        txtTestResult.setText("正在测试 NotifyHub 连通性与 Token 鉴权…");

        new Thread(new Runnable() {
            @Override
            public void run() {
                String msg;
                boolean ok;
                try {
                    msg = "✓ " + NotifyHubClient.testConnection(cfg);
                    ok = true;
                } catch (Exception e) {
                    msg = "✗ " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
                    ok = false;
                }
                final boolean finalOk = ok;
                final String finalMsg = msg;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        btnTest.setEnabled(true);
                        txtTestResult.setTextColor(finalOk ? 0xFF10B981 : 0xFFEF4444);
                        txtTestResult.setText(finalMsg);
                    }
                });
            }
        }).start();
    }
}
