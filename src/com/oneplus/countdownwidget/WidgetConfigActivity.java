package com.oneplus.countdownwidget;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;

/**
 * 桌面倒计时小工具配置页：在 Nova Launcher 添加或点击已有小工具时弹出，支持实时预览。
 */
public class WidgetConfigActivity extends Activity {

    private int appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
    private boolean isNewWidget = false;

    private EditText editTitle;
    private Button btnPickDate;
    private RadioGroup radioTheme;
    private SeekBar seekAlpha;
    private TextView txtAlphaValue;
    private Switch switchShowUnit;
    private SeekBar seekFontScale;
    private TextView txtFontScaleValue;
    private LinearLayout layoutFontRow;
    private LinearLayout layoutAccentRow;
    private LinearLayout layoutAlignGrid;

    // 预览区域视图
    private View previewCard;
    private TextView previewTitle;
    private TextView previewStatus;
    private TextView previewDays;
    private TextView previewUnit;
    private TextView previewDate;

    private LocalDate selectedDate;
    private int selectedTheme = WidgetConfig.THEME_SYSTEM;
    private int selectedAlpha = WidgetConfig.DEFAULT_BG_ALPHA;
    private int selectedAccent = WidgetConfig.DEFAULT_ACCENT_INDEX;
    private boolean selectedShowUnit = WidgetConfig.DEFAULT_SHOW_UNIT;
    private int selectedFontScale = WidgetConfig.DEFAULT_FONT_SCALE;
    private int selectedFontFamily = WidgetConfig.DEFAULT_FONT_FAMILY_INDEX;
    private int selectedAlign = WidgetConfig.DEFAULT_TEXT_ALIGN;
    private final View[] accentDots = new View[WidgetConfig.ACCENT_COLORS.length];
    private final TextView[] fontChips = new TextView[WidgetConfig.FONT_FAMILIES.length];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 默认返回 CANCELED，确保用户未点保存时不会留下空白小工具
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

        isNewWidget = !WidgetPreferences.exists(this, appWidgetId);
        WidgetConfig config = isNewWidget
                ? WidgetConfig.createDefault(appWidgetId)
                : WidgetPreferences.load(this, appWidgetId);

        selectedDate = CountdownFormatter.parseDate(
                config.targetDate, LocalDate.parse(WidgetConfig.DEFAULT_DATE));
        selectedTheme = config.themeMode;
        selectedAlpha = config.bgAlpha;
        selectedAccent = config.accentIndex;
        selectedShowUnit = config.showUnit;
        selectedFontScale = config.fontScalePercent;
        selectedFontFamily = config.fontFamilyIndex;
        selectedAlign = config.textAlign;

        setContentView(R.layout.activity_config);
        bindViews();
        populateInitialState(config);
        bindListeners();
        updatePreview();
    }

    private void bindViews() {
        editTitle = findViewById(R.id.edit_title);
        btnPickDate = findViewById(R.id.btn_pick_date);
        radioTheme = findViewById(R.id.radio_theme);
        seekAlpha = findViewById(R.id.seek_alpha);
        txtAlphaValue = findViewById(R.id.txt_alpha_value);
        switchShowUnit = findViewById(R.id.switch_show_unit);
        seekFontScale = findViewById(R.id.seek_font_scale);
        txtFontScaleValue = findViewById(R.id.txt_font_scale_value);
        layoutFontRow = findViewById(R.id.layout_font_row);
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

        previewCard = findViewById(R.id.preview_card);
        previewTitle = findViewById(R.id.preview_title);
        previewStatus = findViewById(R.id.preview_status);
        previewDays = findViewById(R.id.preview_days);
        previewUnit = findViewById(R.id.preview_unit);
        previewDate = findViewById(R.id.preview_date);

        buildFontChips();
        buildAccentPaletteDots();
    }

    private void buildFontChips() {
        layoutFontRow.removeAllViews();
        float density = getResources().getDisplayMetrics().density;
        int padH = Math.round(14 * density);
        int padV = Math.round(8 * density);
        int margin = Math.round(8 * density);

        for (int i = 0; i < WidgetConfig.FONT_FAMILIES.length; i++) {
            final int index = i;
            TextView chip = new TextView(this);
            WidgetConfig temp = new WidgetConfig(0, "x", WidgetConfig.DEFAULT_DATE,
                    selectedTheme, selectedAlpha, selectedAccent, true, 100, i);
            chip.setText(WidgetRenderer.applyFont(WidgetConfig.FONT_NAMES[i], temp));
            chip.setTextSize(13f);
            chip.setPadding(padH, padV, padH, padV);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.setMargins(0, 0, margin, 0);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectedFontFamily = index;
                    refreshFontChipStyles();
                    updatePreview();
                }
            });
            fontChips[i] = chip;
            layoutFontRow.addView(chip);
        }
    }

    private void refreshFontChipStyles() {
        float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < fontChips.length; i++) {
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(10 * density);
            if (i == selectedFontFamily) {
                gd.setColor(0x223B82F6);
                gd.setStroke(Math.round(2 * density), getColor(R.color.accent_blue));
                fontChips[i].setTextColor(getColor(R.color.accent_blue));
            } else {
                gd.setColor(getColor(R.color.input_bg));
                gd.setStroke(Math.round(1 * density), getColor(R.color.card_stroke));
                fontChips[i].setTextColor(getColor(R.color.text_primary));
            }
            fontChips[i].setBackground(gd);
        }
    }

    private void buildAccentPaletteDots() {
        layoutAccentRow.removeAllViews();
        float density = getResources().getDisplayMetrics().density;
        int size = Math.round(34 * density);
        int margin = Math.round(10 * density);

        for (int i = 0; i < WidgetConfig.ACCENT_COLORS.length; i++) {
            final int index = i;
            View dot = new View(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.setMargins(0, 0, margin, 0);
            lp.gravity = Gravity.CENTER_VERTICAL;
            dot.setLayoutParams(lp);
            dot.setContentDescription(WidgetConfig.ACCENT_NAMES[i]);
            dot.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectedAccent = index;
                    refreshAccentDotBorders();
                    updatePreview();
                }
            });
            accentDots[i] = dot;
            layoutAccentRow.addView(dot);
        }
    }

    private void refreshAccentDotBorders() {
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

    private void populateInitialState(WidgetConfig config) {
        editTitle.setText(config.title);
        editTitle.setSelection(config.title.length());
        btnPickDate.setText(selectedDate.format(CountdownFormatter.ISO_FORMATTER));

        int checkedId = R.id.theme_system;
        if (selectedTheme == WidgetConfig.THEME_LIGHT) {
            checkedId = R.id.theme_light;
        } else if (selectedTheme == WidgetConfig.THEME_DARK) {
            checkedId = R.id.theme_dark;
        } else if (selectedTheme == WidgetConfig.THEME_TRANSPARENT) {
            checkedId = R.id.theme_transparent;
        }
        ((RadioButton) findViewById(checkedId)).setChecked(true);

        seekAlpha.setProgress(selectedAlpha);
        txtAlphaValue.setText(selectedAlpha + "%");
        seekAlpha.setEnabled(selectedTheme != WidgetConfig.THEME_TRANSPARENT);

        switchShowUnit.setChecked(selectedShowUnit);
        seekFontScale.setProgress(Math.max(0, Math.min(100, selectedFontScale - 60)));
        txtFontScaleValue.setText(selectedFontScale + "%");
        refreshFontChipStyles();
        refreshAccentDotBorders();
    }

    private void bindListeners() {
        editTitle.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updatePreview();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        btnPickDate.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openDatePicker();
            }
        });

        findViewById(R.id.preset_new_year).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editTitle.setText("2027 元旦");
                selectedDate = LocalDate.of(2027, 1, 1);
                btnPickDate.setText(selectedDate.format(CountdownFormatter.ISO_FORMATTER));
                updatePreview();
            }
        });

        findViewById(R.id.preset_spring).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editTitle.setText("2027 春节");
                selectedDate = LocalDate.of(2027, 2, 6);
                btnPickDate.setText(selectedDate.format(CountdownFormatter.ISO_FORMATTER));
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
                } else if (checkedId == R.id.theme_transparent) {
                    selectedTheme = WidgetConfig.THEME_TRANSPARENT;
                } else {
                    selectedTheme = WidgetConfig.THEME_SYSTEM;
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

        switchShowUnit.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                selectedShowUnit = isChecked;
                updatePreview();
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

    private void openDatePicker() {
        DatePickerDialog dialog = new DatePickerDialog(
                this,
                new DatePickerDialog.OnDateSetListener() {
                    @Override
                    public void onDateSet(DatePicker view, int year, int month, int dayOfMonth) {
                        selectedDate = LocalDate.of(year, month + 1, dayOfMonth);
                        btnPickDate.setText(selectedDate.format(CountdownFormatter.ISO_FORMATTER));
                        updatePreview();
                    }
                },
                selectedDate.getYear(),
                selectedDate.getMonthValue() - 1,
                selectedDate.getDayOfMonth()
        );
        dialog.show();
    }

    private WidgetConfig buildCurrentConfig() {
        String title = editTitle.getText() != null ? editTitle.getText().toString().trim() : "";
        if (title.isEmpty()) {
            title = WidgetConfig.DEFAULT_TITLE;
        }
        return new WidgetConfig(
                appWidgetId,
                title,
                selectedDate.format(CountdownFormatter.ISO_FORMATTER),
                selectedTheme,
                selectedAlpha,
                selectedAccent,
                selectedShowUnit,
                selectedFontScale,
                selectedFontFamily,
                selectedAlign
        );
    }

    private void updatePreview() {
        WidgetConfig cfg = buildCurrentConfig();
        WidgetRenderer.Palette palette = WidgetRenderer.resolvePalette(this, cfg);
        CountdownFormatter.Result result = CountdownFormatter.format(LocalDate.now(), selectedDate);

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

        previewTitle.setText(WidgetRenderer.applyFont(cfg.title, cfg));
        previewTitle.setTextColor(palette.titleColor);

        previewStatus.setText(result.statusLabel);
        previewStatus.setTextColor(palette.subTextColor);

        String effectiveUnit = cfg.showUnit ? result.unitText : "";
        WidgetSizeCalculator.Metrics metrics = WidgetSizeCalculator.calculate(
                220, 84, result.valueText, effectiveUnit, cfg.fontScalePercent);

        previewDays.setText(WidgetRenderer.applyFont(result.valueText, cfg));
        previewDays.setTextColor(palette.valueColor);
        previewDays.setTextSize(TypedValue.COMPLEX_UNIT_SP, Math.min(metrics.daysSp, 52f));

        if (effectiveUnit.isEmpty()) {
            previewUnit.setVisibility(View.GONE);
        } else {
            previewUnit.setVisibility(View.VISIBLE);
            previewUnit.setText(WidgetRenderer.applyFont(effectiveUnit, cfg));
            previewUnit.setTextColor(palette.subTextColor);
            previewUnit.setTextSize(TypedValue.COMPLEX_UNIT_SP, Math.min(metrics.unitSp, 20f));
        }

        previewDate.setText(result.dateText);
        previewDate.setTextColor(palette.subTextColor);
    }

    private void saveAndFinish() {
        WidgetConfig config = buildCurrentConfig();
        WidgetPreferences.save(this, config);

        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        WidgetRenderer.updateWidget(this, manager, appWidgetId);
        RefreshScheduler.scheduleNextMidnight(this);

        Intent resultValue = new Intent();
        resultValue.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
        setResult(RESULT_OK, resultValue);
        finish();
    }
}
