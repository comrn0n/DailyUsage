package com.dailyusage;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/**
 * Grade mensal estilo GitHub: cada quadrado representa um dia do mês atual.
 * Dias dentro do limite diário ficam destacados na cor padrão do app.
 */
public class MonthlyHeatmapView extends View {

    public interface OnDaySelectedListener {
        void onDaySelected(int dayOfMonth, long screenMs);
    }

    private String[] dayHeaders = { "S", "T", "Q", "Q", "S", "S", "D" };

    private int daysInMonth = 30;
    private int firstDayDow = 0; // 0 = Seg .. 6 = Dom
    private int todayDay = 1;
    private long limitMs = 0;
    private final long[] dayMs = new long[32]; // 1-indexed
    private int selectedDay = -1;

    private OnDaySelectedListener listener;

    private final Paint cellPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint headerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint numPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private int accentColor;
    private int trackColor;
    private int textPrimary;
    private int textSecondary;
    private int overLimitColor;

    public MonthlyHeatmapView(Context context) {
        super(context);
        init(context);
    }

    public MonthlyHeatmapView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context ctx) {
        float d = ctx.getResources().getDisplayMetrics().density;
        float sp = ctx.getResources().getDisplayMetrics().scaledDensity;

        accentColor = ctx.getColor(R.color.accent);
        trackColor = ctx.getColor(R.color.track);
        textPrimary = ctx.getColor(R.color.text_primary);
        textSecondary = ctx.getColor(R.color.text_secondary);
        overLimitColor = blend(trackColor, textSecondary, 0.35f);

        String[] resDays = ctx.getString(R.string.days_short).split(",");
        if (resDays.length == 7) {
            for (int i = 0; i < 7; i++) {
                dayHeaders[i] = resDays[i].substring(0, 1).toUpperCase();
            }
        }

        headerPaint.setColor(textSecondary);
        headerPaint.setTextSize(10f * sp);
        headerPaint.setTextAlign(Paint.Align.CENTER);

        numPaint.setTextSize(9.5f * sp);
        numPaint.setTextAlign(Paint.Align.CENTER);

        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(1.5f * d);
    }

    public void setOnDaySelectedListener(OnDaySelectedListener l) {
        this.listener = l;
    }

    public void setData(UsageCalculator.MonthHeatmap data, long limitMs) {
        if (data == null) return;
        this.daysInMonth = data.daysInMonth;
        this.firstDayDow = data.firstDayDow;
        this.todayDay = data.todayDay;
        this.limitMs = limitMs;
        System.arraycopy(data.dayScreenMs, 0, this.dayMs, 0, Math.min(data.dayScreenMs.length, this.dayMs.length));
        this.selectedDay = -1;
        requestLayout();
        invalidate();
    }

    private int rowCount() {
        return (firstDayDow + daysInMonth + 6) / 7;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float d = getResources().getDisplayMetrics().density;
        int w = MeasureSpec.getSize(widthMeasureSpec);
        float gap = 5f * d;
        float avail = Math.max(0, w - gap * 6);
        float cell = Math.min(34f * d, avail / 7f);
        float headerH = 18f * d;
        int rows = rowCount();
        int h = Math.round(headerH + rows * cell + Math.max(0, rows - 1) * gap + 4f * d);
        setMeasuredDimension(w, h);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) return true;
        if (event.getActionMasked() != MotionEvent.ACTION_UP) return super.onTouchEvent(event);

        float d = getResources().getDisplayMetrics().density;
        int w = getWidth();
        float gap = 5f * d;
        float cell = Math.min(34f * d, Math.max(0, w - gap * 6) / 7f);
        float gridW = 7f * cell + 6f * gap;
        float startX = (w - gridW) / 2f;
        float headerH = 18f * d;

        float x = event.getX() - startX;
        float y = event.getY() - headerH;
        if (x < 0 || y < 0) return true;

        int col = (int) (x / (cell + gap));
        int row = (int) (y / (cell + gap));
        if (col < 0 || col > 6 || row < 0 || row >= rowCount()) return true;

        int day = row * 7 + col - firstDayDow + 1;
        if (day < 1 || day > todayDay) return true;

        selectedDay = (selectedDay == day) ? -1 : day;
        invalidate();
        if (listener != null) {
            listener.onDaySelected(selectedDay, selectedDay > 0 ? dayMs[selectedDay] : 0L);
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float d = getResources().getDisplayMetrics().density;
        int w = getWidth();
        if (w <= 0) return;

        float gap = 5f * d;
        float cell = Math.min(34f * d, Math.max(0, w - gap * 6) / 7f);
        float gridW = 7f * cell + 6f * gap;
        float startX = (w - gridW) / 2f;
        float headerH = 18f * d;
        float radius = 6f * d;

        for (int c = 0; c < 7; c++) {
            float cx = startX + c * (cell + gap) + cell / 2f;
            canvas.drawText(dayHeaders[c], cx, 12f * d, headerPaint);
        }

        Paint.FontMetrics fm = numPaint.getFontMetrics();
        float textOffset = -(fm.ascent + fm.descent) / 2f;

        for (int day = 1; day <= daysInMonth; day++) {
            int idx = firstDayDow + (day - 1);
            int row = idx / 7;
            int col = idx % 7;

            float left = startX + col * (cell + gap);
            float top = headerH + row * (cell + gap);
            rect.set(left, top, left + cell, top + cell);

            long ms = dayMs[day];
            boolean isPastOrToday = day <= todayDay;
            boolean hasData = isPastOrToday && ms > 0;
            boolean withinLimit = limitMs > 0 && hasData && ms <= limitMs;
            boolean exceeded = limitMs > 0 && hasData && ms > limitMs;

            if (!isPastOrToday) {
                cellPaint.setColor(trackColor);
                cellPaint.setAlpha(110);
            } else if (limitMs > 0) {
                if (withinLimit) {
                    cellPaint.setColor(accentColor);
                    cellPaint.setAlpha(255);
                } else if (exceeded) {
                    cellPaint.setColor(overLimitColor);
                    cellPaint.setAlpha(160);
                } else {
                    cellPaint.setColor(trackColor);
                    cellPaint.setAlpha(220);
                }
            } else {
                cellPaint.setColor(hasData ? accentColor : trackColor);
                cellPaint.setAlpha(hasData ? 210 : 220);
            }
            canvas.drawRoundRect(rect, radius, radius, cellPaint);

            if (day == selectedDay || day == todayDay) {
                strokePaint.setColor(day == selectedDay ? textPrimary : accentColor);
                canvas.drawRoundRect(rect, radius, radius, strokePaint);
            }

            if (withinLimit || (limitMs <= 0 && hasData)) {
                numPaint.setColor(0xFFFFFFFF);
                numPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            } else {
                numPaint.setColor(isPastOrToday ? textSecondary : textSecondary);
                numPaint.setAlpha(isPastOrToday ? 210 : 110);
                numPaint.setTypeface(Typeface.DEFAULT);
            }
            canvas.drawText(String.valueOf(day), left + cell / 2f, top + cell / 2f + textOffset, numPaint);
            numPaint.setAlpha(255);
        }
    }

    private static int blend(int c1, int c2, float ratio) {
        float inv = 1f - ratio;
        int r = Math.round(((c1 >> 16) & 0xFF) * ratio + ((c2 >> 16) & 0xFF) * inv);
        int g = Math.round(((c1 >> 8) & 0xFF) * ratio + ((c2 >> 8) & 0xFF) * inv);
        int b = Math.round((c1 & 0xFF) * ratio + (c2 & 0xFF) * inv);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
