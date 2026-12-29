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
        setText(v, R.id.w_apps, UsageCalculator.formatDuration(day.totalMs), prefs);
        setText(v, R.id.w_outside, UsageCalculator.formatDuration(day.outsideAppsMs()), prefs);

        int share = day.screenOnMs > 0 ? (int) (day.totalMs * 1000 / day.screenOnMs) : 0;
        v.setProgressBar(R.id.w_bar, 1000, share, false);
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
        v.setTextColor(R.id.w_apps, primary);
        v.setTextColor(R.id.w_outside, primary);
        v.setTextColor(R.id.w_apps_label, secondary);
        v.setTextColor(R.id.w_outside_label, secondary);

        setText(v, R.id.w_title, ctx.getString(layout == R.layout.widget_large ? R.string.widget_title_today : R.string.widget_title), prefs);
        setText(v, R.id.w_apps_label, ctx.getString(R.string.widget_in_apps), prefs);
        setText(v, R.id.w_outside_label, ctx.getString(R.string.widget_outside_apps), prefs);

        if (layout == R.layout.widget_small) {
            v.setTextViewTextSize(R.id.w_title, TypedValue.COMPLEX_UNIT_SP, 9f * s);
            v.setTextViewTextSize(R.id.w_total, TypedValue.COMPLEX_UNIT_SP, 21f * s);
            v.setTextViewTextSize(R.id.w_unlocks, TypedValue.COMPLEX_UNIT_SP, 10f * s);
            v.setTextViewTextSize(R.id.w_apps_label, TypedValue.COMPLEX_UNIT_SP, 9f * s);
            v.setTextViewTextSize(R.id.w_apps, TypedValue.COMPLEX_UNIT_SP, 10f * s);
            v.setTextViewTextSize(R.id.w_outside_label, TypedValue.COMPLEX_UNIT_SP, 9f * s);
            v.setTextViewTextSize(R.id.w_outside, TypedValue.COMPLEX_UNIT_SP, 10f * s);
        } else if (layout == R.layout.widget_medium) {
            v.setTextViewTextSize(R.id.w_title, TypedValue.COMPLEX_UNIT_SP, 10f * s);
            v.setTextViewTextSize(R.id.w_total, TypedValue.COMPLEX_UNIT_SP, 27f * s);
            v.setTextViewTextSize(R.id.w_unlocks, TypedValue.COMPLEX_UNIT_SP, 11f * s);
            v.setTextViewTextSize(R.id.w_apps_label, TypedValue.COMPLEX_UNIT_SP, 10f * s);
            v.setTextViewTextSize(R.id.w_apps, TypedValue.COMPLEX_UNIT_SP, 12f * s);
            v.setTextViewTextSize(R.id.w_outside_label, TypedValue.COMPLEX_UNIT_SP, 10f * s);
            v.setTextViewTextSize(R.id.w_outside, TypedValue.COMPLEX_UNIT_SP, 12f * s);
        } else {
            v.setInt(R.id.w_pill_apps, "setColorFilter", pillBg);
            v.setInt(R.id.w_pill_outside, "setColorFilter", pillBg);
            v.setTextColor(R.id.w_unlocks_label, secondary);
            setText(v, R.id.w_unlocks_label, ctx.getString(R.string.widget_unlocks_label), prefs);

            v.setTextViewTextSize(R.id.w_title, TypedValue.COMPLEX_UNIT_SP, 11f * s);
            v.setTextViewTextSize(R.id.w_total, TypedValue.COMPLEX_UNIT_SP, 31f * s);
            v.setTextViewTextSize(R.id.w_unlocks, TypedValue.COMPLEX_UNIT_SP, 18f * s);
            v.setTextViewTextSize(R.id.w_unlocks_label, TypedValue.COMPLEX_UNIT_SP, 10f * s);
            v.setTextViewTextSize(R.id.w_apps_label, TypedValue.COMPLEX_UNIT_SP, 11f * s);
            v.setTextViewTextSize(R.id.w_apps, TypedValue.COMPLEX_UNIT_SP, 13f * s);
            v.setTextViewTextSize(R.id.w_outside_label, TypedValue.COMPLEX_UNIT_SP, 11f * s);
            v.setTextViewTextSize(R.id.w_outside, TypedValue.COMPLEX_UNIT_SP, 13f * s);
        }
    }

    private static void setText(RemoteViews v, int id, CharSequence text, WidgetPrefs prefs) {
        v.setTextViewText(id, prefs.styledText(text));
    }
}
