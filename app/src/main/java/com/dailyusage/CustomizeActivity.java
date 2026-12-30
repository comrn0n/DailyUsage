package com.dailyusage;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;

public class CustomizeActivity extends Activity {

    private static final String[] FONT_NAMES = { "Padrão", "Fina", "Negrito", "Condensada", "Serifa", "Mono" };
    private static final String[] SCALE_NAMES = { "Pequeno", "Médio", "Grande" };

    private TextView opacityValue;
    private SeekBar opacitySeek;
    private LinearLayout fontGroup, scaleGroup;

    // Views do preview
    private ImageView pBg, pDot, pIcUnlock, pPillUnlocks;
    private TextView pTitle, pTotal, pUnlocks, pUnlocksLabel;

    private UsageCalculator.DayUsage sampleDay;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_customize);

        findViewById(R.id.back_btn).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });

        opacityValue = findViewById(R.id.opacity_value);
        opacitySeek = findViewById(R.id.opacity_seek);
        fontGroup = findViewById(R.id.font_group);
        scaleGroup = findViewById(R.id.scale_group);

        pBg = findViewById(R.id.w_bg);
        pDot = findViewById(R.id.w_dot);
        pIcUnlock = findViewById(R.id.w_ic_unlock);
        pPillUnlocks = findViewById(R.id.w_pill_unlocks);
        pTitle = findViewById(R.id.w_title);
        pTotal = findViewById(R.id.w_total);
        pUnlocks = findViewById(R.id.w_unlocks);
        pUnlocksLabel = findViewById(R.id.w_unlocks_label);

        opacitySeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                opacityValue.setText(progress + "%");
                if (!fromUser) return;
                WidgetPrefs.saveInt(CustomizeActivity.this, WidgetPrefs.KEY_BG_ALPHA, Math.round(progress * 255f / 100f));
                applyAndRefreshWidgets(false);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) { WidgetUpdater.updateAll(getApplicationContext()); }
        });

        findViewById(R.id.reset_btn).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                WidgetPrefs.saveInt(CustomizeActivity.this, WidgetPrefs.KEY_BG_ALPHA, WidgetPrefs.DEFAULT_BG_ALPHA);
                WidgetPrefs.saveInt(CustomizeActivity.this, WidgetPrefs.KEY_FONT, WidgetPrefs.FONT_DEFAULT);
                WidgetPrefs.saveInt(CustomizeActivity.this, WidgetPrefs.KEY_TEXT_SCALE, WidgetPrefs.DEFAULT_TEXT_SCALE);
                rebuildControls();
                applyAndRefreshWidgets(true);
            }
        });

        loadSampleData();
        rebuildControls();
        applyAndRefreshWidgets(false);
    }

    private void loadSampleData() {
        new Thread(new Runnable() {
            @Override public void run() {
                if (UsageCalculator.hasPermission(getApplicationContext())) {
                    sampleDay = UsageCalculator.computeDay(getApplicationContext(), 0, false);
                }
                runOnUiThread(new Runnable() {
                    @Override public void run() { applyAndRefreshWidgets(false); }
                });
            }
        }).start();
    }

    private void rebuildControls() {
        WidgetPrefs prefs = WidgetPrefs.load(this);
        int pct = Math.round(prefs.bgAlpha * 100f / 255f);
        opacitySeek.setProgress(pct);
        opacityValue.setText(pct + "%");

        buildChipRow(fontGroup, FONT_NAMES, prefs.fontStyle, WidgetPrefs.KEY_FONT);
        buildChipRow(scaleGroup, SCALE_NAMES, prefs.textScale, WidgetPrefs.KEY_TEXT_SCALE);
    }

    private void buildChipRow(LinearLayout container, String[] labels, int selected, final String key) {
        container.removeAllViews();
        int margin = dp(8);
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView chip = new TextView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(margin);
            chip.setLayoutParams(lp);
            chip.setText(labels[i]);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(14), dp(8), dp(14), dp(8));

            boolean isSelected = idx == selected;
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(dp(16));
            gd.setColor(isSelected ? getColor(R.color.accent) : getColor(R.color.card));
            if (!isSelected) gd.setStroke(dp(1), 0x33888888);
            chip.setBackground(gd);
            chip.setTextColor(isSelected ? Color.WHITE : getColor(R.color.text_primary));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    WidgetPrefs.saveInt(CustomizeActivity.this, key, idx);
                    rebuildControls();
                    applyAndRefreshWidgets(true);
                }
            });
            container.addView(chip);
        }
    }

    private void applyAndRefreshWidgets(boolean updateRemote) {
        WidgetPrefs prefs = WidgetPrefs.load(this);
        int primary = getColor(R.color.widget_text_primary);
        int secondary = getColor(R.color.widget_text_secondary);
        int accent = getColor(R.color.widget_accent);
        float s = prefs.scaleFactor();
        Typeface tf = prefs.previewTypeface();

        pBg.setColorFilter(getColor(R.color.widget_bg));
        pBg.setImageAlpha(prefs.bgAlpha);
        pDot.setColorFilter(accent);
        pIcUnlock.setColorFilter(accent);
        pPillUnlocks.setColorFilter(getColor(R.color.widget_pill));

        long totalMs = sampleDay != null ? sampleDay.screenOnMs : 2 * 3600_000L + 15 * 60_000L;
        int unlocks = sampleDay != null ? sampleDay.unlocks : 18;

        pTotal.setText(UsageCalculator.formatDuration(totalMs));
        pUnlocks.setText(String.valueOf(unlocks));

        TextView[] primaries = { pTotal, pUnlocks };
        for (TextView tv : primaries) { tv.setTextColor(primary); tv.setTypeface(tf); }
        TextView[] secondaries = { pTitle, pUnlocksLabel };
        for (TextView tv : secondaries) { tv.setTextColor(secondary); tv.setTypeface(tf); }

        pTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f * s);
        pTotal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f * s);
        pUnlocks.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * s);
        pUnlocksLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * s);

        if (updateRemote) {
            new Thread(new Runnable() {
                @Override public void run() { WidgetUpdater.updateAll(getApplicationContext()); }
            }).start();
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
