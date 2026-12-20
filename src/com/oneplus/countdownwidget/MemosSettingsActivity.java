package com.oneplus.countdownwidget;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 自建 Memos 服务器配置页：支持地址、Token、API 版本、可见性、标签、自动同步与图片转存开关及连接测试。
 */
public class MemosSettingsActivity extends Activity {

    private EditText editUrl;
    private EditText editToken;
    private EditText editTags;
    private RadioGroup radioApiMode;
    private RadioGroup radioVisibility;
    private Switch switchAutoSync;
    private Switch switchUploadImages;
    private EditText editSphParserUrl;
    private EditText editSphParserToken;
    private TextView txtTestResult;
    private Button btnTest;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_memos_settings);

        editUrl = findViewById(R.id.edit_memos_url);
        editToken = findViewById(R.id.edit_memos_token);
        editTags = findViewById(R.id.edit_memos_tags);
        radioApiMode = findViewById(R.id.radio_api_mode);
        radioVisibility = findViewById(R.id.radio_visibility);
        switchAutoSync = findViewById(R.id.switch_auto_sync);
        switchUploadImages = findViewById(R.id.switch_upload_images);
        editSphParserUrl = findViewById(R.id.edit_sph_parser_url);
        editSphParserToken = findViewById(R.id.edit_sph_parser_token);
        txtTestResult = findViewById(R.id.txt_test_result);
        btnTest = findViewById(R.id.btn_test_connection);

        MemosConfig cfg = MemosPreferences.load(this);
        editUrl.setText(cfg.serverUrl);
        editToken.setText(cfg.accessToken);
        editTags.setText(cfg.tags);
        switchAutoSync.setChecked(cfg.autoSync);
        switchUploadImages.setChecked(cfg.uploadImages);
        editSphParserUrl.setText(cfg.sphParserUrl);
        editSphParserToken.setText(cfg.sphParserToken);

        if (MemosConfig.API_V2.equals(cfg.apiMode)) {
            ((RadioButton) findViewById(R.id.api_v2)).setChecked(true);
        } else if (MemosConfig.API_V1.equals(cfg.apiMode)) {
            ((RadioButton) findViewById(R.id.api_v1)).setChecked(true);
        } else {
            ((RadioButton) findViewById(R.id.api_auto)).setChecked(true);
        }

        if (MemosConfig.VIS_PUBLIC.equals(cfg.visibility)) {
            ((RadioButton) findViewById(R.id.vis_public)).setChecked(true);
        } else if (MemosConfig.VIS_PROTECTED.equals(cfg.visibility)) {
            ((RadioButton) findViewById(R.id.vis_protected)).setChecked(true);
        } else {
            ((RadioButton) findViewById(R.id.vis_private)).setChecked(true);
        }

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
                MemosConfig newCfg = readConfig();
                MemosPreferences.save(MemosSettingsActivity.this, newCfg);
                Toast.makeText(MemosSettingsActivity.this, "已保存 Memos 设置", Toast.LENGTH_SHORT).show();
                finish();
            }
        });
    }

    private MemosConfig readConfig() {
        String apiMode = MemosConfig.API_AUTO;
        int checkedApi = radioApiMode.getCheckedRadioButtonId();
        if (checkedApi == R.id.api_v2) {
            apiMode = MemosConfig.API_V2;
        } else if (checkedApi == R.id.api_v1) {
            apiMode = MemosConfig.API_V1;
        }

        String vis = MemosConfig.VIS_PRIVATE;
        int checkedVis = radioVisibility.getCheckedRadioButtonId();
        if (checkedVis == R.id.vis_public) {
            vis = MemosConfig.VIS_PUBLIC;
        } else if (checkedVis == R.id.vis_protected) {
            vis = MemosConfig.VIS_PROTECTED;
        }

        return new MemosConfig(
                editUrl.getText() == null ? "" : editUrl.getText().toString(),
                editToken.getText() == null ? "" : editToken.getText().toString(),
                vis,
                apiMode,
                editTags.getText() == null ? "" : editTags.getText().toString(),
                switchAutoSync.isChecked(),
                switchUploadImages.isChecked(),
                editSphParserUrl.getText() == null ? "" : editSphParserUrl.getText().toString(),
                editSphParserToken.getText() == null ? "" : editSphParserToken.getText().toString()
        );
    }

    private void testConnection() {
        final MemosConfig cfg = readConfig();
        btnTest.setEnabled(false);
        txtTestResult.setTextColor(getColor(R.color.text_secondary));
        txtTestResult.setText("正在测试连接…");

        new Thread(new Runnable() {
            @Override
            public void run() {
                final StringBuilder sb = new StringBuilder();
                boolean allOk = true;
                try {
                    String memosMsg = MemosClient.testConnection(cfg);
                    sb.append("✓ Memos: ").append(memosMsg);
                } catch (Exception e) {
                    allOk = false;
                    sb.append("✗ Memos: ").append(e.getMessage());
                }
                if (cfg.hasSphParser()) {
                    sb.append('\n');
                    try {
                        String sphMsg = SphParserClient.testParserConnection(cfg);
                        sb.append("✓ ").append(sphMsg);
                    } catch (Exception e) {
                        allOk = false;
                        sb.append("✗ ").append(e.getMessage());
                    }
                }
                final boolean finalOk = allOk;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        btnTest.setEnabled(true);
                        txtTestResult.setTextColor(finalOk ? 0xFF10B981 : 0xFFEF4444);
                        txtTestResult.setText(sb.toString());
                    }
                });
            }
        }).start();
    }
}
