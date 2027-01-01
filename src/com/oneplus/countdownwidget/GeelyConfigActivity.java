package com.oneplus.countdownwidget;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.appwidget.AppWidgetManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 吉利星愿登录与车辆续航小组件配置页。
 * 支持：
 * - 车辆分享副手机号 + 内嵌极验 V4 滑块验证码 + 短信验证码登录；
 * - 立即刷新、退出登录、刷新冷却间隔与小组件外观实时预览。
 */
public class GeelyConfigActivity extends Activity {

    private static final int REQ_BT_CONNECT = 2001;

    private int appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;

    private View previewCard;
    private TextView previewRange;
    private TextView previewUnit;
    private ImageView previewAlertIcon;
    private TextView previewAlert;
    private TextView previewSub;

    private View cardLoggedIn;
    private TextView txtAccountSummary;
    private View layoutCarQuickActions;
    private Button btnQuickLockCar;
    private Button btnQuickCloseWindow;
    private TextView txtAccountError;
    private Button btnRefreshNow;
    private Button btnLogout;

    private View cardLogin;
    private EditText editPhone;
    private EditText editSmsCode;
    private Button btnSendSms;
    private TextView txtLoginStatus;
    private Button btnLogin;
    private View sectionTokenLogin;
    private EditText editRefreshToken;
    private EditText editDeviceSn;
    private Button btnTokenLogin;

    private TextView txtCarBtStatus;
    private Button btnPickCarBt;
    private Button btnClearCarBt;

    private RadioGroup radioInterval;
    private RadioGroup radioTheme;
    private SeekBar seekAlpha;
    private TextView txtAlphaValue;
    private SeekBar seekScale;
    private TextView txtScaleValue;
    private LinearLayout layoutAccentRow;
    private LinearLayout layoutAlignGrid;

    private int selectedTheme = GeelyPreferences.DEFAULT_THEME;
    private int selectedAlpha = GeelyPreferences.DEFAULT_BG_ALPHA;
    private int selectedAccent = GeelyPreferences.DEFAULT_ACCENT_INDEX;
    private int selectedScale = GeelyPreferences.DEFAULT_FONT_SCALE;
    private int selectedAlign = GeelyPreferences.DEFAULT_TEXT_ALIGN;
    private int selectedInterval = GeelyPreferences.DEFAULT_REFRESH_MINUTES;

    private String pendingCertifyId = "";
    private String pendingPhone = "";
    private volatile String activeCaptchaId = GeelyApiClient.GEETEST_CAPTCHA_ID;
    private CountDownTimer smsTimer;
    private Dialog captchaDialog;

    private final View[] accentDots = new View[WidgetConfig.ACCENT_COLORS.length];
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setResult(RESULT_CANCELED);

        Intent intent = getIntent();
        if (intent != null && intent.getExtras() != null) {
            appWidgetId = intent.getExtras().getInt(
                    AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        }

        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            WidgetConfig style = GeelyPreferences.loadWidgetStyle(this, appWidgetId);
            selectedTheme = style.themeMode;
            selectedAlpha = style.bgAlpha;
            selectedAccent = style.accentIndex;
            selectedScale = style.fontScalePercent;
            selectedAlign = style.textAlign;
        }
        selectedInterval = GeelyPreferences.getRefreshIntervalMinutes(this);

        setContentView(R.layout.activity_geely_config);
        bindViews();
        populateState();
        bindListeners();
        refreshCarBtUi();
        refreshAccountUi();
        updatePreview();
        if (GeelyPreferences.isCarBtBound(this)) {
            CarBluetoothMonitor.syncCurrentConnectionAsync(this, new Runnable() {
                @Override
                public void run() {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            refreshCarBtUi();
                            refreshAccountUi();
                            updatePreview();
                        }
                    });
                }
            });
        }
        // 后台预热最新极验 captchaId（失败自动回退默认值，不阻塞页面交互）
        new Thread(new Runnable() {
            @Override
            public void run() {
                activeCaptchaId = GeelyApiClient.fetchCaptchaId();
            }
        }).start();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (smsTimer != null) {
            smsTimer.cancel();
            smsTimer = null;
        }
        dismissCaptchaDialog();
    }

    private void bindViews() {
        previewCard = findViewById(R.id.car_preview_card);
        previewRange = findViewById(R.id.preview_car_range);
        previewUnit = findViewById(R.id.preview_car_unit);
        previewAlertIcon = findViewById(R.id.preview_car_alert_icon);
        previewAlert = findViewById(R.id.preview_car_alert);
        previewSub = findViewById(R.id.preview_car_sub);

        cardLoggedIn = findViewById(R.id.card_account_logged_in);
        txtAccountSummary = findViewById(R.id.txt_account_summary);
        layoutCarQuickActions = findViewById(R.id.layout_car_quick_actions);
        btnQuickLockCar = findViewById(R.id.btn_quick_lock_car);
        btnQuickCloseWindow = findViewById(R.id.btn_quick_close_window);
        txtAccountError = findViewById(R.id.txt_account_error);
        btnRefreshNow = findViewById(R.id.btn_car_refresh_now);
        btnLogout = findViewById(R.id.btn_car_logout);

        cardLogin = findViewById(R.id.card_account_login);
        editPhone = findViewById(R.id.edit_geely_phone);
        editSmsCode = findViewById(R.id.edit_geely_sms_code);
        btnSendSms = findViewById(R.id.btn_send_sms);
        txtLoginStatus = findViewById(R.id.txt_login_status);
        btnLogin = findViewById(R.id.btn_geely_login);
        sectionTokenLogin = findViewById(R.id.section_token_login);
        editRefreshToken = findViewById(R.id.edit_geely_refresh_token);
        editDeviceSn = findViewById(R.id.edit_geely_device_sn);
        btnTokenLogin = findViewById(R.id.btn_geely_token_login);

        txtCarBtStatus = findViewById(R.id.txt_car_bt_status);
        btnPickCarBt = findViewById(R.id.btn_pick_car_bt);
        btnClearCarBt = findViewById(R.id.btn_clear_car_bt);

        radioInterval = findViewById(R.id.radio_car_interval);
        radioTheme = findViewById(R.id.radio_car_theme);
        seekAlpha = findViewById(R.id.seek_car_alpha);
        txtAlphaValue = findViewById(R.id.txt_car_alpha_value);
        seekScale = findViewById(R.id.seek_car_scale);
        txtScaleValue = findViewById(R.id.txt_car_scale_value);
        layoutAccentRow = findViewById(R.id.layout_car_accent_row);
        layoutAlignGrid = findViewById(R.id.layout_car_align_grid);

        buildAccentDots();
        WidgetAlignPicker.buildGrid(this, layoutAlignGrid, selectedAlign,
                new WidgetAlignPicker.OnAlignSelectedListener() {
                    @Override
                    public void onAlignSelected(int alignIndex) {
                        selectedAlign = alignIndex;
                        updatePreview();
                    }
                });
    }

    private void buildAccentDots() {
        layoutAccentRow.removeAllViews();
        float density = getResources().getDisplayMetrics().density;
        int size = Math.round(34 * density);
        int margin = Math.round(10 * density);
        for (int i = 0; i < WidgetConfig.ACCENT_COLORS.length; i++) {
            final int idx = i;
            View dot = new View(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.setMargins(0, 0, margin, 0);
            lp.gravity = Gravity.CENTER_VERTICAL;
            dot.setLayoutParams(lp);
            dot.setContentDescription(WidgetConfig.ACCENT_NAMES[i]);
            dot.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectedAccent = idx;
                    refreshAccentDots();
                    updatePreview();
                }
            });
            accentDots[i] = dot;
            layoutAccentRow.addView(dot);
        }
    }

    private void refreshAccentDots() {
        float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < accentDots.length; i++) {
            GradientDrawable gd = new GradientDrawable();
            gd.setShape(GradientDrawable.OVAL);
            gd.setColor(WidgetConfig.ACCENT_COLORS[i]);
            if (i == selectedAccent) {
                gd.setStroke(Math.round(3 * density), 0xFF3B82F6);
            } else {
                gd.setStroke(Math.round(1 * density), 0x44888888);
            }
            accentDots[i].setBackground(gd);
        }
    }

    private void populateState() {
        if (selectedInterval <= 1) {
            ((RadioButton) findViewById(R.id.car_interval_1)).setChecked(true);
        } else if (selectedInterval <= 5) {
            ((RadioButton) findViewById(R.id.car_interval_5)).setChecked(true);
        } else if (selectedInterval <= 15) {
            ((RadioButton) findViewById(R.id.car_interval_15)).setChecked(true);
        } else {
            ((RadioButton) findViewById(R.id.car_interval_30)).setChecked(true);
        }

        int themeId = R.id.car_theme_transparent;
        if (selectedTheme == WidgetConfig.THEME_SYSTEM) {
            themeId = R.id.car_theme_system;
        } else if (selectedTheme == WidgetConfig.THEME_LIGHT) {
            themeId = R.id.car_theme_light;
        } else if (selectedTheme == WidgetConfig.THEME_DARK) {
            themeId = R.id.car_theme_dark;
        }
        ((RadioButton) findViewById(themeId)).setChecked(true);

        seekAlpha.setProgress(selectedAlpha);
        txtAlphaValue.setText(selectedAlpha + "%");
        seekScale.setProgress(Math.max(0, Math.min(100, selectedScale - 60)));
        txtScaleValue.setText(selectedScale + "%");
        refreshAccentDots();
    }

    private void bindListeners() {
        btnSendSms.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String phone = editPhone.getText().toString().trim();
                if (!phone.matches("^1\\d{10}$")) {
                    Toast.makeText(GeelyConfigActivity.this, "请输入正确的 11 位手机号", Toast.LENGTH_SHORT).show();
                    return;
                }
                pendingPhone = phone;
                showCaptchaDialog(phone);
            }
        });

        btnLogin.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doSmsLogin();
            }
        });

        findViewById(R.id.btn_toggle_token_login).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean show = sectionTokenLogin.getVisibility() != View.VISIBLE;
                sectionTokenLogin.setVisibility(show ? View.VISIBLE : View.GONE);
            }
        });

        btnTokenLogin.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doTokenLogin();
            }
        });

        btnRefreshNow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doManualRefresh();
            }
        });

        btnQuickLockCar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                triggerQuickLock();
            }
        });

        btnQuickCloseWindow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                triggerQuickCloseWindow();
            }
        });

        btnPickCarBt.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestBtPermissionAndPick();
            }
        });

        btnClearCarBt.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                GeelyPreferences.clearCarBtDevice(GeelyConfigActivity.this);
                CarRangeWidgetRenderer.renderAllFromCache(GeelyConfigActivity.this);
                refreshCarBtUi();
                refreshAccountUi();
                updatePreview();
                Toast.makeText(GeelyConfigActivity.this, "已清除车载蓝牙绑定", Toast.LENGTH_SHORT).show();
            }
        });

        btnLogout.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                GeelyPreferences.clearAccount(GeelyConfigActivity.this);
                CarRangeWidgetRenderer.renderAllFromCache(GeelyConfigActivity.this);
                refreshAccountUi();
                updatePreview();
                Toast.makeText(GeelyConfigActivity.this, "已退出副号登录", Toast.LENGTH_SHORT).show();
            }
        });

        radioInterval.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                if (checkedId == R.id.car_interval_1) {
                    selectedInterval = 1;
                } else if (checkedId == R.id.car_interval_5) {
                    selectedInterval = 5;
                } else if (checkedId == R.id.car_interval_15) {
                    selectedInterval = 15;
                } else {
                    selectedInterval = 30;
                }
            }
        });

        radioTheme.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                if (checkedId == R.id.car_theme_system) {
                    selectedTheme = WidgetConfig.THEME_SYSTEM;
                } else if (checkedId == R.id.car_theme_light) {
                    selectedTheme = WidgetConfig.THEME_LIGHT;
                } else if (checkedId == R.id.car_theme_dark) {
                    selectedTheme = WidgetConfig.THEME_DARK;
                } else {
                    selectedTheme = WidgetConfig.THEME_TRANSPARENT;
                }
                updatePreview();
            }
        });

        seekAlpha.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                selectedAlpha = progress;
                txtAlphaValue.setText(progress + "%");
                updatePreview();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        seekScale.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                selectedScale = 60 + progress;
                txtScaleValue.setText(selectedScale + "%");
                updatePreview();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        findViewById(R.id.btn_car_cancel).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        findViewById(R.id.btn_car_save).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                GeelyPreferences.setRefreshIntervalMinutes(GeelyConfigActivity.this, selectedInterval);
                if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    GeelyPreferences.saveWidgetStyle(
                            GeelyConfigActivity.this, appWidgetId,
                            selectedTheme, selectedAlpha, selectedAccent, selectedScale, selectedAlign);
                    CarRangeWidgetRenderer.renderAllFromCache(GeelyConfigActivity.this);
                    if (GeelyPreferences.isLoggedIn(GeelyConfigActivity.this)) {
                        CarRangeWidgetRenderer.refreshAllIfStale(GeelyConfigActivity.this, false);
                    }
                    AlarmMonitorService.syncState(GeelyConfigActivity.this);
                    ScreenRefreshMonitor.ensureRegistered(GeelyConfigActivity.this);
                    Intent result = new Intent();
                    result.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
                    setResult(RESULT_OK, result);
                } else {
                    CarRangeWidgetRenderer.renderAllFromCache(GeelyConfigActivity.this);
                    Toast.makeText(GeelyConfigActivity.this, "设置已保存", Toast.LENGTH_SHORT).show();
                }
                finish();
            }
        });
    }

    private void refreshCarBtUi() {
        boolean bound = GeelyPreferences.isCarBtBound(this);
        if (!bound) {
            txtCarBtStatus.setText("未绑定：绑定星愿车载蓝牙后，连着车机时不误报，断开超过 5 分钟再亮屏立刻提示。");
            btnPickCarBt.setText("绑定车载蓝牙");
            btnClearCarBt.setVisibility(View.GONE);
            return;
        }
        String btName = GeelyPreferences.getCarBtName(this);
        String btAddr = GeelyPreferences.getCarBtAddress(this);
        String label = btName.isEmpty() ? btAddr : btName;
        StringBuilder sb = new StringBuilder();
        sb.append("已绑定：").append(label);
        if (!CarBluetoothMonitor.hasConnectPermission(this)) {
            sb.append("\n当前缺少蓝牙连接权限，请重新点击「更换蓝牙」授予权限。");
        } else if (GeelyPreferences.isBtInCar(this)) {
            sb.append("\n状态：在车内（已连接，暂不触发未锁车/未关窗告警）");
        } else {
            long leftAt = GeelyPreferences.getBtLeftCarAtMs(this);
            sb.append("\n状态：已离车");
            if (leftAt > 0L) {
                sb.append("（断开于 ").append(timeFmt.format(new Date(leftAt))).append("）");
            }
        }
        txtCarBtStatus.setText(sb.toString());
        btnPickCarBt.setText("更换蓝牙");
        btnClearCarBt.setVisibility(View.VISIBLE);
    }

    private void requestBtPermissionAndPick() {
        if (Build.VERSION.SDK_INT >= 31 && !CarBluetoothMonitor.hasConnectPermission(this)) {
            requestPermissions(new String[]{ Manifest.permission.BLUETOOTH_CONNECT }, REQ_BT_CONNECT);
            return;
        }
        showCarBtPickerDialog();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_BT_CONNECT) {
            if (grantResults != null && grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                showCarBtPickerDialog();
            } else {
                Toast.makeText(this, "需要「附近设备/蓝牙连接」权限以识别车载蓝牙", Toast.LENGTH_LONG).show();
                refreshCarBtUi();
            }
        }
    }

    private void showCarBtPickerDialog() {
        final List<CarBluetoothMonitor.BtDeviceItem> devices = CarBluetoothMonitor.listBondedDevices(this);
        if (devices.isEmpty()) {
            Toast.makeText(this, "未找到已配对的蓝牙设备，请先在系统蓝牙中连接车机", Toast.LENGTH_LONG).show();
            return;
        }
        String boundAddr = GeelyPreferences.getCarBtAddress(this);
        String[] labels = new String[devices.size()];
        int checkedIdx = -1;
        for (int i = 0; i < devices.size(); i++) {
            CarBluetoothMonitor.BtDeviceItem item = devices.get(i);
            labels[i] = item.name;
            if (!boundAddr.isEmpty() && boundAddr.equalsIgnoreCase(item.address)) {
                checkedIdx = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("选择吉利星愿车载蓝牙")
                .setSingleChoiceItems(labels, checkedIdx, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        CarBluetoothMonitor.BtDeviceItem picked = devices.get(which);
                        GeelyPreferences.saveCarBtDevice(GeelyConfigActivity.this, picked.address, picked.name);
                        ScreenRefreshMonitor.ensureRegistered(GeelyConfigActivity.this);
                        CarBluetoothMonitor.syncCurrentConnectionAsync(GeelyConfigActivity.this, new Runnable() {
                            @Override
                            public void run() {
                                runOnUiThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        refreshCarBtUi();
                                        refreshAccountUi();
                                        updatePreview();
                                    }
                                });
                            }
                        });
                        dialog.dismiss();
                        Toast.makeText(GeelyConfigActivity.this, "已绑定：" + picked.name, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void refreshAccountUi() {
        boolean loggedIn = GeelyPreferences.isLoggedIn(this);
        cardLoggedIn.setVisibility(loggedIn ? View.VISIBLE : View.GONE);
        cardLogin.setVisibility(loggedIn ? View.GONE : View.VISIBLE);
        if (loggedIn) {
            String phone = maskPhone(GeelyPreferences.getPhone(this));
            String name = GeelyPreferences.getVehicleName(this);
            int range = GeelyPreferences.getRangeKm(this);
            int soc = GeelyPreferences.getBatteryPercent(this);
            int mins = GeelyPreferences.getMinutesToFull(this);
            long updated = GeelyPreferences.getUpdatedAt(this);
            long now = System.currentTimeMillis();
            SpannableStringBuilder sb = new SpannableStringBuilder();
            sb.append("已绑定：").append(name).append("（").append(phone).append("）\n");
            sb.append("当前：");
            int rangeColor = (soc >= 0 && soc <= 20)
                    ? GeelyFormatter.COLOR_BATTERY_LOW
                    : getColor(R.color.text_primary);
            appendColored(sb, GeelyFormatter.formatRangeNumber(range) + " KM", rangeColor, true);
            sb.append(" · ");
            appendColored(sb, GeelyFormatter.formatSubLine(soc, mins), GeelyFormatter.getBatteryColor(soc), true);

            boolean parked = GeelyPreferences.isLastParkedOff(this);
            boolean unlocked = GeelyPreferences.isLastUnlocked(this);
            boolean unclosed = GeelyPreferences.isLastUnclosed(this);
            sb.append("\n停放状态：").append(parked ? "静止停放" : "行驶中/未知").append(" · ");
            if (unlocked) {
                appendClickableColored(sb, "门锁未落锁", GeelyFormatter.COLOR_ALERT_RED, new Runnable() {
                    @Override
                    public void run() {
                        triggerQuickLock();
                    }
                });
            } else {
                appendColored(sb, "门锁已落锁", GeelyFormatter.COLOR_STATUS_OK, false);
            }
            sb.append(" · ");
            if (unclosed) {
                appendClickableColored(sb, "窗盖未关闭", GeelyFormatter.COLOR_ALERT_RED, new Runnable() {
                    @Override
                    public void run() {
                        triggerQuickCloseWindow();
                    }
                });
            } else {
                appendColored(sb, "窗盖已关闭", GeelyFormatter.COLOR_STATUS_OK, false);
            }
            if (unlocked || unclosed) {
                layoutCarQuickActions.setVisibility(View.VISIBLE);
                btnQuickLockCar.setVisibility(unlocked ? View.VISIBLE : View.GONE);
                btnQuickCloseWindow.setVisibility(unclosed ? View.VISIBLE : View.GONE);
                LinearLayout.LayoutParams closeLp = (LinearLayout.LayoutParams) btnQuickCloseWindow.getLayoutParams();
                closeLp.setMarginStart(unlocked ? Math.round(8 * getResources().getDisplayMetrics().density) : 0);
                btnQuickCloseWindow.setLayoutParams(closeLp);
            } else {
                layoutCarQuickActions.setVisibility(View.GONE);
            }
            if (GeelyPreferences.isCarBtBound(this)) {
                sb.append("\n离车判定：").append(GeelyPreferences.isBtInCar(this) ? "在车内（已连车载蓝牙）" : "已离车");
            }
            String activeAlert = GeelyPreferences.getAlertTag(this, now);
            if (!activeAlert.isEmpty()) {
                sb.append(" ");
                appendColored(sb, "（告警：" + activeAlert + "）", GeelyFormatter.COLOR_ALERT_RED, true);
            } else if (!(GeelyPreferences.isCarBtBound(this) && GeelyPreferences.isBtInCar(this))) {
                long pendingSince = 0L;
                long unlockSince = GeelyPreferences.getUnlockedSinceMs(this);
                long uncloseSince = GeelyPreferences.getUnclosedSinceMs(this);
                if (unlockSince > 0L) {
                    pendingSince = unlockSince;
                }
                if (uncloseSince > 0L && (pendingSince == 0L || uncloseSince < pendingSince)) {
                    pendingSince = uncloseSince;
                }
                if (pendingSince > 0L && now >= pendingSince) {
                    long minsElapsed = (now - pendingSince) / 60_000L;
                    sb.append(" ");
                    appendColored(sb, "（计时中：已持续 " + minsElapsed + " 分）", 0xFFF59E0B, false);
                }
            }
            String safetySummary = GeelyPreferences.getSafetySummary(this);
            if (safetySummary != null && !safetySummary.isEmpty()) {
                sb.append("\n状态字段：").append(safetySummary);
            }
            if (updated > 0L) {
                sb.append("\n更新于：").append(timeFmt.format(new Date(updated)));
            }
            txtAccountSummary.setText(sb);
            txtAccountSummary.setMovementMethod(LinkMovementMethod.getInstance());
            txtAccountSummary.setHighlightColor(Color.TRANSPARENT);

            String err = GeelyPreferences.getLastError(this);
            if (err != null && !err.isEmpty()) {
                txtAccountError.setVisibility(View.VISIBLE);
                txtAccountError.setTextColor(GeelyFormatter.COLOR_ALERT_RED);
                txtAccountError.setText("最近异常：" + err);
            } else {
                txtAccountError.setVisibility(View.GONE);
            }
        }
    }

    private void triggerQuickLock() {
        CarRangeWidgetRenderer.executeRemoteLockAsync(this, null, new Runnable() {
            @Override
            public void run() {
                if (!isFinishing()) {
                    refreshAccountUi();
                    updatePreview();
                }
            }
        });
    }

    private void triggerQuickCloseWindow() {
        CarRangeWidgetRenderer.executeRemoteCloseWindowsAsync(this, null, new Runnable() {
            @Override
            public void run() {
                if (!isFinishing()) {
                    refreshAccountUi();
                    updatePreview();
                }
            }
        });
    }

    private static void appendClickableColored(
            SpannableStringBuilder sb, String text, final int color, final Runnable action) {
        int start = sb.length();
        sb.append(text);
        int end = sb.length();
        sb.setSpan(new ClickableSpan() {
            @Override
            public void onClick(View widget) {
                if (action != null) {
                    action.run();
                }
            }

            @Override
            public void updateDrawState(TextPaint ds) {
                ds.setColor(color);
                ds.setUnderlineText(false);
            }
        }, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private static void appendColored(SpannableStringBuilder sb, String text, int color, boolean bold) {
        int start = sb.length();
        sb.append(text);
        int end = sb.length();
        sb.setSpan(new ForegroundColorSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (bold) {
            sb.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    private void updatePreview() {
        WidgetConfig style = new WidgetConfig(
                0, "吉利星愿", WidgetConfig.DEFAULT_DATE,
                selectedTheme, selectedAlpha, selectedAccent, true, selectedScale, 0, selectedAlign);
        WidgetRenderer.Palette palette = WidgetRenderer.resolvePalette(this, style);
        if (previewCard instanceof LinearLayout) {
            ((LinearLayout) previewCard).setGravity(WidgetRenderer.resolveGravity(selectedAlign));
        }

        float density = getResources().getDisplayMetrics().density;
        if (palette.transparent) {
            previewCard.setBackground(null);
        } else {
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(16 * density);
            gd.setColor(palette.cardColor);
            gd.setStroke(Math.round(1 * density), palette.strokeColor);
            previewCard.setBackground(gd);
        }

        int range = GeelyPreferences.isLoggedIn(this) ? GeelyPreferences.getRangeKm(this) : 420;
        int soc = GeelyPreferences.isLoggedIn(this) ? GeelyPreferences.getBatteryPercent(this) : 82;
        int mins = GeelyPreferences.isLoggedIn(this) ? GeelyPreferences.getMinutesToFull(this) : 0;

        float factor = Math.max(0.6f, Math.min(1.6f, selectedScale / 100f));
        int numColor = palette.transparent ? palette.valueColor : palette.valueColor;
        int unitColor = palette.transparent ? 0xE6FFFFFF : palette.subTextColor;
        int subColor = palette.transparent ? 0xE6FFFFFF : palette.subTextColor;

        previewRange.setText(GeelyFormatter.formatRangeNumber(range));
        previewRange.setTextColor(numColor);
        previewRange.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f * factor);

        previewUnit.setText("KM");
        previewUnit.setTextColor(unitColor);
        previewUnit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * factor);

        long now = System.currentTimeMillis();
        boolean unlockedAlert = GeelyPreferences.isUnlockedAlertActive(this, now);
        boolean unclosedAlert = GeelyPreferences.isUnclosedAlertActive(this, now);
        if (unlockedAlert) {
            int iconPx = Math.round(24f * factor * density);
            previewAlertIcon.setVisibility(View.VISIBLE);
            previewAlertIcon.setImageBitmap(CarRangeWidgetRenderer.createUnlockedIconBitmap(iconPx));
        } else {
            previewAlertIcon.setVisibility(View.GONE);
        }

        if (unclosedAlert) {
            previewAlert.setVisibility(View.VISIBLE);
            previewAlert.setText("未关窗");
            previewAlert.setTextColor(0xFFFF3B30);
            previewAlert.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f * factor);
        } else {
            previewAlert.setVisibility(View.GONE);
        }

        previewSub.setText(GeelyFormatter.formatSubLine(soc, mins));
        previewSub.setTextColor(subColor);
        previewSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f * factor);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void showCaptchaDialog(final String phone) {
        dismissCaptchaDialog();
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        captchaDialog = dialog;

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setBackgroundColor(Color.WHITE);
        float density = getResources().getDisplayMetrics().density;
        int pad = Math.round(14 * density);

        TextView title = new TextView(this);
        title.setText("请完成安全滑块验证");
        title.setTextColor(0xFF0F172A);
        title.setTextSize(16f);
        title.setPadding(pad, pad, pad, Math.round(6 * density));
        container.addView(title);

        final WebView webView = new WebView(this);
        webView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(360 * density)));
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient());
        webView.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void onSuccess(final String json) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        dismissCaptchaDialog();
                        handleCaptchaSuccess(phone, json);
                    }
                });
            }

            @JavascriptInterface
            public void onError(final String msg) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        txtLoginStatus.setText("验证码加载失败：" + msg);
                    }
                });
            }
        }, "AndroidBridge");

        String html = "<!DOCTYPE html><html><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1.0'>"
                + "<style>body{margin:0;padding:12px;display:flex;justify-content:center;align-items:center;"
                + "min-height:300px;background:#fff;font-family:sans-serif;}</style>"
                + "<script src='https://captcha4.geely.com/www/gt4.js'></script></head>"
                + "<body><div id='cap'>加载滑块中…</div><script>"
                + "(function(){"
                + "var initFn=(typeof window.initGeetest==='function')?window.initGeetest:"
                + "((typeof window.initGeetest4==='function')?window.initGeetest4:null);"
                + "if(!initFn){AndroidBridge.onError('SDK未加载（initGeetest/initGeetest4均未定义）');return;}"
                + "try{"
                + "initFn({"
                + "captchaId:'" + activeCaptchaId + "',"
                + "language:'zho',"
                + "protocol:'https://',"
                + "apiServers:['captcha4.geely.com'],"
                + "staticServers:['captcha4.geely.com/www/js/'],"
                + "clientType:'h5',"
                + "onError:function(e){AndroidBridge.onError(e&&(e.msg||e.desc)?(e.msg||e.desc):'init error');}"
                + "},function(c){"
                + "document.getElementById('cap').innerHTML='';"
                + "c.appendTo('#cap');"
                + "c.onSuccess(function(){var r=c.getValidate();AndroidBridge.onSuccess(JSON.stringify(r));});"
                + "c.onError(function(e){AndroidBridge.onError(e&&(e.msg||e.desc)?(e.msg||e.desc):'error');});"
                + "});"
                + "}catch(e){AndroidBridge.onError(e.message||'init error');}"
                + "})();"
                + "</script></body></html>";

        webView.loadDataWithBaseURL(GeelyApiClient.GEETEST_BASE_URL, html, "text/html", "UTF-8", null);
        container.addView(webView);

        Button closeBtn = new Button(this);
        closeBtn.setText("取消");
        closeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissCaptchaDialog();
            }
        });
        container.addView(closeBtn);

        dialog.setContentView(container);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void dismissCaptchaDialog() {
        if (captchaDialog != null && captchaDialog.isShowing()) {
            try {
                captchaDialog.dismiss();
            } catch (Exception ignored) {
            }
        }
        captchaDialog = null;
    }

    private void handleCaptchaSuccess(final String phone, final String json) {
        txtLoginStatus.setText("正在校验滑块并发送短信验证码…");
        btnSendSms.setEnabled(false);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    JSONObject obj = new JSONObject(json);
                    String lotNumber = obj.optString("lot_number", "");
                    String captchaOutput = obj.optString("captcha_output", "");
                    String passToken = obj.optString("pass_token", "");
                    String genTime = obj.optString("gen_time", "");
                    String captchaId = obj.optString("captcha_id", activeCaptchaId);
                    String sn = GeelyPreferences.getOrCreateDeviceSn(GeelyConfigActivity.this);
                    final String certifyId = GeelyApiClient.validateGeetest(
                            sn, lotNumber, captchaOutput, passToken, genTime, captchaId);
                    GeelyApiClient.sendSmsCode(sn, phone, certifyId);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            pendingCertifyId = certifyId;
                            txtLoginStatus.setText("短信验证码已发送，请查收并输入。");
                            startSmsCountdown();
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            btnSendSms.setEnabled(true);
                            txtLoginStatus.setText("发送失败：" + safeMsg(e));
                        }
                    });
                }
            }
        }).start();
    }

    private void startSmsCountdown() {
        if (smsTimer != null) {
            smsTimer.cancel();
        }
        smsTimer = new CountDownTimer(60_000L, 1_000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                btnSendSms.setEnabled(false);
                btnSendSms.setText((millisUntilFinished / 1000L) + "s");
            }

            @Override
            public void onFinish() {
                btnSendSms.setEnabled(true);
                btnSendSms.setText("获取验证码");
            }
        }.start();
    }

    private void doSmsLogin() {
        final String phone = editPhone.getText().toString().trim();
        final String code = editSmsCode.getText().toString().trim();
        if (!phone.matches("^1\\d{10}$")) {
            Toast.makeText(this, "请输入正确的手机号", Toast.LENGTH_SHORT).show();
            return;
        }
        if (code.length() < 4) {
            Toast.makeText(this, "请输入短信验证码", Toast.LENGTH_SHORT).show();
            return;
        }
        if (pendingCertifyId.isEmpty() || !phone.equals(pendingPhone)) {
            Toast.makeText(this, "请先点击“获取验证码”完成滑块验证", Toast.LENGTH_SHORT).show();
            return;
        }
        btnLogin.setEnabled(false);
        txtLoginStatus.setText("正在登录并查询车辆续航…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String step = "1/3 短信登录";
                try {
                    String sn = GeelyPreferences.getOrCreateDeviceSn(GeelyConfigActivity.this);
                    GeelyApiClient.TokenResult tr = GeelyApiClient.smsLogin(
                            sn, phone, code, pendingCertifyId);
                    GeelyPreferences.saveAuth(
                            GeelyConfigActivity.this, phone, tr.token, tr.refreshToken, tr.expireAtMillis);
                    if (!tr.userId.isEmpty()) {
                        GeelyPreferences.saveUserId(GeelyConfigActivity.this, tr.userId);
                    }

                    step = "2/3 获取车辆列表";
                    GeelyApiClient.VehicleInfo car = GeelyApiClient.getPrimaryVehicle(sn, tr.token);
                    GeelyPreferences.saveVehicle(GeelyConfigActivity.this, car.vin, car.name);

                    step = "3/3 查询车辆状态";
                    GeelyFormatter.VehicleStatus status = CarRangeWidgetRenderer.fetchStatusWithXchangerFallback(
                            GeelyConfigActivity.this, sn, tr.token, car.vin,
                            GeelyPreferences.getUserId(GeelyConfigActivity.this));
                    GeelyPreferences.saveStatusCache(GeelyConfigActivity.this, status);
                    CarRangeWidgetRenderer.renderAllFromCache(GeelyConfigActivity.this);
                    WebDavBackupManager.autoBackupIfEnabledAsync(GeelyConfigActivity.this, "短信登录成功");

                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            btnLogin.setEnabled(true);
                            Toast.makeText(GeelyConfigActivity.this, "登录成功，已获取车辆数据", Toast.LENGTH_SHORT).show();
                            refreshAccountUi();
                            updatePreview();
                        }
                    });
                } catch (final Exception e) {
                    final String failedStep = step;
                    final boolean authSaved = !failedStep.startsWith("1/3");
                    if (authSaved) {
                        GeelyPreferences.saveLastError(GeelyConfigActivity.this, "[" + failedStep + "] " + safeMsg(e));
                    }
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            btnLogin.setEnabled(true);
                            if (authSaved) {
                                Toast.makeText(GeelyConfigActivity.this,
                                        "登录已成功，但" + failedStep + "失败", Toast.LENGTH_LONG).show();
                                refreshAccountUi();
                                updatePreview();
                            } else {
                                txtLoginStatus.setText("[" + failedStep + "] 失败：" + safeMsg(e));
                            }
                        }
                    });
                }
            }
        }).start();
    }

    private void doTokenLogin() {
        final String rt = editRefreshToken.getText().toString().trim();
        final String snInput = editDeviceSn.getText().toString().trim();
        if (rt.isEmpty() || snInput.isEmpty()) {
            Toast.makeText(this, "请输入 refreshToken 和 deviceSN", Toast.LENGTH_SHORT).show();
            return;
        }
        btnTokenLogin.setEnabled(false);
        txtLoginStatus.setText("正在验证 Token 并读取车辆续航…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String step = "1/3 刷新Token";
                try {
                    GeelyApiClient.TokenResult tr = GeelyApiClient.refreshAccessToken(snInput, rt, "");
                    GeelyPreferences.saveAuth(
                            GeelyConfigActivity.this, "Token登录", tr.token, tr.refreshToken, tr.expireAtMillis);
                    GeelyPreferences.saveDeviceSn(GeelyConfigActivity.this, snInput);
                    if (!tr.userId.isEmpty()) {
                        GeelyPreferences.saveUserId(GeelyConfigActivity.this, tr.userId);
                    }

                    step = "2/3 获取车辆列表";
                    GeelyApiClient.VehicleInfo car = GeelyApiClient.getPrimaryVehicle(snInput, tr.token);
                    GeelyPreferences.saveVehicle(GeelyConfigActivity.this, car.vin, car.name);

                    step = "3/3 查询车辆状态";
                    GeelyFormatter.VehicleStatus status = CarRangeWidgetRenderer.fetchStatusWithXchangerFallback(
                            GeelyConfigActivity.this, snInput, tr.token, car.vin,
                            GeelyPreferences.getUserId(GeelyConfigActivity.this));
                    GeelyPreferences.saveStatusCache(GeelyConfigActivity.this, status);
                    CarRangeWidgetRenderer.renderAllFromCache(GeelyConfigActivity.this);
                    WebDavBackupManager.autoBackupIfEnabledAsync(GeelyConfigActivity.this, "Token登录成功");

                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            btnTokenLogin.setEnabled(true);
                            Toast.makeText(GeelyConfigActivity.this, "Token 登录成功", Toast.LENGTH_SHORT).show();
                            refreshAccountUi();
                            updatePreview();
                        }
                    });
                } catch (final Exception e) {
                    final String failedStep = step;
                    final boolean authSaved = !failedStep.startsWith("1/3");
                    if (authSaved) {
                        GeelyPreferences.saveLastError(GeelyConfigActivity.this, "[" + failedStep + "] " + safeMsg(e));
                    }
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            btnTokenLogin.setEnabled(true);
                            if (authSaved) {
                                refreshAccountUi();
                                updatePreview();
                            } else {
                                txtLoginStatus.setText("[" + failedStep + "] 失败：" + safeMsg(e));
                            }
                        }
                    });
                }
            }
        }).start();
    }

    private void doManualRefresh() {
        btnRefreshNow.setEnabled(false);
        btnRefreshNow.setText("刷新中…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String err = CarRangeWidgetRenderer.fetchAndCacheBlocking(GeelyConfigActivity.this);
                CarRangeWidgetRenderer.renderAllFromCache(GeelyConfigActivity.this);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        btnRefreshNow.setEnabled(true);
                        btnRefreshNow.setText("立即刷新");
                        refreshAccountUi();
                        updatePreview();
                        if (err == null) {
                            Toast.makeText(GeelyConfigActivity.this, "续航已刷新", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(GeelyConfigActivity.this, "刷新失败：" + err, Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }).start();
    }

    private static String maskPhone(String phone) {
        if (phone == null || !phone.matches("^1\\d{10}$")) {
            return phone == null ? "" : phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    private static String safeMsg(Exception e) {
        String m = e.getMessage();
        return (m == null || m.trim().isEmpty()) ? e.getClass().getSimpleName() : m.trim();
    }
}
