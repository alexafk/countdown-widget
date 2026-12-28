package com.oneplus.countdownwidget;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;

/**
 * “时钟 + 实时天气”桌面小工具配置页：支持在线城市搜索、热门城市一键选定、刷新频率与外观实时预览。
 */
public class WeatherWidgetConfigActivity extends Activity {

    private int appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;

    private View previewCard;
    private TextClock previewDate;
    private TextView previewSummary;
    private TextView previewDetail;

    private TextView txtSelectedCity;
    private EditText editCitySearch;
    private Button btnSearchCity;
    private LinearLayout layoutCityResults;
    private LinearLayout layoutHotCities;
    private RadioGroup radioInterval;
    private Switch switchHighLow;
    private RadioGroup radioTheme;
    private SeekBar seekAlpha;
    private TextView txtAlphaValue;
    private SeekBar seekFontScale;
    private TextView txtFontScaleValue;
    private LinearLayout layoutAccentRow;
    private LinearLayout layoutAlignGrid;

    private String selectedCity = WeatherConfig.DEFAULT_CITY;
    private double selectedLat = WeatherConfig.DEFAULT_LAT;
    private double selectedLon = WeatherConfig.DEFAULT_LON;
    private int selectedTheme = WeatherConfig.DEFAULT_THEME;
    private int selectedAlpha = WeatherConfig.DEFAULT_BG_ALPHA;
    private int selectedAccent = WeatherConfig.DEFAULT_ACCENT_INDEX;
    private int selectedFontScale = WeatherConfig.DEFAULT_FONT_SCALE;
    private int selectedFontFamily = WeatherConfig.DEFAULT_FONT_FAMILY;
    private int selectedInterval = WeatherConfig.DEFAULT_REFRESH_MINUTES;
    private boolean selectedHighLow = WeatherConfig.DEFAULT_SHOW_HIGH_LOW;
    private int selectedAlign = WeatherConfig.DEFAULT_TEXT_ALIGN;

    private double previewTemp = WeatherFormatter.UNKNOWN_TEMP;
    private int previewCode = WeatherFormatter.UNKNOWN_CODE;
    private boolean previewIsDay = true;
    private double previewMinT = WeatherFormatter.UNKNOWN_TEMP;
    private double previewMaxT = WeatherFormatter.UNKNOWN_TEMP;
    private long previewUpdatedAt = 0L;

    private final View[] accentDots = new View[WidgetConfig.ACCENT_COLORS.length];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setResult(RESULT_CANCELED);

        Intent intent = getIntent();
        if (intent != null && intent.getExtras() != null) {
            appWidgetId = intent.getExtras().getInt(
                    AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        }
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            Toast.makeText(this, "未找到小工具 ID", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        WeatherConfig cfg = WeatherPreferences.exists(this, appWidgetId)
                ? WeatherPreferences.load(this, appWidgetId)
                : WeatherConfig.createDefault(appWidgetId);

        selectedCity = cfg.cityName;
        selectedLat = cfg.latitude;
        selectedLon = cfg.longitude;
        selectedTheme = cfg.themeMode;
        selectedAlpha = cfg.bgAlpha;
        selectedAccent = cfg.accentIndex;
        selectedFontScale = cfg.fontScalePercent;
        selectedFontFamily = cfg.fontFamilyIndex;
        selectedInterval = cfg.refreshIntervalMinutes;
        selectedHighLow = cfg.showHighLow;
        selectedAlign = cfg.textAlign;

        previewTemp = cfg.cachedTemp;
        previewCode = cfg.cachedWeatherCode;
        previewIsDay = cfg.cachedIsDay;
        previewMinT = cfg.cachedMinTemp;
        previewMaxT = cfg.cachedMaxTemp;
        previewUpdatedAt = cfg.cachedUpdatedAt;

        setContentView(R.layout.activity_weather_config);
        bindViews();
        populateInitialState();
        bindListeners();
        updatePreview();

        // 若还没有缓存天气，打开配置页时顺手拉一次当前城市实时天气预览
        if (!cfg.hasCachedWeather()) {
            fetchPreviewWeather();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        AlarmMonitorService.syncState(this);
        ScreenRefreshMonitor.ensureRegistered(this);
    }

    private void bindViews() {
        previewCard = findViewById(R.id.weather_preview_card);
        previewDate = findViewById(R.id.preview_weather_date);
        previewSummary = findViewById(R.id.preview_weather_summary);
        previewDetail = findViewById(R.id.preview_weather_detail);

        txtSelectedCity = findViewById(R.id.txt_selected_city);
        editCitySearch = findViewById(R.id.edit_city_search);
        btnSearchCity = findViewById(R.id.btn_search_city);
        layoutCityResults = findViewById(R.id.layout_city_results);
        layoutHotCities = findViewById(R.id.layout_hot_cities);
        radioInterval = findViewById(R.id.radio_interval);
        switchHighLow = findViewById(R.id.switch_high_low);
        radioTheme = findViewById(R.id.radio_theme);
        seekAlpha = findViewById(R.id.seek_alpha);
        txtAlphaValue = findViewById(R.id.txt_alpha_value);
        seekFontScale = findViewById(R.id.seek_font_scale);
        txtFontScaleValue = findViewById(R.id.txt_font_scale_value);
        layoutAccentRow = findViewById(R.id.layout_accent_row);
        layoutAlignGrid = findViewById(R.id.layout_align_grid);
        WidgetAlignPicker.buildGrid(this, layoutAlignGrid, selectedAlign,
                new WidgetAlignPicker.OnAlignSelectedListener() {
                    @Override
                    public void onAlignSelected(int alignIndex) {
                        selectedAlign = alignIndex;
                        updatePreview();
                    }
                });

        buildHotCities();
        buildAccentDots();
    }

    private void buildHotCities() {
        layoutHotCities.removeAllViews();
        float density = getResources().getDisplayMetrics().density;
        int padH = Math.round(12 * density);
        int padV = Math.round(6 * density);
        int margin = Math.round(8 * density);

        for (final WeatherFormatter.CityPreset preset : WeatherFormatter.HOT_CITIES) {
            TextView chip = new TextView(this);
            chip.setText(preset.name);
            chip.setTextSize(12.5f);
            chip.setTextColor(getColor(R.color.text_primary));
            chip.setPadding(padH, padV, padH, padV);
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(10 * density);
            gd.setColor(getColor(R.color.surface_card));
            gd.setStroke(Math.round(1 * density), getColor(R.color.card_stroke));
            chip.setBackground(gd);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.rightMargin = margin;
            chip.setLayoutParams(lp);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    applyCity(preset.name, preset.lat, preset.lon);
                }
            });
            layoutHotCities.addView(chip);
        }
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

    private void populateInitialState() {
        updateCityLabel();

        if (selectedInterval <= 15) {
            ((RadioButton) findViewById(R.id.interval_15)).setChecked(true);
        } else if (selectedInterval >= 60) {
            ((RadioButton) findViewById(R.id.interval_60)).setChecked(true);
        } else {
            ((RadioButton) findViewById(R.id.interval_30)).setChecked(true);
        }
        switchHighLow.setChecked(selectedHighLow);

        int themeId = R.id.theme_transparent;
        if (selectedTheme == WidgetConfig.THEME_SYSTEM) {
            themeId = R.id.theme_system;
        } else if (selectedTheme == WidgetConfig.THEME_LIGHT) {
            themeId = R.id.theme_light;
        } else if (selectedTheme == WidgetConfig.THEME_DARK) {
            themeId = R.id.theme_dark;
        }
        ((RadioButton) findViewById(themeId)).setChecked(true);

        seekAlpha.setProgress(selectedAlpha);
        txtAlphaValue.setText(selectedAlpha + "%");
        seekAlpha.setEnabled(selectedTheme != WidgetConfig.THEME_TRANSPARENT);

        seekFontScale.setProgress(Math.max(0, Math.min(100, selectedFontScale - 60)));
        txtFontScaleValue.setText(selectedFontScale + "%");
        refreshAccentDots();
    }

    private void bindListeners() {
        btnSearchCity.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                searchCities();
            }
        });

        radioInterval.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                if (checkedId == R.id.interval_15) {
                    selectedInterval = 15;
                } else if (checkedId == R.id.interval_60) {
                    selectedInterval = 60;
                } else {
                    selectedInterval = 30;
                }
            }
        });

        switchHighLow.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                selectedHighLow = isChecked;
                updatePreview();
            }
        });

        radioTheme.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                if (checkedId == R.id.theme_light) {
                    selectedTheme = WidgetConfig.THEME_LIGHT;
                } else if (checkedId == R.id.theme_dark) {
                    selectedTheme = WidgetConfig.THEME_DARK;
                } else if (checkedId == R.id.theme_system) {
                    selectedTheme = WidgetConfig.THEME_SYSTEM;
                } else {
                    selectedTheme = WidgetConfig.THEME_TRANSPARENT;
                }
                seekAlpha.setEnabled(selectedTheme != WidgetConfig.THEME_TRANSPARENT);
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

        seekFontScale.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                selectedFontScale = 60 + progress;
                txtFontScaleValue.setText(selectedFontScale + "%");
                updatePreview();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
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
                saveAndFinish();
            }
        });
    }

    private void searchCities() {
        final String query = editCitySearch.getText() == null ? "" : editCitySearch.getText().toString().trim();
        if (query.isEmpty()) {
            Toast.makeText(this, "请输入要搜索的城市名", Toast.LENGTH_SHORT).show();
            return;
        }
        btnSearchCity.setEnabled(false);
        btnSearchCity.setText("搜索中…");
        layoutCityResults.removeAllViews();

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<WeatherFetcher.CityOption> results = WeatherFetcher.searchCities(query);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            btnSearchCity.setEnabled(true);
                            btnSearchCity.setText("搜索");
                            renderCityResults(results);
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            btnSearchCity.setEnabled(true);
                            btnSearchCity.setText("搜索");
                            Toast.makeText(WeatherWidgetConfigActivity.this,
                                    "搜索失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            }
        }).start();
    }

    private void renderCityResults(List<WeatherFetcher.CityOption> results) {
        layoutCityResults.removeAllViews();
        if (results == null || results.isEmpty()) {
            Toast.makeText(this, "未找到匹配城市，请换个关键字试试", Toast.LENGTH_SHORT).show();
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        int padH = Math.round(12 * density);
        int padV = Math.round(10 * density);

        for (final WeatherFetcher.CityOption opt : results) {
            TextView row = new TextView(this);
            row.setText(opt.getDisplayLabel());
            row.setTextSize(13.5f);
            row.setTextColor(getColor(R.color.text_primary));
            row.setPadding(padH, padV, padH, padV);

            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(8 * density);
            bg.setColor(getColor(R.color.surface_card));
            bg.setStroke(Math.round(1 * density), getColor(R.color.card_stroke));
            row.setBackground(bg);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.topMargin = Math.round(5 * density);
            row.setLayoutParams(lp);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    layoutCityResults.removeAllViews();
                    applyCity(opt.name, opt.latitude, opt.longitude);
                }
            });
            layoutCityResults.addView(row);
        }
    }

    private void applyCity(String name, double lat, double lon) {
        selectedCity = name;
        selectedLat = lat;
        selectedLon = lon;
        updateCityLabel();
        updatePreview();
        fetchPreviewWeather();
    }

    private void updateCityLabel() {
        txtSelectedCity.setText(String.format(
                Locale.US, "当前已选：%s (%.2f, %.2f)", selectedCity, selectedLat, selectedLon));
    }

    private void fetchPreviewWeather() {
        final double lat = selectedLat;
        final double lon = selectedLon;
        previewSummary.setText("正在获取天气…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final WeatherFetcher.WeatherData data = WeatherFetcher.fetchWeather(lat, lon);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            previewTemp = data.tempC;
                            previewCode = data.weatherCode;
                            previewIsDay = data.isDay;
                            previewMinT = data.minTempC;
                            previewMaxT = data.maxTempC;
                            previewUpdatedAt = data.fetchedAt;
                            updatePreview();
                        }
                    });
                } catch (Exception ignored) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            updatePreview();
                        }
                    });
                }
            }
        }).start();
    }

    private WeatherConfig buildCurrentConfig() {
        return new WeatherConfig(
                appWidgetId, selectedCity, selectedLat, selectedLon,
                selectedTheme, selectedAlpha, selectedAccent,
                selectedFontScale, selectedFontFamily,
                selectedInterval, selectedHighLow, selectedAlign,
                previewTemp, previewCode, previewIsDay,
                previewMinT, previewMaxT, previewUpdatedAt
        );
    }

    private void updatePreview() {
        WeatherConfig cfg = buildCurrentConfig();
        WidgetConfig styleCfg = cfg.toStyleConfig();
        WidgetRenderer.Palette palette = WidgetRenderer.resolvePalette(this, styleCfg);

        float density = getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(18 * density);
        if (palette.transparent) {
            bg.setColor(Color.TRANSPARENT);
            bg.setStroke(Math.round(1 * density), 0x44FFFFFF, 6 * density, 4 * density);
        } else {
            bg.setColor(palette.cardColor);
            bg.setStroke(Math.round(1 * density), palette.strokeColor);
        }
        previewCard.setBackground(bg);
        if (previewCard instanceof LinearLayout) {
            ((LinearLayout) previewCard).setGravity(WidgetRenderer.resolveGravity(selectedAlign));
        }

        float scale = Math.max(0.6f, Math.min(1.6f, selectedFontScale / 100f));
        previewDate.setTextColor(palette.transparent ? palette.valueColor : palette.titleColor);
        previewDate.setTextSize(TypedValue.COMPLEX_UNIT_SP, Math.min(34f, 22f * scale));

        previewSummary.setText(WeatherFormatter.formatWeatherSummary(previewTemp, previewCode, previewIsDay));
        previewSummary.setTextColor(palette.transparent ? 0xFFFFFFFF : palette.titleColor);
        previewSummary.setTextSize(TypedValue.COMPLEX_UNIT_SP, Math.min(30f, 18f * scale));

        previewDetail.setText(WeatherFormatter.formatHighLowOrCity(
                selectedCity, previewMinT, previewMaxT, selectedHighLow));
        previewDetail.setTextColor(palette.transparent ? 0xE6FFFFFF : palette.subTextColor);
        previewDetail.setTextSize(TypedValue.COMPLEX_UNIT_SP, Math.min(26f, 16f * scale));
    }

    private void saveAndFinish() {
        WeatherConfig cfg = buildCurrentConfig();
        WeatherPreferences.saveConfig(this, cfg);
        if (cfg.hasCachedWeather()) {
            WeatherPreferences.saveWeatherCache(
                    this, appWidgetId,
                    cfg.cachedTemp, cfg.cachedWeatherCode, cfg.cachedIsDay,
                    cfg.cachedMinTemp, cfg.cachedMaxTemp, cfg.cachedUpdatedAt
            );
        }

        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        WeatherWidgetRenderer.updateWidget(this, manager, appWidgetId);
        AlarmMonitorService.syncState(this);
        ScreenRefreshMonitor.ensureRegistered(this);
        WeatherWidgetRenderer.refreshAllIfStale(this, true);

        Intent resultValue = new Intent();
        resultValue.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
        setResult(RESULT_OK, resultValue);
        finish();
    }
}
