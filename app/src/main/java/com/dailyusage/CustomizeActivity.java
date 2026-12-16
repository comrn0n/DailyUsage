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
import android.widget.SeekBar;
import android.widget.TextView;

public class CustomizeActivity extends Activity {

    private static final String[] FONT_NAMES = { "Padrão", "Fina", "Negrito", "Condensada", "Serifa", "Mono" };
    private static final String[] SCALE_NAMES = { "Pequeno", "Médio", "Grande" };

    private TextView opacityValue;
    private SeekBar opacitySeek;
    private LinearLayout bgPalette, textPalette, accentPalette, fontGroup, scaleGroup;

    // Views do preview
    private ImageView pBg, pDot, pIcUnlock, pPillUnlocks, pBar;
    private TextView pTitle, pTotal, pUnlocks, pAppsLabel, pApps, pOutsideLabel, pOutside;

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
        bgPalette = findViewById(R.id.bg_palette);
        textPalette = findViewById(R.id.text_palette);
        accentPalette = findViewById(R.id.accent_palette);
        fontGroup = findViewById(R.id.font_group);
        scaleGroup = findViewById(R.id.scale_group);

        pBg = findViewById(R.id.w_bg);
        pDot = findViewById(R.id.w_dot);
        pIcUnlock = findViewById(R.id.w_ic_unlock);
        pPillUnlocks = findViewById(R.id.w_pill_unlocks);
        pBar = findViewById(R.id.w_bar);
        pTitle = findViewById(R.id.w_title);
        pTotal = findViewById(R.id.w_total);
        pUnlocks = findViewById(R.id.w_unlocks);
        pAppsLabel = findViewById(R.id.w_apps_label);
        pApps = findViewById(R.id.w_apps);
        pOutsideLabel = findViewById(R.id.w_outside_label);
        pOutside = findViewById(R.id.w_outside);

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
                WidgetPrefs.saveInt(CustomizeActivity.this, WidgetPrefs.KEY_BG_COLOR, WidgetPrefs.BG_PALETTE[0]);
                WidgetPrefs.saveInt(CustomizeActivity.this, WidgetPrefs.KEY_BG_ALPHA, 240);
                WidgetPrefs.saveInt(CustomizeActivity.this, WidgetPrefs.KEY_TEXT_COLOR, WidgetPrefs.TEXT_PALETTE[0]);
                WidgetPrefs.saveInt(CustomizeActivity.this, WidgetPrefs.KEY_ACCENT_COLOR, WidgetPrefs.ACCENT_PALETTE[0]);
                WidgetPrefs.saveInt(CustomizeActivity.this, WidgetPrefs.KEY_FONT, WidgetPrefs.FONT_DEFAULT);
                WidgetPrefs.saveInt(CustomizeActivity.this, WidgetPrefs.KEY_TEXT_SCALE, WidgetPrefs.SCALE_MEDIUM);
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

        buildColorRow(bgPalette, WidgetPrefs.BG_PALETTE, prefs.bgColor, WidgetPrefs.KEY_BG_COLOR);
        buildColorRow(textPalette, WidgetPrefs.TEXT_PALETTE, prefs.textColor, WidgetPrefs.KEY_TEXT_COLOR);
        buildColorRow(accentPalette, WidgetPrefs.ACCENT_PALETTE, prefs.accentColor, WidgetPrefs.KEY_ACCENT_COLOR);
        buildChipRow(fontGroup, FONT_NAMES, prefs.fontStyle, WidgetPrefs.KEY_FONT);
        buildChipRow(scaleGroup, SCALE_NAMES, prefs.textScale, WidgetPrefs.KEY_TEXT_SCALE);
    }

    private void buildColorRow(LinearLayout container, int[] colors, int selected, final String key) {
        container.removeAllViews();
        int size = dp(34);
        int margin = dp(10);
        for (final int color : colors) {
            View dot = new View(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.setMarginEnd(margin);
            dot.setLayoutParams(lp);

            GradientDrawable gd = new GradientDrawable();
            gd.setShape(GradientDrawable.OVAL);
            gd.setColor(color);
            if (color == selected) {
                gd.setStroke(dp(3), getColor(R.color.accent));
            } else {
                gd.setStroke(dp(1), 0x44888888);
            }
            dot.setBackground(gd);
            dot.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    WidgetPrefs.saveInt(CustomizeActivity.this, key, color);
                    rebuildControls();
                    applyAndRefreshWidgets(true);
                }
            });
            container.addView(dot);
        }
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
        int primary = prefs.textColor;
        int secondary = prefs.secondaryTextColor();
        float s = prefs.scaleFactor();
        Typeface tf = prefs.previewTypeface();

        pBg.setColorFilter(prefs.bgColor);
        pBg.setImageAlpha(prefs.bgAlpha);
        pDot.setColorFilter(prefs.accentColor);
        pIcUnlock.setColorFilter(prefs.accentColor);
        pPillUnlocks.setColorFilter(prefs.pillBgColor());

        long totalMs = sampleDay != null ? sampleDay.screenOnMs : 2 * 3600_000L + 15 * 60_000L;
        long appsMs = sampleDay != null ? sampleDay.totalMs : 1 * 3600_000L + 45 * 60_000L;
        long outsideMs = sampleDay != null ? sampleDay.outsideAppsMs() : 30 * 60_000L;
        int unlocks = sampleDay != null ? sampleDay.unlocks : 18;

        pTotal.setText(UsageCalculator.formatDuration(totalMs));
        pUnlocks.setText(String.valueOf(unlocks));
        pApps.setText(UsageCalculator.formatDuration(appsMs));
        pOutside.setText(UsageCalculator.formatDuration(outsideMs));

        int share = totalMs > 0 ? (int) (appsMs * 1000 / totalMs) : 650;
        pBar.setImageBitmap(prefs.createProgressBitmap(share, 1000));

        TextView[] primaries = { pTotal, pUnlocks, pApps, pOutside };
        for (TextView tv : primaries) { tv.setTextColor(primary); tv.setTypeface(tf); }
        TextView[] secondaries = { pTitle, pAppsLabel, pOutsideLabel };
        for (TextView tv : secondaries) { tv.setTextColor(secondary); tv.setTypeface(tf); }

        pTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f * s);
        pTotal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 27f * s);
        pUnlocks.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * s);
        pAppsLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f * s);
        pApps.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * s);
        pOutsideLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f * s);
        pOutside.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * s);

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
