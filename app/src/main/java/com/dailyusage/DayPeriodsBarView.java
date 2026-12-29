package com.dailyusage;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * Barra horizontal segmentada que mostra a proporção do tempo de tela ligada
 * nos 4 períodos do dia: Madrugada (00-06h), Manhã (06-12h), Tarde (12-18h) e Noite (18-24h).
 */
public class DayPeriodsBarView extends View {

    static final int[] COLORS = {
            0xFF818CF8, // Madrugada (índigo suave)
            0xFFFBBF24, // Manhã (âmbar)
            0xFF34D399, // Tarde (esmeralda)
            0xFFF472B6  // Noite (rosa suave)
    };

    private final long[] periods = new long[4];
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint segPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final RectF rect = new RectF();

    public DayPeriodsBarView(Context context) {
        super(context);
        init();
    }

    public DayPeriodsBarView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        trackPaint.setColor(0x2EFFFFFF);
    }

    public void setPeriods(long[] values) {
        if (values == null || values.length < 4) {
            for (int i = 0; i < 4; i++) periods[i] = 0;
        } else {
            System.arraycopy(values, 0, periods, 0, 4);
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float radius = h / 2f;
        rect.set(0, 0, w, h);
        canvas.drawRoundRect(rect, radius, radius, trackPaint);

        long total = 0;
        for (long v : periods) {
            if (v > 0) total += v;
        }
        if (total <= 0) return;

        int save = canvas.save();
        clipPath.reset();
        clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
        canvas.clipPath(clipPath);

        float x = 0f;
        for (int i = 0; i < 4; i++) {
            if (periods[i] <= 0) continue;
            float segW = (i == 3) ? (w - x) : (w * (float) periods[i] / total);
            if (segW < 1f) segW = 1f;
            segPaint.setColor(COLORS[i]);
            canvas.drawRect(x, 0, Math.min(w, x + segW), h, segPaint);
            x += segW;
        }
        canvas.restoreToCount(save);
    }
}
