package com.oneplus.countdownwidget;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 通用九宫格文字对齐选择器（左上/上中/右上/左中/居中/右中/左下/下中/右下）。
 */
public final class WidgetAlignPicker {

    public interface OnAlignSelectedListener {
        void onAlignSelected(int alignIndex);
    }

    private WidgetAlignPicker() {
    }

    public static void buildGrid(
            final Context context,
            final LinearLayout container,
            int initialAlign,
            final OnAlignSelectedListener listener) {
        container.removeAllViews();
        container.setOrientation(LinearLayout.VERTICAL);

        final float density = context.getResources().getDisplayMetrics().density;
        final int gap = Math.round(6 * density);
        final int height = Math.round(36 * density);
        final TextView[] cells = new TextView[WidgetConfig.ALIGN_NAMES.length];
        final int[] current = new int[] {
                Math.max(0, Math.min(WidgetConfig.ALIGN_NAMES.length - 1, initialAlign))
        };

        for (int row = 0; row < 3; row++) {
            LinearLayout rowLayout = new LinearLayout(context);
            rowLayout.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            if (row > 0) {
                rowLp.topMargin = gap;
            }
            rowLayout.setLayoutParams(rowLp);

            for (int col = 0; col < 3; col++) {
                final int idx = row * 3 + col;
                TextView btn = new TextView(context);
                btn.setText(WidgetConfig.ALIGN_NAMES[idx]);
                btn.setTextSize(13f);
                btn.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, height, 1f);
                if (col > 0) {
                    lp.leftMargin = gap;
                }
                btn.setLayoutParams(lp);
                btn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        current[0] = idx;
                        refreshStyles(context, cells, current[0], density);
                        if (listener != null) {
                            listener.onAlignSelected(idx);
                        }
                    }
                });
                cells[idx] = btn;
                rowLayout.addView(btn);
            }
            container.addView(rowLayout);
        }

        refreshStyles(context, cells, current[0], density);
    }

    private static void refreshStyles(Context context, TextView[] cells, int selected, float density) {
        int normalText = context.getColor(R.color.text_primary);
        int normalBg = context.getColor(R.color.surface_card);
        int normalStroke = context.getColor(R.color.card_stroke);
        for (int i = 0; i < cells.length; i++) {
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(8 * density);
            if (i == selected) {
                gd.setColor(0xFF3B82F6);
                gd.setStroke(Math.round(1 * density), 0xFF3B82F6);
                cells[i].setTextColor(Color.WHITE);
            } else {
                gd.setColor(normalBg);
                gd.setStroke(Math.round(1 * density), normalStroke);
                cells[i].setTextColor(normalText);
            }
            cells[i].setBackground(gd);
        }
    }
}
