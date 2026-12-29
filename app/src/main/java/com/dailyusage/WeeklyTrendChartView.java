package com.dailyusage;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

/**
 * Gráfico de linhas comparativo (Seg a Dom): mostra o tempo acumulado ao longo da semana
 * selecionada contra a curva acumulada da semana anterior.
 */
public class WeeklyTrendChartView extends View {

    private String[] days = { "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom" };

    private final long[] curCum = new long[7];
    private final long[] prevCum = new long[7];
    private int comparedDays = 7;

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint curLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint curFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint prevLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path linePath = new Path();
    private final Path fillPath = new Path();

    private int accentColor;
    private int prevColor;

    public WeeklyTrendChartView(Context context) {
        super(context);
        init(context);
    }

    public WeeklyTrendChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context ctx) {
        float d = ctx.getResources().getDisplayMetrics().density;
        float sp = ctx.getResources().getDisplayMetrics().scaledDensity;

        String[] resDays = ctx.getString(R.string.days_short).split(",");
        if (resDays.length == 7) days = resDays;

        accentColor = ctx.getColor(R.color.accent);
        int secondary = ctx.getColor(R.color.text_secondary);
        int track = ctx.getColor(R.color.track);
        prevColor = secondary;

        gridPaint.setColor(track);
        gridPaint.setStrokeWidth(1f * d);

        labelPaint.setColor(secondary);
        labelPaint.setTextSize(10.5f * sp);

        curLinePaint.setColor(accentColor);
        curLinePaint.setStyle(Paint.Style.STROKE);
        curLinePaint.setStrokeWidth(2.4f * d);
        curLinePaint.setStrokeCap(Paint.Cap.ROUND);
        curLinePaint.setStrokeJoin(Paint.Join.ROUND);

        curFillPaint.setColor(accentColor);
        curFillPaint.setAlpha(32);
        curFillPaint.setStyle(Paint.Style.FILL);

        prevLinePaint.setColor(prevColor);
        prevLinePaint.setAlpha(170);
        prevLinePaint.setStyle(Paint.Style.STROKE);
        prevLinePaint.setStrokeWidth(1.8f * d);
        prevLinePaint.setPathEffect(new DashPathEffect(new float[]{ 5f * d, 4f * d }, 0));
    }

    public void setData(long[] curDays, long[] prevDays, int activeDays) {
        this.comparedDays = Math.max(1, Math.min(7, activeDays));
        long cSum = 0;
        long pSum = 0;
        for (int i = 0; i < 7; i++) {
            if (i < comparedDays) cSum += curDays[i];
            pSum += prevDays[i];
            curCum[i] = cSum;
            prevCum[i] = pSum;
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float d = getResources().getDisplayMetrics().density;
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        long rawMax = Math.max(curCum[comparedDays - 1], prevCum[6]);
        long scaleMax = WeeklyBarChartView.niceMaxMs(rawMax);

        float leftPad = 36f * d;
        float rightPad = 12f * d;
        float topPad = 10f * d;
        float bottomPad = 22f * d;
        float chartW = w - leftPad - rightPad;
        float chartH = h - topPad - bottomPad;
        if (chartW <= 0 || chartH <= 0) return;

        labelPaint.setTextAlign(Paint.Align.LEFT);
        for (int step = 0; step <= 2; step++) {
            float ratio = step / 2f;
            float y = topPad + chartH * (1f - ratio);
            canvas.drawLine(leftPad, y, w - rightPad, y, gridPaint);
            long valMs = Math.round(scaleMax * ratio);
            canvas.drawText(WeeklyBarChartView.shortAxisLabel(valMs), 0f, y + 3.5f * d, labelPaint);
        }

        float stepX = chartW / 6f;
        float baseY = topPad + chartH;

        // Curva acumulada da semana anterior (7 pontos: Seg..Dom)
        linePath.reset();
        for (int i = 0; i < 7; i++) {
            float x = leftPad + stepX * i;
            float y = topPad + chartH * (1f - Math.min(1f, (float) prevCum[i] / scaleMax));
            if (i == 0) linePath.moveTo(x, y);
            else linePath.lineTo(x, y);
        }
        canvas.drawPath(linePath, prevLinePaint);

        dotPaint.setColor(prevColor);
        dotPaint.setAlpha(180);
        for (int i = 0; i < 7; i++) {
            float x = leftPad + stepX * i;
            float y = topPad + chartH * (1f - Math.min(1f, (float) prevCum[i] / scaleMax));
            canvas.drawCircle(x, y, 2.5f * d, dotPaint);
        }

        // Curva acumulada da semana selecionada (0..comparedDays-1)
        linePath.reset();
        fillPath.reset();
        for (int i = 0; i < comparedDays; i++) {
            float x = leftPad + stepX * i;
            float y = topPad + chartH * (1f - Math.min(1f, (float) curCum[i] / scaleMax));
            if (i == 0) {
                linePath.moveTo(x, y);
                fillPath.moveTo(x, baseY);
                fillPath.lineTo(x, y);
            } else {
                linePath.lineTo(x, y);
                fillPath.lineTo(x, y);
            }
            if (i == comparedDays - 1) {
                fillPath.lineTo(x, baseY);
                fillPath.close();
            }
        }
        if (comparedDays > 1) {
            canvas.drawPath(fillPath, curFillPaint);
            canvas.drawPath(linePath, curLinePaint);
        }

        dotPaint.setColor(accentColor);
        dotPaint.setAlpha(255);
        for (int i = 0; i < comparedDays; i++) {
            float x = leftPad + stepX * i;
            float y = topPad + chartH * (1f - Math.min(1f, (float) curCum[i] / scaleMax));
            canvas.drawCircle(x, y, 3.3f * d, dotPaint);
        }

        labelPaint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < 7; i++) {
            float x = leftPad + stepX * i;
            canvas.drawText(days[i], x, h - 5f * d, labelPaint);
        }
    }
}
