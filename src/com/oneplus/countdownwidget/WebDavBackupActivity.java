package com.oneplus.countdownwidget;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * WebDAV 端到端加密云备份配置与上传/恢复页面。
 */
public class WebDavBackupActivity extends Activity {

    private EditText editUrl;
    private EditText editUser;
    private EditText editPass;
    private EditText editEncKey;
    private Switch switchAuto;
    private TextView txtStatus;
    private Button btnTest;
    private Button btnUpload;
    private Button btnRestore;

    private final SimpleDateFormat timeFmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_webdav_backup);

        editUrl = findViewById(R.id.edit_webdav_url);
        editUser = findViewById(R.id.edit_webdav_user);
        editPass = findViewById(R.id.edit_webdav_pass);
        editEncKey = findViewById(R.id.edit_webdav_enc_key);
        switchAuto = findViewById(R.id.switch_webdav_auto);
        txtStatus = findViewById(R.id.txt_webdav_status);
        btnTest = findViewById(R.id.btn_webdav_test);
        btnUpload = findViewById(R.id.btn_webdav_upload);
        btnRestore = findViewById(R.id.btn_webdav_restore);

        WebDavConfig cfg = WebDavBackupPreferences.load(this);
        editUrl.setText(cfg.rawUrl);
        editUser.setText(cfg.username);
        editPass.setText(cfg.password);
        editEncKey.setText(cfg.encryptionKey);
        switchAuto.setChecked(cfg.autoBackup);
        refreshLastStatus();

        btnTest.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doTest();
            }
        });

        findViewById(R.id.btn_webdav_save).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                WebDavConfig c = readForm();
                WebDavBackupPreferences.save(WebDavBackupActivity.this, c);
                Toast.makeText(WebDavBackupActivity.this, "已保存 WebDAV 配置", Toast.LENGTH_SHORT).show();
                refreshLastStatus();
            }
        });

        btnUpload.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doUpload();
            }
        });

        btnRestore.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doRestore();
            }
        });

        findViewById(R.id.btn_webdav_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
    }

    private WebDavConfig readForm() {
        String url = editUrl.getText() == null ? "" : editUrl.getText().toString();
        String user = editUser.getText() == null ? "" : editUser.getText().toString();
        String pass = editPass.getText() == null ? "" : editPass.getText().toString();
        String encKey = editEncKey.getText() == null ? "" : editEncKey.getText().toString();
        return new WebDavConfig(url, user, pass, encKey, switchAuto.isChecked());
    }

    private void refreshLastStatus() {
        long lastAt = WebDavBackupPreferences.getLastBackupAt(this);
        String lastStatus = WebDavBackupPreferences.getLastStatus(this);
        String target = WebDavConfig.normalizeTargetUrl(readForm().rawUrl);
        StringBuilder sb = new StringBuilder();
        sb.append("备份文件：").append(target);
        if (lastAt > 0L) {
            sb.append("\n上次备份：").append(timeFmt.format(new Date(lastAt)));
        }
        if (lastStatus != null && !lastStatus.isEmpty()) {
            sb.append("\n最近状态：").append(lastStatus);
        }
        txtStatus.setTextColor(getColor(R.color.text_secondary));
        txtStatus.setText(sb.toString());
    }

    private void doTest() {
        final WebDavConfig cfg = readForm();
        if (cfg.targetUrl.isEmpty() || cfg.username.isEmpty() || cfg.password.isEmpty()) {
            txtStatus.setTextColor(0xFFEF4444);
            txtStatus.setText("✗ 请先填写 WebDAV 地址、用户名和应用密码");
            return;
        }
        btnTest.setEnabled(false);
        txtStatus.setTextColor(getColor(R.color.text_secondary));
        txtStatus.setText("正在测试 WebDAV 连接与鉴权…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String msg;
                boolean ok;
                try {
                    msg = "✓ " + WebDavClient.testConnection(cfg);
                    ok = true;
                } catch (Exception e) {
                    msg = "✗ " + safeMsg(e);
                    ok = false;
                }
                final boolean finalOk = ok;
                final String finalMsg = msg;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        btnTest.setEnabled(true);
                        txtStatus.setTextColor(finalOk ? 0xFF10B981 : 0xFFEF4444);
                        txtStatus.setText(finalMsg);
                    }
                });
            }
        }).start();
    }

    private void doUpload() {
        final WebDavConfig cfg = readForm();
        if (!cfg.isConfigured()) {
            txtStatus.setTextColor(0xFFEF4444);
            txtStatus.setText("✗ 请先填写完整的 WebDAV 地址、用户名、应用密码和加密口令");
            return;
        }
        WebDavBackupPreferences.save(this, cfg);
        setBusy(true);
        txtStatus.setTextColor(getColor(R.color.text_secondary));
        txtStatus.setText("正在本地加密并上传至 WebDAV…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String err = null;
                try {
                    WebDavBackupManager.uploadNowBlocking(WebDavBackupActivity.this, cfg);
                } catch (Exception e) {
                    err = safeMsg(e);
                    WebDavBackupPreferences.saveBackupResult(
                            WebDavBackupActivity.this, 0L, "上传失败：" + err);
                }
                final String finalErr = err;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        setBusy(false);
                        if (finalErr == null) {
                            txtStatus.setTextColor(0xFF10B981);
                            txtStatus.setText("✓ 已加密上传至 " + cfg.targetUrl);
                            Toast.makeText(WebDavBackupActivity.this, "✓ 加密备份上传成功", Toast.LENGTH_SHORT).show();
                        } else {
                            txtStatus.setTextColor(0xFFEF4444);
                            txtStatus.setText("✗ 上传失败：" + finalErr);
                            Toast.makeText(WebDavBackupActivity.this, "上传失败：" + finalErr, Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }).start();
    }

    private void doRestore() {
        final WebDavConfig cfg = readForm();
        if (!cfg.isConfigured()) {
            txtStatus.setTextColor(0xFFEF4444);
            txtStatus.setText("✗ 请先填写完整的 WebDAV 地址、用户名、应用密码和加密口令");
            return;
        }
        WebDavBackupPreferences.save(this, cfg);
        setBusy(true);
        txtStatus.setTextColor(getColor(R.color.text_secondary));
        txtStatus.setText("正在从 WebDAV 下载并本地解密…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String plain = null;
                String err = null;
                try {
                    plain = WebDavBackupManager.downloadAndDecryptBlocking(WebDavBackupActivity.this, cfg);
                } catch (Exception e) {
                    err = safeMsg(e);
                }
                final String finalPlain = plain;
                final String finalErr = err;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        setBusy(false);
                        if (finalErr != null) {
                            txtStatus.setTextColor(0xFFEF4444);
                            txtStatus.setText("✗ 恢复失败：" + finalErr);
                            Toast.makeText(WebDavBackupActivity.this, "恢复失败：" + finalErr, Toast.LENGTH_LONG).show();
                            return;
                        }
                        String summary = WebDavBackupManager.parseBackupSummary(finalPlain);
                        new AlertDialog.Builder(WebDavBackupActivity.this)
                                .setTitle("确认恢复云端配置")
                                .setMessage(summary + "\n\n确认使用云端备份覆盖当前本机配置？")
                                .setPositiveButton("确认恢复", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        try {
                                            WebDavBackupManager.applyConfigJson(
                                                    WebDavBackupActivity.this, finalPlain);
                                            txtStatus.setTextColor(0xFF10B981);
                                            txtStatus.setText("✓ 已解密恢复全部配置");
                                            Toast.makeText(WebDavBackupActivity.this,
                                                    "✓ 已恢复全部配置", Toast.LENGTH_SHORT).show();
                                        } catch (Exception ex) {
                                            String m = safeMsg(ex);
                                            txtStatus.setTextColor(0xFFEF4444);
                                            txtStatus.setText("✗ 写入失败：" + m);
                                            Toast.makeText(WebDavBackupActivity.this,
                                                    "恢复写入失败：" + m, Toast.LENGTH_LONG).show();
                                        }
                                    }
                                })
                                .setNegativeButton("取消", null)
                                .show();
                    }
                });
            }
        }).start();
    }

    private void setBusy(boolean busy) {
        btnTest.setEnabled(!busy);
        btnUpload.setEnabled(!busy);
        btnRestore.setEnabled(!busy);
    }

    private static String safeMsg(Exception e) {
        String msg = e.getMessage();
        return (msg == null || msg.trim().isEmpty()) ? e.getClass().getSimpleName() : msg.trim();
    }
}
