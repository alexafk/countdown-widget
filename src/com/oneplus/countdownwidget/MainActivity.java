package com.oneplus.countdownwidget;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 应用主界面：管理已放置的桌面小工具，并展示从微信转发/分享收到的公众号链接、视频号链接、图片与视频。
 */
public class MainActivity extends Activity {

    public static final String EXTRA_OPEN_TAB = "extra_open_tab";
    public static final int TAB_WIDGETS = 0;
    public static final int TAB_SHARED = 1;
    public static final int TAB_SETTINGS = 2;

    private TextView tabWidgets;
    private TextView tabShared;
    private TextView tabSettings;
    private View sectionWidgets;
    private View sectionShared;
    private View sectionSettings;

    private TextView txtVersionBadge;
    private TextView txtAboutVersion;

    private View cardCarSummary;
    private TextView txtCarCardTitle;
    private TextView txtCarCardSoc;
    private LinearLayout layoutCarStatusBadges;
    private TextView txtCarCardSub;
    private TextView txtCarCardAlert;
    private TextView txtCarCardRange;
    private TextView btnCarQuickRefresh;

    private TextView txtWidgetSectionTitle;
    private TextView btnQuickRefreshAll;
    private LinearLayout listContainer;
    private TextView emptyHint;

    private View cardStatusBanner;
    private TextView txtStatusBanner;

    private TextView txtSettingGeelySub;
    private TextView txtSettingNotifyhubSub;
    private TextView txtSettingWebdavSub;

    private View cardRefreshStatus;
    private TextView txtStateWakeBind;
    private TextView txtStateFgs;
    private TextView txtStateListeners;
    private TextView txtStateBattery;
    private TextView btnToggleRefreshLog;
    private TextView txtRefreshLog;
    private Button btnWakeBind;
    private Button btnFixRefresh;
    private Button btnBatterySettings;

    private TextView btnToggleGuide;
    private TextView txtGuideContent;

    private LinearLayout sharedListContainer;
    private TextView sharedEmptyHint;
    private TextView txtReceiveDiag;
    private TextView txtSharedCount;
    private View btnClearShared;

    private int currentTab = TAB_WIDGETS;
    private boolean refreshLogExpanded = false;
    private boolean guideExpanded = false;
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());
    private final NotifyHubForwardManager.UpdateListener forwardUpdateListener =
            new NotifyHubForwardManager.UpdateListener() {
                @Override
                public void onItemUpdated(String itemId, final boolean gotVideoUrl, final String message) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing()) {
                                return;
                            }
                            refreshSharedList();
                            if (gotVideoUrl && message != null && !message.isEmpty()) {
                                Toast.makeText(MainActivity.this, "✓ " + message, Toast.LENGTH_LONG).show();
                            }
                        }
                    });
                }
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tabWidgets = findViewById(R.id.tab_widgets);
        tabShared = findViewById(R.id.tab_shared);
        tabSettings = findViewById(R.id.tab_settings);
        sectionWidgets = findViewById(R.id.section_widgets);
        sectionShared = findViewById(R.id.section_shared);
        sectionSettings = findViewById(R.id.section_settings);

        txtVersionBadge = findViewById(R.id.txt_version_badge);
        txtAboutVersion = findViewById(R.id.txt_about_version);
        String ver = getAppVersionName();
        txtVersionBadge.setText("v" + ver);
        txtAboutVersion.setText("v" + ver + " ›");

        cardCarSummary = findViewById(R.id.card_car_summary);
        txtCarCardTitle = findViewById(R.id.txt_car_card_title);
        txtCarCardSoc = findViewById(R.id.txt_car_card_soc);
        layoutCarStatusBadges = findViewById(R.id.layout_car_status_badges);
        txtCarCardSub = findViewById(R.id.txt_car_card_sub);
        txtCarCardAlert = findViewById(R.id.txt_car_card_alert);
        txtCarCardRange = findViewById(R.id.txt_car_card_range);
        btnCarQuickRefresh = findViewById(R.id.btn_car_quick_refresh);

        txtWidgetSectionTitle = findViewById(R.id.txt_widget_section_title);
        btnQuickRefreshAll = findViewById(R.id.btn_quick_refresh_all);
        listContainer = findViewById(R.id.widget_list_container);
        emptyHint = findViewById(R.id.txt_empty_hint);

        cardStatusBanner = findViewById(R.id.card_status_banner);
        txtStatusBanner = findViewById(R.id.txt_status_banner);

        txtSettingGeelySub = findViewById(R.id.txt_setting_geely_sub);
        txtSettingNotifyhubSub = findViewById(R.id.txt_setting_notifyhub_sub);
        txtSettingWebdavSub = findViewById(R.id.txt_setting_webdav_sub);

        cardRefreshStatus = findViewById(R.id.card_refresh_status);
        txtStateWakeBind = findViewById(R.id.txt_state_wake_bind);
        txtStateFgs = findViewById(R.id.txt_state_fgs);
        txtStateListeners = findViewById(R.id.txt_state_listeners);
        txtStateBattery = findViewById(R.id.txt_state_battery);
        btnToggleRefreshLog = findViewById(R.id.btn_toggle_refresh_log);
        txtRefreshLog = findViewById(R.id.txt_refresh_log);
        btnWakeBind = findViewById(R.id.btn_wake_bind);
        btnFixRefresh = findViewById(R.id.btn_fix_refresh);
        btnBatterySettings = findViewById(R.id.btn_battery_settings);

        btnToggleGuide = findViewById(R.id.btn_toggle_guide);
        txtGuideContent = findViewById(R.id.txt_guide_content);

        View.OnClickListener openGeelyListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, GeelyConfigActivity.class));
            }
        };
        cardCarSummary.setOnClickListener(openGeelyListener);
        findViewById(R.id.row_geely_settings).setOnClickListener(openGeelyListener);

        btnCarQuickRefresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                quickRefreshCar();
            }
        });

        btnQuickRefreshAll.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                triggerRefreshAll();
            }
        });

        cardStatusBanner.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab(TAB_SETTINGS);
            }
        });

        View.OnClickListener checkUpdateListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AppUpdater.checkManual(MainActivity.this);
            }
        };
        txtVersionBadge.setOnClickListener(checkUpdateListener);
        findViewById(R.id.btn_check_update).setOnClickListener(checkUpdateListener);
        AppUpdater.checkAuto(this);

        btnWakeBind.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    WakeBindService.openSettings(MainActivity.this);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "无法打开系统绑定设置", Toast.LENGTH_SHORT).show();
                }
            }
        });

        btnFixRefresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                triggerRefreshAll();
            }
        });

        btnToggleRefreshLog.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                refreshLogExpanded = !refreshLogExpanded;
                txtRefreshLog.setVisibility(refreshLogExpanded ? View.VISIBLE : View.GONE);
                btnToggleRefreshLog.setText(refreshLogExpanded ? "收起最近刷新日志 ▴" : "查看最近刷新日志 ▾");
            }
        });

        btnToggleGuide.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                guideExpanded = !guideExpanded;
                txtGuideContent.setVisibility(guideExpanded ? View.VISIBLE : View.GONE);
                btnToggleGuide.setText(guideExpanded
                        ? "如何添加到 Nova Launcher 桌面 ▴"
                        : "如何添加到 Nova Launcher 桌面 ▾");
            }
        });
        btnBatterySettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                boolean ignoring = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
                if (!ignoring) {
                    try {
                        Intent req = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                        req.setData(Uri.parse("package:" + getPackageName()));
                        startActivity(req);
                        return;
                    } catch (Exception ignored) {
                    }
                }
                try {
                    Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                    intent.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "无法打开系统应用设置", Toast.LENGTH_SHORT).show();
                }
            }
        });

        sharedListContainer = findViewById(R.id.shared_list_container);
        sharedEmptyHint = findViewById(R.id.txt_shared_empty);
        txtReceiveDiag = findViewById(R.id.txt_receive_diag);
        txtSharedCount = findViewById(R.id.txt_shared_count);
        btnClearShared = findViewById(R.id.btn_clear_shared);

        tabWidgets.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab(TAB_WIDGETS);
            }
        });
        tabShared.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab(TAB_SHARED);
            }
        });
        tabSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab(TAB_SETTINGS);
            }
        });
        btnClearShared.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SharedItemStore.clearAll(MainActivity.this);
                SharedItemStore.saveLastReceiveLog(MainActivity.this, "");
                refreshSharedList();
                Toast.makeText(MainActivity.this, "已清空收藏记录", Toast.LENGTH_SHORT).show();
            }
        });
        findViewById(R.id.btn_import_clipboard).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                importFromClipboard();
            }
        });
        View.OnClickListener openNotifyHubListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, NotifyHubSettingsActivity.class));
            }
        };
        findViewById(R.id.btn_notifyhub_settings).setOnClickListener(openNotifyHubListener);
        findViewById(R.id.row_notifyhub_settings).setOnClickListener(openNotifyHubListener);
        findViewById(R.id.row_webdav_settings).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, WebDavBackupActivity.class));
            }
        });
        findViewById(R.id.btn_open_notifyhub_memos).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                NotifyHubConfig cfg = NotifyHubPreferences.load(MainActivity.this);
                openUrl(cfg.resolveMemosPageUrl());
            }
        });

        applyTabFromIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        applyTabFromIntent(intent);
    }

    private void applyTabFromIntent(Intent intent) {
        if (intent != null && intent.hasExtra(EXTRA_OPEN_TAB)) {
            currentTab = intent.getIntExtra(EXTRA_OPEN_TAB, TAB_WIDGETS);
        }
        switchTab(currentTab);
        refreshSharedList();
    }

    @Override
    protected void onStart() {
        super.onStart();
        NotifyHubForwardManager.addUpdateListener(forwardUpdateListener);
    }

    @Override
    protected void onStop() {
        NotifyHubForwardManager.removeUpdateListener(forwardUpdateListener);
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        AlarmMonitorService.syncState(this);
        ScreenRefreshMonitor.ensureRegistered(this);
        refreshCarSummaryCard();
        refreshWidgetList();
        refreshRefreshStatusCard();
        refreshSettingsSummary();
        refreshSharedList();
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!isFinishing()) {
                    refreshRefreshStatusCard();
                }
            }
        }, 300L);
    }

    private String getAppVersionName() {
        try {
            String name = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            if (name != null && !name.trim().isEmpty()) {
                return name.trim();
            }
        } catch (Exception ignored) {
        }
        return "1.18.0";
    }

    private void triggerRefreshAll() {
        AlarmMonitorService.syncState(this);
        ScreenRefreshMonitor.ensureRegistered(this);
        if (AlarmWidgetRenderer.getAllPlacedAlarmWidgetIds(this).length > 0) {
            AlarmWidgetRenderer.updateAllWidgets(this, false, "MANUAL");
        }
        if (WeatherWidgetRenderer.getAllPlacedWeatherWidgetIds(this).length > 0) {
            WeatherWidgetRenderer.refreshAllIfStale(this, true);
        }
        if (CarRangeWidgetRenderer.getAllPlacedCarWidgetIds(this).length > 0
                || GeelyPreferences.isLoggedIn(this)) {
            CarRangeWidgetRenderer.refreshAllIfStale(this, true, "MANUAL", 1);
        }
        Toast.makeText(this, "已触发服务与全部小组件刷新", Toast.LENGTH_SHORT).show();
        refreshRefreshStatusCard();
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!isFinishing()) {
                    refreshCarSummaryCard();
                    refreshWidgetList();
                    refreshRefreshStatusCard();
                }
            }
        }, 800L);
    }

    private void quickRefreshCar() {
        btnCarQuickRefresh.setEnabled(false);
        btnCarQuickRefresh.setText("刷新中");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String err = CarRangeWidgetRenderer.fetchAndCacheBlocking(MainActivity.this);
                CarRangeWidgetRenderer.renderAllFromCache(MainActivity.this);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) {
                            return;
                        }
                        btnCarQuickRefresh.setEnabled(true);
                        btnCarQuickRefresh.setText("刷新");
                        refreshCarSummaryCard();
                        refreshWidgetList();
                        if (err == null) {
                            Toast.makeText(MainActivity.this, "车辆状态已刷新", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(MainActivity.this, "刷新失败：" + err, Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }).start();
    }

    private void refreshCarSummaryCard() {
        boolean loggedIn = GeelyPreferences.isLoggedIn(this);
        if (!loggedIn) {
            txtCarCardTitle.setText("吉利星愿");
            txtCarCardSoc.setVisibility(View.GONE);
            layoutCarStatusBadges.setVisibility(View.GONE);
            txtCarCardSub.setText("点击绑定车辆副号，只读查询续航与锁车状态");
            txtCarCardAlert.setVisibility(View.GONE);
            txtCarCardRange.setText("-- KM");
            txtCarCardRange.setTextColor(getColor(R.color.text_primary));
            btnCarQuickRefresh.setVisibility(View.GONE);
            return;
        }
        String name = GeelyPreferences.getVehicleName(this);
        int range = GeelyPreferences.getRangeKm(this);
        int soc = GeelyPreferences.getBatteryPercent(this);
        int mins = GeelyPreferences.getMinutesToFull(this);
        boolean parked = GeelyPreferences.isLastParkedOff(this);
        boolean unlocked = GeelyPreferences.isLastUnlocked(this);
        boolean unclosed = GeelyPreferences.isLastUnclosed(this);
        long updated = GeelyPreferences.getUpdatedAt(this);
        long now = System.currentTimeMillis();
        float density = getResources().getDisplayMetrics().density;

        txtCarCardTitle.setText(name);
        txtCarCardRange.setText(GeelyFormatter.formatRangeNumber(range) + " KM");
        btnCarQuickRefresh.setVisibility(View.VISIBLE);

        // 电量百分比分色阶胶囊：0-20% 红标 / 21-40% 橙标 / 41-100% 绿标
        int socColor = GeelyFormatter.getBatteryColor(soc);
        txtCarCardSoc.setVisibility(View.VISIBLE);
        txtCarCardSoc.setText(GeelyFormatter.formatSubLine(soc, mins));
        txtCarCardSoc.setTextColor(socColor);
        txtCarCardSoc.setBackground(makeStatusPillBg(socColor, density, soc >= 0 && soc <= 20));
        txtCarCardRange.setTextColor((soc >= 0 && soc <= 20)
                ? GeelyFormatter.COLOR_BATTERY_LOW
                : getColor(R.color.text_primary));

        // 异常状态置前并用醒目红标胶囊展示（可直接点击远程锁车/关窗）
        final Runnable refreshUiAfterCtrl = new Runnable() {
            @Override
            public void run() {
                if (!isFinishing()) {
                    refreshCarSummaryCard();
                    refreshWidgetList();
                }
            }
        };
        layoutCarStatusBadges.removeAllViews();
        layoutCarStatusBadges.setVisibility(View.VISIBLE);
        java.util.ArrayList<View> pills = new java.util.ArrayList<>();
        if (unlocked) {
            TextView lockPill = makeStatusPill("门锁未落锁 · 锁车", GeelyFormatter.COLOR_ALERT_RED, true, density);
            lockPill.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    CarRangeWidgetRenderer.executeRemoteLockAsync(
                            MainActivity.this, null, refreshUiAfterCtrl);
                }
            });
            pills.add(lockPill);
        }
        if (unclosed) {
            TextView closePill = makeStatusPill("窗盖未关闭 · 关闭", GeelyFormatter.COLOR_ALERT_RED, true, density);
            closePill.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    CarRangeWidgetRenderer.executeRemoteCloseWindowsAsync(
                            MainActivity.this, null, refreshUiAfterCtrl);
                }
            });
            pills.add(closePill);
        }
        if (!unlocked) {
            pills.add(makeStatusPill("已落锁", GeelyFormatter.COLOR_STATUS_OK, false, density));
        }
        if (!unclosed) {
            pills.add(makeStatusPill("窗盖已关", GeelyFormatter.COLOR_STATUS_OK, false, density));
        }
        pills.add(makeStatusPill(parked ? "静止停放" : "行驶中/未知",
                getColor(R.color.text_secondary), false, density));
        if (GeelyPreferences.isCarBtBound(this)) {
            boolean inCar = GeelyPreferences.isBtInCar(this);
            pills.add(makeStatusPill(inCar ? "在车内" : "已离车",
                    inCar ? getColor(R.color.accent_blue) : getColor(R.color.text_secondary),
                    false, density));
        }
        // 每行最多 3 个胶囊，避免窄屏溢出
        LinearLayout currentRow = null;
        for (int i = 0; i < pills.size(); i++) {
            if (i % 3 == 0) {
                currentRow = new LinearLayout(this);
                currentRow.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
                if (i > 0) {
                    rLp.topMargin = Math.round(6 * density);
                }
                currentRow.setLayoutParams(rLp);
                layoutCarStatusBadges.addView(currentRow);
            }
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i % 3 != 0) {
                pLp.leftMargin = Math.round(6 * density);
            }
            View pill = pills.get(i);
            pill.setLayoutParams(pLp);
            currentRow.addView(pill);
        }

        // 底部更新信息与待触发计时
        StringBuilder sub = new StringBuilder();
        if (updated > 0L) {
            sub.append("更新于 ").append(timeFmt.format(new Date(updated)));
        } else {
            sub.append("等待首次刷新");
        }
        if (GeelyPreferences.isCarBtBound(this)) {
            sub.append(" · ").append(GeelyPreferences.isBtInCar(this) ? "已连车载蓝牙" : "车载蓝牙未连");
        }
        String alertTag = GeelyPreferences.getAlertTag(this, now);
        if (alertTag.isEmpty() && !(GeelyPreferences.isCarBtBound(this) && GeelyPreferences.isBtInCar(this))) {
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
                sub.append(" · 异常持续 ").append(minsElapsed).append(" 分");
            }
        }
        txtCarCardSub.setText(sub.toString());

        String err = GeelyPreferences.getLastError(this);
        if (!alertTag.isEmpty()) {
            txtCarCardAlert.setVisibility(View.VISIBLE);
            txtCarCardAlert.setTextColor(GeelyFormatter.COLOR_ALERT_RED);
            txtCarCardAlert.setText("桌面告警中：" + alertTag);
        } else if (err != null && !err.isEmpty()) {
            txtCarCardAlert.setVisibility(View.VISIBLE);
            txtCarCardAlert.setTextColor(GeelyFormatter.COLOR_ALERT_RED);
            txtCarCardAlert.setText("最近异常：" + err);
        } else {
            txtCarCardAlert.setVisibility(View.GONE);
        }
    }

    private GradientDrawable makeStatusPillBg(int color, float density, boolean emphasized) {
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(6 * density);
        int alphaBg = emphasized ? 0x24000000 : 0x1A000000;
        gd.setColor((color & 0x00FFFFFF) | alphaBg);
        if (emphasized) {
            gd.setStroke(Math.round(1 * density), (color & 0x00FFFFFF) | 0x80000000);
        }
        return gd;
    }

    private TextView makeStatusPill(String text, int color, boolean emphasized, float density) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(11f);
        tv.setTextColor(color);
        if (emphasized) {
            tv.setTypeface(null, Typeface.BOLD);
        }
        tv.setPadding(Math.round(8 * density), Math.round(3 * density),
                Math.round(8 * density), Math.round(3 * density));
        tv.setBackground(makeStatusPillBg(color, density, emphasized));
        return tv;
    }

    private void refreshSettingsSummary() {
        if (txtSettingGeelySub != null) {
            if (GeelyPreferences.isLoggedIn(this)) {
                String btText = GeelyPreferences.isCarBtBound(this)
                        ? ("蓝牙已绑 " + GeelyPreferences.getCarBtName(this))
                        : "未绑车载蓝牙";
                txtSettingGeelySub.setText("已绑定 " + GeelyPreferences.getVehicleName(this) + " · " + btText);
            } else {
                txtSettingGeelySub.setText("未登录 · 绑定车辆副号、蓝牙与刷新间隔");
            }
        }
        if (txtSettingNotifyhubSub != null) {
            NotifyHubConfig cfg = NotifyHubPreferences.load(this);
            if (cfg.isConfigured()) {
                txtSettingNotifyhubSub.setText(cfg.autoForward ? "已配置 Hook · 自动转发已开启" : "已配置 Hook · 手动转发");
            } else {
                txtSettingNotifyhubSub.setText("未配置 Hook 地址");
            }
        }
        if (txtSettingWebdavSub != null) {
            WebDavConfig wcfg = WebDavBackupPreferences.load(this);
            if (!wcfg.isConfigured()) {
                txtSettingWebdavSub.setText("未配置 · 默认 123云盘 WebDAV");
            } else {
                long lastAt = WebDavBackupPreferences.getLastBackupAt(this);
                String mode = wcfg.autoBackup ? "自动备份已开启" : "手动备份";
                if (lastAt > 0L) {
                    txtSettingWebdavSub.setText(mode + " · 上次 " + timeFmt.format(new Date(lastAt)));
                } else {
                    txtSettingWebdavSub.setText(mode + " · 尚未上传");
                }
            }
        }
    }

    private void refreshRefreshStatusCard() {
        if (cardRefreshStatus == null) {
            return;
        }
        boolean running = AlarmMonitorService.isRunning();
        String fgsErr = RefreshDiagnostics.getLastFgsError(this);
        String serviceState = running ? "运行中" : (AlarmMonitorService.isStarting() ? "启动中" : "未启动");
        if (!fgsErr.isEmpty()) {
            serviceState += "（" + fgsErr + "）";
        }
        txtStateFgs.setText(serviceState);
        txtStateFgs.setTextColor(!fgsErr.isEmpty() ? 0xFFEF4444 : (running ? 0xFF10B981 : 0xFFF59E0B));

        boolean displayOk = ScreenRefreshMonitor.isDisplayListenerRegistered();
        boolean recvOk = ScreenRefreshMonitor.isScreenReceiverRegistered();
        txtStateListeners.setText((displayOk && recvOk) ? "双通道已就绪"
                : ("直连" + (displayOk ? "✓" : "✗") + " · 广播" + (recvOk ? "✓" : "✗")));
        txtStateListeners.setTextColor((displayOk && recvOk) ? 0xFF10B981 : 0xFFF59E0B);

        boolean bindEnabled = WakeBindService.isEnabled(this);
        boolean bindConnected = WakeBindService.isConnected();
        txtStateWakeBind.setText(bindEnabled
                ? (bindConnected ? "已连接" : "已授权·连接中")
                : "未开启");
        txtStateWakeBind.setTextColor(bindEnabled ? 0xFF10B981 : 0xFFF59E0B);

        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        boolean ignoringBattery = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        txtStateBattery.setText(ignoringBattery ? "无限制" : "受限");
        txtStateBattery.setTextColor(ignoringBattery ? 0xFF10B981 : 0xFFF59E0B);

        String log = RefreshDiagnostics.getEventLog(this);
        txtRefreshLog.setText(log.isEmpty() ? "暂无触发记录" : log);

        if (btnWakeBind != null) {
            btnWakeBind.setText(bindEnabled ? "防冻结绑定已开" : "开启防冻结绑定");
        }
        btnBatterySettings.setVisibility(View.VISIBLE);
        btnBatterySettings.setText(ignoringBattery ? "应用耗电详情" : "解除电池限制");

        if (txtStatusBanner != null) {
            boolean allGood = bindEnabled && ignoringBattery && displayOk && recvOk;
            if (allGood) {
                txtStatusBanner.setText(bindConnected
                        ? "● 亮屏刷新正常 · 防冻结已连接"
                        : "● 亮屏刷新已就绪");
                txtStatusBanner.setTextColor(0xFF10B981);
            } else {
                txtStatusBanner.setText("● 保活或电池设置未就绪，点击处理");
                txtStatusBanner.setTextColor(0xFFF59E0B);
            }
        }
    }

    private void switchTab(int tab) {
        currentTab = tab;
        float density = getResources().getDisplayMetrics().density;
        boolean showWidgets = (tab == TAB_WIDGETS);
        boolean showShared = (tab == TAB_SHARED);
        boolean showSettings = (tab == TAB_SETTINGS);

        sectionWidgets.setVisibility(showWidgets ? View.VISIBLE : View.GONE);
        sectionShared.setVisibility(showShared ? View.VISIBLE : View.GONE);
        sectionSettings.setVisibility(showSettings ? View.VISIBLE : View.GONE);

        styleTab(tabWidgets, showWidgets, density);
        styleTab(tabShared, showShared, density);
        styleTab(tabSettings, showSettings, density);
    }

    private void styleTab(TextView tv, boolean active, float density) {
        if (active) {
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(9 * density);
            gd.setColor(getColor(R.color.surface_card));
            gd.setStroke(Math.round(1 * density), getColor(R.color.card_stroke));
            tv.setBackground(gd);
            tv.setTextColor(getColor(R.color.accent_blue));
        } else {
            tv.setBackground(null);
            tv.setTextColor(getColor(R.color.text_secondary));
        }
    }

    private void refreshWidgetList() {
        listContainer.removeAllViews();
        int[] countdownIds = WidgetRenderer.getAllPlacedWidgetIds(this);
        int[] alarmIds = AlarmWidgetRenderer.getAllPlacedAlarmWidgetIds(this);
        int[] weatherIds = WeatherWidgetRenderer.getAllPlacedWeatherWidgetIds(this);
        int[] carIds = CarRangeWidgetRenderer.getAllPlacedCarWidgetIds(this);
        int total = countdownIds.length + alarmIds.length + weatherIds.length + carIds.length;
        if (txtWidgetSectionTitle != null) {
            txtWidgetSectionTitle.setText(total > 0 ? ("桌面小工具 (" + total + ")") : "桌面小工具");
        }

        if (total == 0) {
            emptyHint.setVisibility(View.VISIBLE);
            return;
        }
        emptyHint.setVisibility(View.GONE);

        float density = getResources().getDisplayMetrics().density;
        LocalDate today = LocalDate.now();

        for (final int widgetId : countdownIds) {
            WidgetConfig cfg = WidgetPreferences.load(this, widgetId);
            LocalDate target = CountdownFormatter.parseDate(
                    cfg.targetDate, LocalDate.parse(WidgetConfig.DEFAULT_DATE));
            CountdownFormatter.Result result = CountdownFormatter.format(today, target);
            String unit = cfg.showUnit ? result.unitText : "";
            addWidgetRow(density, cfg, "倒计时", 0xFF3B82F6, cfg.title,
                    result.statusLabel + " · 目标 " + result.dateText,
                    result.valueText + (unit.isEmpty() ? "" : " " + unit),
                    WidgetConfigActivity.class, widgetId);
        }

        long now = System.currentTimeMillis();
        long nextAlarm = AlarmWidgetRenderer.getNextAlarmTimeMillis(this);
        AlarmFormatter.Result alarmResult = AlarmFormatter.format(now, nextAlarm, ZoneId.systemDefault());
        for (final int widgetId : alarmIds) {
            WidgetConfig cfg = WidgetPreferences.load(this, widgetId);
            String title = cfg.title.equals(WidgetConfig.DEFAULT_TITLE) ? "下一个闹钟" : cfg.title;
            addWidgetRow(density, cfg, "闹钟", 0xFFF59E0B, title,
                    alarmResult.timeLabel,
                    alarmResult.displayText,
                    AlarmWidgetConfigActivity.class, widgetId);
        }

        for (final int widgetId : weatherIds) {
            WeatherConfig wcfg = WeatherPreferences.load(this, widgetId);
            String summary = WeatherFormatter.formatWeatherSummary(
                    wcfg.cachedTemp, wcfg.cachedWeatherCode, wcfg.cachedIsDay);
            String detail = WeatherFormatter.formatWeatherDetail(
                    wcfg.cityName, wcfg.cachedMinTemp, wcfg.cachedMaxTemp, wcfg.showHighLow);
            addWidgetRow(density, wcfg.toStyleConfig(), "天气", 0xFF0EA5E9, wcfg.cityName,
                    detail + " · 冷却" + wcfg.refreshIntervalMinutes + "分",
                    summary,
                    WeatherWidgetConfigActivity.class, widgetId);
        }

        boolean geelyLoggedIn = GeelyPreferences.isLoggedIn(this);
        String carName = GeelyPreferences.getVehicleName(this);
        int carRange = GeelyPreferences.getRangeKm(this);
        int carSoc = GeelyPreferences.getBatteryPercent(this);
        int carMins = GeelyPreferences.getMinutesToFull(this);
        int carInterval = GeelyPreferences.getRefreshIntervalMinutes(this);
        boolean carUnlocked = GeelyPreferences.isLastUnlocked(this);
        boolean carUnclosed = GeelyPreferences.isLastUnclosed(this);
        for (final int widgetId : carIds) {
            WidgetConfig carStyle = GeelyPreferences.loadWidgetStyle(this, widgetId);
            CharSequence subtitle;
            if (geelyLoggedIn) {
                SpannableStringBuilder ssb = new SpannableStringBuilder();
                String socText = GeelyFormatter.formatSubLine(carSoc, carMins);
                appendColoredText(ssb, socText, GeelyFormatter.getBatteryColor(carSoc), true);
                ssb.append(" · 冷却").append(Integer.toString(carInterval)).append("分");
                if (carUnlocked) {
                    ssb.append(" · ");
                    appendColoredText(ssb, "未落锁", GeelyFormatter.COLOR_ALERT_RED, true);
                }
                if (carUnclosed) {
                    ssb.append(" · ");
                    appendColoredText(ssb, "窗盖未关", GeelyFormatter.COLOR_ALERT_RED, true);
                }
                subtitle = ssb;
            } else {
                subtitle = "未登录 · 点击绑定车辆";
            }
            String rightValue = GeelyFormatter.formatRangeNumber(carRange) + " KM";
            addWidgetRow(density, carStyle, "续航", 0xFF10B981, carName,
                    subtitle, rightValue, GeelyConfigActivity.class, widgetId);
        }
    }

    private static void appendColoredText(SpannableStringBuilder ssb, String text, int color, boolean bold) {
        int start = ssb.length();
        ssb.append(text);
        int end = ssb.length();
        ssb.setSpan(new ForegroundColorSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (bold) {
            ssb.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    private void addWidgetRow(float density, WidgetConfig cfg, String typeTag, int tagColor,
                              String title, CharSequence subtitle, String rightValue,
                              final Class<?> targetActivity, final int widgetId) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        int padH = Math.round(16 * density);
        int padV = Math.round(14 * density);
        card.setPadding(padH, padV, padH, padV);
        card.setBackground(makeCardBg(density));

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        cardLp.bottomMargin = Math.round(10 * density);
        card.setLayoutParams(cardLp);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView badge = new TextView(this);
        badge.setText(typeTag);
        badge.setTextSize(10f);
        badge.setTextColor(tagColor);
        badge.setPadding(Math.round(6 * density), Math.round(2 * density),
                Math.round(6 * density), Math.round(2 * density));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(6 * density);
        badgeBg.setColor((tagColor & 0x00FFFFFF) | 0x1F000000);
        badge.setBackground(badgeBg);
        titleRow.addView(badge);

        TextView titleTv = new TextView(this);
        titleTv.setText(title);
        titleTv.setTextSize(15f);
        titleTv.setTextColor(getColor(R.color.text_primary));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        titleLp.leftMargin = Math.round(8 * density);
        titleTv.setLayoutParams(titleLp);
        titleRow.addView(titleTv);

        left.addView(titleRow);

        TextView dateTv = new TextView(this);
        dateTv.setText(subtitle);
        dateTv.setTextSize(12f);
        dateTv.setTextColor(getColor(R.color.text_secondary));
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = Math.round(4 * density);
        dateTv.setLayoutParams(subLp);
        left.addView(dateTv);

        TextView valueTv = new TextView(this);
        valueTv.setText(WidgetRenderer.applyFont(rightValue, cfg));
        valueTv.setTextSize(18f);
        valueTv.setTextColor(cfg.getAccentColor() == 0xFFFFFFFF
                ? getColor(R.color.text_primary) : cfg.getAccentColor());
        LinearLayout.LayoutParams valLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        valLp.leftMargin = Math.round(10 * density);
        valueTv.setLayoutParams(valLp);

        card.addView(left);
        card.addView(valueTv);

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(MainActivity.this, targetActivity);
                intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
                startActivity(intent);
            }
        });

        listContainer.addView(card);
    }

    private void refreshSharedList() {
        sharedListContainer.removeAllViews();
        List<SharedItem> items = SharedItemStore.loadAll(this);
        txtSharedCount.setText("已收集 (" + items.size() + ")");
        btnClearShared.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);

        String lastDiag = SharedItemStore.loadLastReceiveLog(this);
        if (lastDiag != null && !lastDiag.trim().isEmpty()) {
            txtReceiveDiag.setVisibility(View.VISIBLE);
            txtReceiveDiag.setText("最近接收记录：" + lastDiag);
        } else {
            txtReceiveDiag.setVisibility(View.GONE);
        }

        if (items.isEmpty()) {
            sharedEmptyHint.setVisibility(View.VISIBLE);
            return;
        }
        sharedEmptyHint.setVisibility(View.GONE);

        float density = getResources().getDisplayMetrics().density;
        for (final SharedItem item : items) {
            sharedListContainer.addView(buildSharedItemCard(item, density));
        }
    }

    private View buildSharedItemCard(final SharedItem item, float density) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(14 * density);
        card.setPadding(pad, pad, pad, pad);
        card.setBackground(makeCardBg(density));

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        cardLp.bottomMargin = Math.round(12 * density);
        card.setLayoutParams(cardLp);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView badge = new TextView(this);
        badge.setText(SharedItemParser.getTypeLabel(item.type));
        badge.setTextSize(11f);
        badge.setTextColor(Color.WHITE);
        badge.setPadding(Math.round(8 * density), Math.round(3 * density),
                Math.round(8 * density), Math.round(3 * density));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(6 * density);
        badgeBg.setColor(SharedItemParser.getTypeColor(item.type));
        badge.setBackground(badgeBg);
        header.addView(badge);

        TextView timeTv = new TextView(this);
        timeTv.setText(item.createdAt > 0 ? timeFmt.format(new Date(item.createdAt)) : "");
        timeTv.setTextSize(11f);
        timeTv.setTextColor(getColor(R.color.text_secondary));
        LinearLayout.LayoutParams timeLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        timeLp.leftMargin = Math.round(8 * density);
        timeTv.setLayoutParams(timeLp);
        header.addView(timeTv);

        // NotifyHub 转发状态小徽章
        if (!SharedItem.SYNC_NONE.equals(item.memosStatus)) {
            TextView syncBadge = new TextView(this);
            int badgeColor = 0xFF64748B;
            String syncLabel = SharedItemParser.TYPE_WECHAT_VIDEO.equals(item.type) ? "解析直链中…" : "转发中";
            if (SharedItem.SYNC_SYNCED.equals(item.memosStatus)) {
                badgeColor = 0xFF10B981;
                syncLabel = item.hasVideoUrl() ? "已获直链" : "已发 NotifyHub";
            } else if (SharedItem.SYNC_FAILED.equals(item.memosStatus)) {
                badgeColor = 0xFFEF4444;
                syncLabel = "转发失败";
            }
            syncBadge.setText(syncLabel);
            syncBadge.setTextSize(10f);
            syncBadge.setTextColor(badgeColor);
            header.addView(syncBadge);
        }
        card.addView(header);

        TextView titleTv = new TextView(this);
        titleTv.setText(item.title);
        titleTv.setTextSize(15f);
        titleTv.setTextColor(getColor(R.color.text_primary));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        titleLp.topMargin = Math.round(8 * density);
        titleTv.setLayoutParams(titleLp);
        card.addView(titleTv);

        if (item.hasUrl() || (!item.isMedia() && item.text != null && !item.text.isEmpty())) {
            TextView subTv = new TextView(this);
            String body = item.hasUrl() ? item.url : item.text;
            subTv.setText(body);
            subTv.setTextSize(12f);
            subTv.setTextColor(item.hasUrl() ? getColor(R.color.accent_blue) : getColor(R.color.text_secondary));
            subTv.setMaxLines(2);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            subLp.topMargin = Math.round(4 * density);
            subTv.setLayoutParams(subLp);
            card.addView(subTv);
        }

        // 转发失败时展示具体错误原因；视频号未获直链时展示服务端提示
        if (SharedItem.SYNC_FAILED.equals(item.memosStatus)
                && item.memosMessage != null && !item.memosMessage.isEmpty()) {
            TextView errTv = new TextView(this);
            errTv.setText("失败原因：" + item.memosMessage);
            errTv.setTextSize(11f);
            errTv.setTextColor(0xFFEF4444);
            errTv.setMaxLines(3);
            LinearLayout.LayoutParams errLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            errLp.topMargin = Math.round(4 * density);
            errTv.setLayoutParams(errLp);
            card.addView(errTv);
        } else if (SharedItem.SYNC_SYNCED.equals(item.memosStatus)
                && SharedItemParser.TYPE_WECHAT_VIDEO.equals(item.type)
                && !item.hasVideoUrl()
                && item.memosMessage != null && !item.memosMessage.isEmpty()) {
            TextView noteTv = new TextView(this);
            noteTv.setText("提示：" + item.memosMessage);
            noteTv.setTextSize(11f);
            noteTv.setTextColor(0xFFD97706);
            noteTv.setMaxLines(3);
            LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            noteLp.topMargin = Math.round(4 * density);
            noteTv.setLayoutParams(noteLp);
            card.addView(noteTv);
        }

        // 已获取远端无水印 MP4 直链时在卡片内醒目展示并单开专属操作行（避免小屏拥挤溢出）
        if (item.hasVideoUrl()) {
            String prefix = "🎬 无水印直链";
            if (item.memosMessage != null) {
                int lp = item.memosMessage.indexOf('（');
                int rp = item.memosMessage.indexOf('）');
                if (lp >= 0 && rp > lp) {
                    prefix += item.memosMessage.substring(lp, rp + 1);
                }
            }
            TextView videoUrlTv = new TextView(this);
            videoUrlTv.setText(prefix + "：" + item.videoUrl);
            videoUrlTv.setTextSize(12f);
            videoUrlTv.setTextColor(0xFF10B981);
            videoUrlTv.setMaxLines(2);
            LinearLayout.LayoutParams vLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            vLp.topMargin = Math.round(6 * density);
            videoUrlTv.setLayoutParams(vLp);
            videoUrlTv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openUrl(item.videoUrl);
                }
            });
            card.addView(videoUrlTv);

            LinearLayout videoActions = new LinearLayout(this);
            videoActions.setOrientation(LinearLayout.HORIZONTAL);
            videoActions.setGravity(Gravity.END);
            LinearLayout.LayoutParams vaLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            vaLp.topMargin = Math.round(6 * density);
            videoActions.setLayoutParams(vaLp);
            videoActions.addView(makeActionChip("播放直链", 0xFF10B981, density,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            openUrl(item.videoUrl);
                        }
                    }));
            videoActions.addView(makeActionChip("复制直链", getColor(R.color.accent_blue), density,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            copyText(item.videoUrl);
                        }
                    }));
            card.addView(videoActions);
        }

        if (item.isMedia() && item.filePath != null && new File(item.filePath).exists()) {
            ImageView thumb = new ImageView(this);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            LinearLayout.LayoutParams thumbLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    Math.round(160 * density)
            );
            thumbLp.topMargin = Math.round(10 * density);
            thumb.setLayoutParams(thumbLp);
            thumb.setBackgroundColor(0x22000000);

            Bitmap bmp = loadThumbnail(item);
            if (bmp != null) {
                thumb.setImageBitmap(bmp);
            }
            card.addView(thumb);
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        actLp.topMargin = Math.round(10 * density);
        actions.setLayoutParams(actLp);

        if (item.isMedia()) {
            String openLabel = SharedItemParser.TYPE_VIDEO.equals(item.type) ? "播放视频" : "查看图片";
            actions.addView(makeActionChip(openLabel, getColor(R.color.accent_blue), density,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            openMediaPreview(item);
                        }
                    }));
        } else if (item.hasUrl()) {
            if (SharedItemParser.TYPE_WECHAT_VIDEO.equals(item.type)
                    && SharedItem.SYNC_SYNCED.equals(item.memosStatus)
                    && !item.hasVideoUrl()) {
                actions.addView(makeActionChip("获取直链", 0xFF10B981, density,
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                triggerVideoUrlRefresh(item);
                            }
                        }));
            }
            String syncText = SharedItem.SYNC_SYNCED.equals(item.memosStatus) ? "重发"
                    : (SharedItem.SYNC_FAILED.equals(item.memosStatus) ? "重试" : "发到 NotifyHub");
            actions.addView(makeActionChip(syncText, 0xFF10B981, density,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            triggerNotifyHubForward(item);
                        }
                    }));
            actions.addView(makeActionChip("打开链接", getColor(R.color.accent_blue), density,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            openUrl(item.url);
                        }
                    }));
        }

        if (!item.isMedia()) {
            final String copyValue = item.hasUrl() ? item.url : item.text;
            if (copyValue != null && !copyValue.isEmpty()) {
                actions.addView(makeActionChip("复制", getColor(R.color.text_secondary), density,
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                copyText(copyValue);
                            }
                        }));
            }
        }

        actions.addView(makeActionChip("删除", 0xFFEF4444, density,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        SharedItemStore.deleteById(MainActivity.this, item.id);
                        refreshSharedList();
                    }
                }));

        card.addView(actions);

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (item.isMedia()) {
                    openMediaPreview(item);
                } else if (item.hasUrl()) {
                    openUrl(item.url);
                } else if (item.text != null && !item.text.isEmpty()) {
                    copyText(item.text);
                }
            }
        });

        return card;
    }

    private Bitmap loadThumbnail(SharedItem item) {
        if (SharedItemParser.TYPE_IMAGE.equals(item.type)) {
            return SharePreviewActivity.decodeSampledBitmap(item.filePath, 640, 480);
        }
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(item.filePath);
            return retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
        } catch (Throwable t) {
            return null;
        } finally {
            try {
                retriever.release();
            } catch (Throwable ignored) {
            }
        }
    }

    private TextView makeActionChip(String label, int textColor, float density, View.OnClickListener listener) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(12f);
        tv.setTextColor(textColor);
        int ph = Math.round(10 * density);
        int pv = Math.round(5 * density);
        tv.setPadding(ph, pv, ph, pv);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.leftMargin = Math.round(8 * density);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(listener);
        return tv;
    }

    private GradientDrawable makeCardBg(float density) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(14 * density);
        bg.setColor(getColor(R.color.surface_card));
        bg.setStroke(Math.round(1 * density), getColor(R.color.card_stroke));
        return bg;
    }

    private void openUrl(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "无法打开链接", Toast.LENGTH_SHORT).show();
        }
    }

    private void openMediaPreview(SharedItem item) {
        Intent intent = new Intent(this, SharePreviewActivity.class);
        intent.putExtra(SharePreviewActivity.EXTRA_TYPE, item.type);
        intent.putExtra(SharePreviewActivity.EXTRA_PATH, item.filePath);
        intent.putExtra(SharePreviewActivity.EXTRA_TITLE, item.title);
        startActivity(intent);
    }

    private void copyText(String value) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("1倒计时", value));
            Toast.makeText(this, "已复制到剪贴板", Toast.LENGTH_SHORT).show();
        }
    }

    private void importFromClipboard() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null || !cm.hasPrimaryClip()) {
            Toast.makeText(this, "剪贴板为空，请先在微信复制链接或文字", Toast.LENGTH_SHORT).show();
            return;
        }
        ClipData clip = cm.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) {
            Toast.makeText(this, "剪贴板为空", Toast.LENGTH_SHORT).show();
            return;
        }
        CharSequence cs = clip.getItemAt(0).coerceToText(this);
        String text = cs == null ? "" : cs.toString().trim();
        if (text.isEmpty()) {
            Toast.makeText(this, "剪贴板中没有可用文本", Toast.LENGTH_SHORT).show();
            return;
        }
        SharedItemParser.ParsedText parsed = SharedItemParser.parseText("", text);
        SharedItem item = new SharedItem(
                UUID.randomUUID().toString(),
                parsed.type,
                parsed.title,
                parsed.text,
                parsed.url,
                "",
                System.currentTimeMillis()
        );
        java.util.ArrayList<SharedItem> list = new java.util.ArrayList<>();
        list.add(item);
        int added = SharedItemStore.prependUniqueByUrl(this, list);
        refreshSharedList();
        if (added > 0) {
            Toast.makeText(this, "已导入：" + SharedItemParser.getTypeLabel(parsed.type), Toast.LENGTH_SHORT).show();
            NotifyHubConfig nhCfg = NotifyHubPreferences.load(this);
            if (nhCfg.isConfigured() && nhCfg.autoForward && item.hasUrl()) {
                triggerNotifyHubForward(item);
            }
        } else {
            Toast.makeText(this, "该链接已存在，未重复添加", Toast.LENGTH_SHORT).show();
        }
    }

    private void triggerNotifyHubForward(final SharedItem item) {
        NotifyHubConfig cfg = NotifyHubPreferences.load(this);
        if (!cfg.isConfigured()) {
            Toast.makeText(this, "请先在“NotifyHub 转发设置”中填写 Hook 地址", Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, NotifyHubSettingsActivity.class));
            return;
        }
        Toast.makeText(this, "正在转发链接至 NotifyHub…", Toast.LENGTH_SHORT).show();
        NotifyHubForwardManager.forwardItemAsync(this, item, new NotifyHubForwardManager.Callback() {
            @Override
            public void onComplete(final boolean success, final String message) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        refreshSharedList();
                        Toast.makeText(MainActivity.this,
                                (success ? "✓ " : "✗ ") + message, Toast.LENGTH_LONG).show();
                    }
                });
            }
        });
        refreshSharedList();
    }

    private void triggerVideoUrlRefresh(final SharedItem item) {
        NotifyHubConfig cfg = NotifyHubPreferences.load(this);
        if (!cfg.isConfigured()) {
            Toast.makeText(this, "请先在“NotifyHub 转发设置”中填写 Hook 地址", Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, NotifyHubSettingsActivity.class));
            return;
        }
        Toast.makeText(this, "正在向 NotifyHub 获取无水印视频直链…", Toast.LENGTH_SHORT).show();
        NotifyHubForwardManager.refreshVideoUrlAsync(this, item, new NotifyHubForwardManager.Callback() {
            @Override
            public void onComplete(final boolean success, final String message) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        refreshSharedList();
                        Toast.makeText(MainActivity.this,
                                (success ? "✓ " : "✗ ") + message, Toast.LENGTH_LONG).show();
                    }
                });
            }
        });
        refreshSharedList();
    }
}
