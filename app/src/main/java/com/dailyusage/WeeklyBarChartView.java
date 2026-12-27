package com.dailyusage;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * Gráfico de barras agrupadas (Seg a Dom): compara cada dia da semana selecionada
 * com o mesmo dia da semana anterior, incluindo grade de horas e linha tracejada de média.
 */
public class WeeklyBarChartView extends View {

    private static final String[] DAYS = { "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom" };

    private final long[] current = new long[7];
    private final long[] previous = new long[7];
    private int comparedDays = 7;
    private boolean countMode = false;

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint curBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint prevBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint avgLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path avgPath = new Path();
    private final RectF rect = new RectF();

    public WeeklyBarChartView(Context context) {
        super(context);
        init(context);
    }

    public WeeklyBarChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context ctx) {
        float density = ctx.getResources().getDisplayMetrics().density;
        float sp = ctx.getResources().getDisplayMetrics().scaledDensity;

        int accent = ctx.getColor(R.color.accent);
        int secondary = ctx.getColor(R.color.text_secondary);
        int track = ctx.getColor(R.color.track);

        gridPaint.setColor(track);
        gridPaint.setStrokeWidth(1f * density);

        labelPaint.setColor(secondary);
        labelPaint.setTextSize(10.5f * sp);

        curBarPaint.setColor(accent);

        // Cor intermediária visível tanto no tema claro quanto no escuro para a semana anterior
        int prevColor = blend(secondary, track, 0.45f);
        prevBarPaint.setColor(prevColor);

        avgLinePaint.setColor(accent);
        avgLinePaint.setAlpha(150);
        avgLinePaint.setStyle(Paint.Style.STROKE);
        avgLinePaint.setStrokeWidth(1.2f * density);
        avgLinePaint.setPathEffect(new DashPathEffect(new float[]{ 5f * density, 4f * density }, 0));
    }

    public void setData(long[] curDays, long[] prevDays, int activeDays) {
        this.countMode = false;
        System.arraycopy(curDays, 0, current, 0, 7);
        System.arraycopy(prevDays, 0, previous, 0, 7);
        this.comparedDays = Math.max(1, Math.min(7, activeDays));
        invalidate();
    }

    public void setCountData(int[] curDays, int[] prevDays, int activeDays) {
        this.countMode = true;
        for (int i = 0; i < 7; i++) {
            current[i] = curDays[i];
            previous[i] = prevDays[i];
        }
        this.comparedDays = Math.max(1, Math.min(7, activeDays));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float d = getResources().getDisplayMetrics().density;
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        long rawMax = 0;
        long sumCur = 0;
        for (int i = 0; i < 7; i++) {
            if (i < comparedDays) {
                rawMax = Math.max(rawMax, current[i]);
                sumCur += current[i];
            }
            rawMax = Math.max(rawMax, previous[i]);
        }
        long scaleMax = countMode ? niceMaxCount(rawMax) : niceMaxMs(rawMax);

        float leftPad = 34f * d;
        float rightPad = 8f * d;
        float topPad = 10f * d;
        float bottomPad = 22f * d;
        float chartW = w - leftPad - rightPad;
        float chartH = h - topPad - bottomPad;
        if (chartW <= 0 || chartH <= 0) return;

        // 3 linhas horizontais de grade (0%, 50%, 100%)
        labelPaint.setTextAlign(Paint.Align.LEFT);
        for (int step = 0; step <= 2; step++) {
            float ratio = step / 2f;
            float y = topPad + chartH * (1f - ratio);
            canvas.drawLine(leftPad, y, w - rightPad, y, gridPaint);
            long val = Math.round(scaleMax * ratio);
            canvas.drawText(countMode ? String.valueOf(val) : shortAxisLabel(val), 0f, y + 3.5f * d, labelPaint);
        }

        // Linha tracejada da média da semana selecionada
        long avgCur = sumCur / comparedDays;
        if (avgCur > 0 && scaleMax > 0) {
            float avgY = topPad + chartH * (1f - Math.min(1f, (float) avgCur / scaleMax));
            avgPath.reset();
            avgPath.moveTo(leftPad, avgY);
            avgPath.lineTo(w - rightPad, avgY);
            canvas.drawPath(avgPath, avgLinePaint);
        }

        // Barras lado a lado por dia (anterior à esquerda, selecionada à direita)
        float slotW = chartW / 7f;
        float barW = Math.min(11f * d, slotW * 0.28f);
        float gap = 2.5f * d;
        float radius = 3.5f * d;
        float baseY = topPad + chartH;

        labelPaint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < 7; i++) {
            float cx = leftPad + slotW * (i + 0.5f);

            // Barra semana anterior
            if (previous[i] > 0 && scaleMax > 0) {
                float bh = Math.max(2f * d, chartH * Math.min(1f, (float) previous[i] / scaleMax));
                rect.set(cx - gap / 2f - barW, baseY - bh, cx - gap / 2f, baseY);
                canvas.drawRoundRect(rect, radius, radius, prevBarPaint);
            }

            // Barra semana selecionada (apenas dias já ocorridos)
            if (i < comparedDays && current[i] > 0 && scaleMax > 0) {
                float bh = Math.max(2f * d, chartH * Math.min(1f, (float) current[i] / scaleMax));
                rect.set(cx + gap / 2f, baseY - bh, cx + gap / 2f + barW, baseY);
                canvas.drawRoundRect(rect, radius, radius, curBarPaint);
            }

            canvas.drawText(DAYS[i], cx, h - 5f * d, labelPaint);
        }
    }

    static long niceMaxCount(long maxVal) {
        if (maxVal <= 10) return 10;
        long tens = (maxVal + 9) / 10;
        if (tens % 2 != 0) tens++;
        return tens * 10;
    }

    static long niceMaxMs(long maxMs) {
        long minScale = 60 * 60_000L; // mínimo 1h
        if (maxMs <= minScale) return minScale;
        long halfHours = (maxMs + 30 * 60_000L - 1) / (30 * 60_000L);
        if (halfHours % 2 != 0) halfHours++; // múltiplo par de 30min para dividir bem por 2
        return halfHours * 30 * 60_000L;
    }

    static String shortAxisLabel(long ms) {
        if (ms <= 0) return "0h";
        long totalMin = Math.round(ms / 60_000.0);
        long h = totalMin / 60;
        long m = totalMin % 60;
        if (h == 0) return m + "m";
        if (m == 0) return h + "h";
        return h + "h" + m;
    }

    private static int blend(int c1, int c2, float ratio) {
        float inv = 1f - ratio;
        int r = Math.round(((c1 >> 16) & 0xFF) * ratio + ((c2 >> 16) & 0xFF) * inv);
        int g = Math.round(((c1 >> 8) & 0xFF) * ratio + ((c2 >> 8) & 0xFF) * inv);
        int b = Math.round((c1 & 0xFF) * ratio + (c2 & 0xFF) * inv);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
