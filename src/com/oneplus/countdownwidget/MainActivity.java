package com.oneplus.countdownwidget;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;

/**
 * 应用主界面：展示当前已放在桌面上的所有倒计时小工具及 Nova Launcher 添加指引。
 */
public class MainActivity extends Activity {

    private LinearLayout listContainer;
    private TextView emptyHint;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        listContainer = findViewById(R.id.widget_list_container);
        emptyHint = findViewById(R.id.txt_empty_hint);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshList();
    }

    private void refreshList() {
        listContainer.removeAllViews();
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        int[] widgetIds = manager.getAppWidgetIds(new ComponentName(this, CountdownWidgetProvider.class));

        if (widgetIds.length == 0) {
            emptyHint.setVisibility(View.VISIBLE);
            return;
        }
        emptyHint.setVisibility(View.GONE);

        float density = getResources().getDisplayMetrics().density;
        LocalDate today = LocalDate.now();

        for (final int widgetId : widgetIds) {
            WidgetConfig cfg = WidgetPreferences.load(this, widgetId);
            LocalDate target = CountdownFormatter.parseDate(
                    cfg.targetDate, LocalDate.parse(WidgetConfig.DEFAULT_DATE));
            CountdownFormatter.Result result = CountdownFormatter.format(today, target);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            int pad = Math.round(16 * density);
            card.setPadding(pad, pad, pad, pad);

            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(14 * density);
            bg.setColor(getColor(R.color.surface_card));
            bg.setStroke(Math.round(1 * density), getColor(R.color.card_stroke));
            card.setBackground(bg);

            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            cardLp.bottomMargin = Math.round(10 * density);
            card.setLayoutParams(cardLp);

            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            left.setLayoutParams(leftLp);

            TextView titleTv = new TextView(this);
            titleTv.setText(cfg.title);
            titleTv.setTextSize(16f);
            titleTv.setTextColor(getColor(R.color.text_primary));
            left.addView(titleTv);

            TextView dateTv = new TextView(this);
            dateTv.setText(result.statusLabel + " · 目标 " + result.dateText);
            dateTv.setTextSize(13f);
            dateTv.setTextColor(getColor(R.color.text_secondary));
            left.addView(dateTv);

            TextView daysTv = new TextView(this);
            daysTv.setText(result.valueText + (result.unitText.isEmpty() ? "" : " " + result.unitText));
            daysTv.setTextSize(20f);
            daysTv.setTextColor(cfg.getAccentColor() == 0xFFFFFFFF ? getColor(R.color.text_primary) : cfg.getAccentColor());

            card.addView(left);
            card.addView(daysTv);

            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Intent intent = new Intent(MainActivity.this, WidgetConfigActivity.class);
                    intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
                    startActivity(intent);
                }
            });

            listContainer.addView(card);
        }
    }
}
