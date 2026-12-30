package com.dailyusage;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

/** Monta e aplica o conteúdo e o tema (claro/escuro automático) de todos os widgets. */
final class WidgetUpdater {

    private static final Class<?>[] PROVIDERS = { SmallWidget.class, UsageWidget.class, LargeWidget.class };
    private static final int[] LAYOUTS = { R.layout.widget_small, R.layout.widget_medium, R.layout.widget_large };

    private WidgetUpdater() {}

    static boolean hasWidgets(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        for (Class<?> provider : PROVIDERS) {
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, provider));
            if (ids != null && ids.length > 0) return true;
        }
        return false;
    }

    /** Solicita ao launcher que adicione o widget escolhido (0=2x1, 1=2x2, 2=4x2) à tela inicial. */
    static boolean pinWidget(Context context, int sizeIndex) {
        if (sizeIndex < 0 || sizeIndex >= PROVIDERS.length) sizeIndex = 1;
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null || !manager.isRequestPinAppWidgetSupported()) return false;
        try {
            return manager.requestPinAppWidget(new ComponentName(context, PROVIDERS[sizeIndex]), null, null);
        } catch (Exception e) {
            return false;
        }
    }

    /** Recalcula o dia atual e atualiza os widgets. Retorna null se não houver permissão. */
    static synchronized UsageCalculator.DayUsage updateAll(Context context) {
        if (!hasWidgets(context)) return null;
        UsageCalculator.DayUsage day = UsageCalculator.hasPermission(context)
                ? UsageCalculator.computeDay(context, 0, false)
                : null;
        applyDay(context, day);
        return day;
    }

    /** Atualiza os widgets usando um resumo já calculado (economiza CPU/bateria). */
    static synchronized void applyDay(Context context, UsageCalculator.DayUsage day) {
        Context locCtx = AppPrefs.wrapContext(context);
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        WidgetPrefs prefs = WidgetPrefs.load(context);
        for (int i = 0; i < PROVIDERS.length; i++) {
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, PROVIDERS[i]));
            if (ids == null || ids.length == 0) continue;
            manager.updateAppWidget(ids, build(locCtx, LAYOUTS[i], day, prefs));
        }
    }

    private static RemoteViews build(Context context, int layout, UsageCalculator.DayUsage day, WidgetPrefs prefs) {
        RemoteViews v = new RemoteViews(context.getPackageName(), layout);

        Intent open = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(android.R.id.background, pi);

        applyStyle(context, v, layout, prefs);

        if (day == null) {
            setText(v, R.id.w_total, "--", prefs);
            setText(v, R.id.w_message, context.getString(R.string.widget_need_permission), prefs);
            v.setViewVisibility(R.id.w_message, View.VISIBLE);
            v.setViewVisibility(R.id.w_stats, View.GONE);
            return v;
        }

        v.setViewVisibility(R.id.w_message, View.GONE);
        v.setViewVisibility(R.id.w_stats, View.VISIBLE);

        setText(v, R.id.w_total, UsageCalculator.formatDuration(day.screenOnMs), prefs);
        setText(v, R.id.w_unlocks, String.valueOf(day.unlocks), prefs);

        int limitMin = AppPrefs.getDailyGoalMinutes(context);
        if (limitMin > 0) {
            long limitMs = limitMin * 60_000L;
            double ratio = (double) day.screenOnMs / limitMs;
            int progress = Math.min(1000, (int) (day.screenOnMs * 1000 / limitMs));
            boolean exceeded = day.screenOnMs > limitMs;

            v.setViewVisibility(R.id.w_goal_bar_wrap, View.VISIBLE);
            int activeBarId = ratio < 0.50 ? R.id.w_goal_bar_green
                    : (ratio < 0.80 ? R.id.w_goal_bar_yellow : R.id.w_goal_bar_red);
            int[] barIds = { R.id.w_goal_bar_green, R.id.w_goal_bar_yellow, R.id.w_goal_bar_red };
            for (int id : barIds) {
                v.setViewVisibility(id, id == activeBarId ? View.VISIBLE : View.GONE);
            }
            v.setProgressBar(activeBarId, 1000, progress, false);

            if (layout == R.layout.widget_small && !exceeded) {
                v.setViewVisibility(R.id.w_goal_text, View.GONE);
            } else {
                v.setViewVisibility(R.id.w_goal_text, View.VISIBLE);
                int textColor = exceeded ? 0xFFEF4444 : context.getColor(R.color.widget_text_secondary);
                v.setTextColor(R.id.w_goal_text, textColor);
                String msg = exceeded
                        ? context.getString(
                                layout == R.layout.widget_small ? R.string.widget_limit_exceeded_short : R.string.widget_limit_exceeded,
                                UsageCalculator.formatDuration(day.screenOnMs - limitMs))
                        : context.getString(R.string.widget_limit_label, UsageCalculator.formatDuration(limitMs));
                setText(v, R.id.w_goal_text, msg, prefs);
                float baseSp = layout == R.layout.widget_large ? 10.5f : (layout == R.layout.widget_medium ? 10f : 9f);
                v.setTextViewTextSize(R.id.w_goal_text, TypedValue.COMPLEX_UNIT_SP, baseSp * prefs.scaleFactor());
            }
        } else {
            v.setViewVisibility(R.id.w_goal_bar_wrap, View.GONE);
            v.setViewVisibility(R.id.w_goal_text, View.GONE);
        }
        return v;
    }

    private static void applyStyle(Context ctx, RemoteViews v, int layout, WidgetPrefs prefs) {
        int bgColor = ctx.getColor(R.color.widget_bg);
        int pillBg = ctx.getColor(R.color.widget_pill);
        int primary = ctx.getColor(R.color.widget_text_primary);
        int secondary = ctx.getColor(R.color.widget_text_secondary);
        int accent = ctx.getColor(R.color.widget_accent);
        float s = prefs.scaleFactor();

        v.setInt(R.id.w_bg, "setColorFilter", bgColor);
        v.setInt(R.id.w_bg, "setImageAlpha", prefs.bgAlpha);

        v.setInt(R.id.w_dot, "setColorFilter", accent);
        v.setInt(R.id.w_ic_unlock, "setColorFilter", accent);
        v.setInt(R.id.w_pill_unlocks, "setColorFilter", pillBg);

        v.setTextColor(R.id.w_title, secondary);
        v.setTextColor(R.id.w_total, primary);
        v.setTextColor(R.id.w_message, secondary);
        v.setTextColor(R.id.w_unlocks, primary);

        setText(v, R.id.w_title, ctx.getString(layout == R.layout.widget_large ? R.string.widget_title_today : R.string.widget_title), prefs);

        if (layout == R.layout.widget_small) {
            v.setTextViewTextSize(R.id.w_title, TypedValue.COMPLEX_UNIT_SP, 9.5f * s);
            v.setTextViewTextSize(R.id.w_total, TypedValue.COMPLEX_UNIT_SP, 23f * s);
            v.setTextViewTextSize(R.id.w_unlocks, TypedValue.COMPLEX_UNIT_SP, 11f * s);
        } else if (layout == R.layout.widget_medium) {
            v.setTextColor(R.id.w_unlocks_label, secondary);
            setText(v, R.id.w_unlocks_label, ctx.getString(R.string.widget_unlocks_label), prefs);
            v.setTextViewTextSize(R.id.w_title, TypedValue.COMPLEX_UNIT_SP, 10f * s);
            v.setTextViewTextSize(R.id.w_total, TypedValue.COMPLEX_UNIT_SP, 30f * s);
            v.setTextViewTextSize(R.id.w_unlocks, TypedValue.COMPLEX_UNIT_SP, 13f * s);
            v.setTextViewTextSize(R.id.w_unlocks_label, TypedValue.COMPLEX_UNIT_SP, 11f * s);
        } else {
            v.setTextColor(R.id.w_unlocks_label, secondary);
            setText(v, R.id.w_unlocks_label, ctx.getString(R.string.widget_unlocks_label), prefs);
            v.setTextViewTextSize(R.id.w_title, TypedValue.COMPLEX_UNIT_SP, 11f * s);
            v.setTextViewTextSize(R.id.w_total, TypedValue.COMPLEX_UNIT_SP, 34f * s);
            v.setTextViewTextSize(R.id.w_unlocks, TypedValue.COMPLEX_UNIT_SP, 19f * s);
            v.setTextViewTextSize(R.id.w_unlocks_label, TypedValue.COMPLEX_UNIT_SP, 10.5f * s);
        }
    }

    private static void setText(RemoteViews v, int id, CharSequence text, WidgetPrefs prefs) {
        v.setTextViewText(id, prefs.styledText(text));
    }
}
