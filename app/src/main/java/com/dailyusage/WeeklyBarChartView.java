package com.dailyusage;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/**
 * Gráfico de barras agrupadas (Seg a Dom): compara cada dia da semana selecionada
 * com o mesmo dia da semana anterior, com destaque e popup ao tocar nas barras.
 */
public class WeeklyBarChartView extends View {

    private String[] days = { "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom" };
    private String unlocksShort = "desbl.";

    private final long[] current = new long[7];
    private final long[] previous = new long[7];
    private int comparedDays = 7;
    private boolean countMode = false;

    private int selectedDay = -1;
    private boolean selectedIsCurrent = true;
    private float downX;
    private float downY;

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint curBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint prevBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint highlightGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint avgLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tooltipBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tooltipBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tooltipTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path avgPath = new Path();
    private final Path pointerPath = new Path();
    private final RectF rect = new RectF();
    private final RectF tooltipRect = new RectF();

    private int accentColor;
    private int prevColor;
    private int primaryTextColor;
    private int secondaryTextColor;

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

        String[] resDays = ctx.getString(R.string.days_short).split(",");
        if (resDays.length == 7) days = resDays;
        unlocksShort = ctx.getString(R.string.unlocks_short);

        accentColor = ctx.getColor(R.color.accent);
        primaryTextColor = ctx.getColor(R.color.text_primary);
        secondaryTextColor = ctx.getColor(R.color.text_secondary);
        int track = ctx.getColor(R.color.track);
        int cardBg = ctx.getColor(R.color.card);

        gridPaint.setColor(track);
        gridPaint.setStrokeWidth(1f * density);

        labelPaint.setColor(secondaryTextColor);
        labelPaint.setTextSize(10.5f * sp);

        curBarPaint.setColor(accentColor);

        // Cor intermediária visível tanto no tema claro quanto no escuro para a semana anterior
        prevColor = blend(secondaryTextColor, track, 0.45f);
        prevBarPaint.setColor(prevColor);

        highlightGlowPaint.setColor(accentColor);

        avgLinePaint.setColor(accentColor);
        avgLinePaint.setAlpha(150);
        avgLinePaint.setStyle(Paint.Style.STROKE);
        avgLinePaint.setStrokeWidth(1.2f * density);
        avgLinePaint.setPathEffect(new DashPathEffect(new float[]{ 5f * density, 4f * density }, 0));

        tooltipBgPaint.setColor(blend(cardBg, primaryTextColor, 0.92f));
        tooltipBgPaint.setShadowLayer(4f * density, 0f, 1.5f * density, 0x33000000);
        setLayerType(LAYER_TYPE_SOFTWARE, null);

        tooltipBorderPaint.setStyle(Paint.Style.STROKE);
        tooltipBorderPaint.setStrokeWidth(1.2f * density);

        tooltipTextPaint.setColor(primaryTextColor);
        tooltipTextPaint.setTextSize(11f * sp);
        tooltipTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        tooltipTextPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setData(long[] curDays, long[] prevDays, int activeDays) {
        this.countMode = false;
        System.arraycopy(curDays, 0, current, 0, 7);
        System.arraycopy(prevDays, 0, previous, 0, 7);
        this.comparedDays = Math.max(1, Math.min(7, activeDays));
        this.selectedDay = -1;
        invalidate();
    }

    public void setCountData(int[] curDays, int[] prevDays, int activeDays) {
        this.countMode = true;
        for (int i = 0; i < 7; i++) {
            current[i] = curDays[i];
            previous[i] = prevDays[i];
        }
        this.comparedDays = Math.max(1, Math.min(7, activeDays));
        this.selectedDay = -1;
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float d = getResources().getDisplayMetrics().density;
        int w = getWidth();
        float leftPad = 34f * d;
        float rightPad = 8f * d;
        float chartW = w - leftPad - rightPad;
        if (chartW <= 0) return super.onTouchEvent(event);

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                return true;
            case MotionEvent.ACTION_UP:
                float dx = Math.abs(event.getX() - downX);
                float dy = Math.abs(event.getY() - downY);
                if (dx > 12f * d || dy > 12f * d) return false;

                float x = event.getX();
                if (x < leftPad || x > w - rightPad) {
                    if (selectedDay != -1) {
                        selectedDay = -1;
                        invalidate();
                    }
                    return true;
                }

                float slotW = chartW / 7f;
                int day = Math.max(0, Math.min(6, (int) ((x - leftPad) / slotW)));
                float cx = leftPad + slotW * (day + 0.5f);
                boolean wantCurrent = x >= cx;

                boolean hasCur = day < comparedDays && current[day] > 0;
                boolean hasPrev = previous[day] > 0;

                if (wantCurrent && !hasCur && hasPrev) wantCurrent = false;
                else if (!wantCurrent && !hasPrev && hasCur) wantCurrent = true;

                if ((wantCurrent && !hasCur) || (!wantCurrent && !hasPrev)) {
                    selectedDay = -1;
                } else if (selectedDay == day && selectedIsCurrent == wantCurrent) {
                    selectedDay = -1;
                } else {
                    selectedDay = day;
                    selectedIsCurrent = wantCurrent;
                }
                invalidate();
                return true;
            default:
                return super.onTouchEvent(event);
        }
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
        float topPad = 28f * d;
        float bottomPad = 22f * d;
        float chartW = w - leftPad - rightPad;
        float chartH = h - topPad - bottomPad;
        if (chartW <= 0 || chartH <= 0) return;

        // 3 linhas horizontais de grade (0%, 50%, 100%)
        labelPaint.setTextAlign(Paint.Align.LEFT);
        labelPaint.setColor(secondaryTextColor);
        labelPaint.setTypeface(Typeface.DEFAULT);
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

        float selBarCenterX = 0f;
        float selBarTopY = 0f;
        long selValue = 0L;
        boolean hasSelection = selectedDay >= 0 && selectedDay < 7;

        labelPaint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < 7; i++) {
            float cx = leftPad + slotW * (i + 0.5f);

            // Barra semana anterior
            if (previous[i] > 0 && scaleMax > 0) {
                boolean isSel = hasSelection && selectedDay == i && !selectedIsCurrent;
                float bh = Math.max(2f * d, chartH * Math.min(1f, (float) previous[i] / scaleMax));
                float extraW = isSel ? 1.5f * d : 0f;
                float extraH = isSel ? 2.5f * d : 0f;
                float left = cx - gap / 2f - barW - extraW;
                float right = cx - gap / 2f + (isSel ? extraW * 0.4f : 0f);
                float top = Math.max(topPad - 4f * d, baseY - bh - extraH);

                if (isSel) {
                    highlightGlowPaint.setColor(prevColor);
                    highlightGlowPaint.setAlpha(70);
                    rect.set(left - 2.5f * d, top - 2.5f * d, right + 2.5f * d, baseY);
                    canvas.drawRoundRect(rect, radius + 2f * d, radius + 2f * d, highlightGlowPaint);
                    selBarCenterX = (left + right) / 2f;
                    selBarTopY = top;
                    selValue = previous[i];
                }

                prevBarPaint.setAlpha(hasSelection && !isSel ? 95 : 255);
                rect.set(left, top, right, baseY);
                canvas.drawRoundRect(rect, radius, radius, prevBarPaint);
            }

            // Barra semana selecionada (apenas dias já ocorridos)
            if (i < comparedDays && current[i] > 0 && scaleMax > 0) {
                boolean isSel = hasSelection && selectedDay == i && selectedIsCurrent;
                float bh = Math.max(2f * d, chartH * Math.min(1f, (float) current[i] / scaleMax));
                float extraW = isSel ? 1.5f * d : 0f;
                float extraH = isSel ? 2.5f * d : 0f;
                float left = cx + gap / 2f - (isSel ? extraW * 0.4f : 0f);
                float right = cx + gap / 2f + barW + extraW;
                float top = Math.max(topPad - 4f * d, baseY - bh - extraH);

                if (isSel) {
                    highlightGlowPaint.setColor(accentColor);
                    highlightGlowPaint.setAlpha(75);
                    rect.set(left - 2.5f * d, top - 2.5f * d, right + 2.5f * d, baseY);
                    canvas.drawRoundRect(rect, radius + 2f * d, radius + 2f * d, highlightGlowPaint);
                    selBarCenterX = (left + right) / 2f;
                    selBarTopY = top;
                    selValue = current[i];
                }

                curBarPaint.setAlpha(hasSelection && !isSel ? 95 : 255);
                rect.set(left, top, right, baseY);
                canvas.drawRoundRect(rect, radius, radius, curBarPaint);
            }

            if (hasSelection && selectedDay == i) {
                labelPaint.setColor(selectedIsCurrent ? accentColor : primaryTextColor);
                labelPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            } else {
                labelPaint.setColor(secondaryTextColor);
                labelPaint.setTypeface(Typeface.DEFAULT);
            }
            canvas.drawText(days[i], cx, h - 5f * d, labelPaint);
        }

        // Popup acima da barra selecionada com o valor exato
        if (hasSelection && selValue > 0) {
            String valueText = countMode
                    ? (days[selectedDay] + " · " + selValue + " " + unlocksShort)
                    : (days[selectedDay] + " · " + UsageCalculator.formatDuration(selValue));
            float textW = tooltipTextPaint.measureText(valueText);
            float padH = 9f * d;
            float pillW = textW + padH * 2f;
            float pillH = 21f * d;
            float arrowH = 4.5f * d;

            float pillBottom = Math.max(pillH + 2f * d, selBarTopY - arrowH - 2f * d);
            float pillTop = pillBottom - pillH;
            float pillLeft = selBarCenterX - pillW / 2f;
            float minLeft = 2f * d;
            float maxLeft = w - pillW - 2f * d;
            pillLeft = Math.max(minLeft, Math.min(maxLeft, pillLeft));

            tooltipRect.set(pillLeft, pillTop, pillLeft + pillW, pillBottom);
            tooltipBorderPaint.setColor(selectedIsCurrent ? accentColor : prevColor);
            canvas.drawRoundRect(tooltipRect, 7f * d, 7f * d, tooltipBgPaint);
            canvas.drawRoundRect(tooltipRect, 7f * d, 7f * d, tooltipBorderPaint);

            // Ponteiro triangular apontando para a barra
            float tipX = Math.max(pillLeft + 8f * d, Math.min(pillLeft + pillW - 8f * d, selBarCenterX));
            pointerPath.reset();
            pointerPath.moveTo(tipX - 4f * d, pillBottom - 0.5f * d);
            pointerPath.lineTo(tipX + 4f * d, pillBottom - 0.5f * d);
            pointerPath.lineTo(tipX, pillBottom + arrowH);
            pointerPath.close();
            canvas.drawPath(pointerPath, tooltipBgPaint);

            Paint.FontMetrics fm = tooltipTextPaint.getFontMetrics();
            float textY = pillTop + (pillH - fm.ascent - fm.descent) / 2f;
            canvas.drawText(valueText, pillLeft + pillW / 2f, textY, tooltipTextPaint);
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
