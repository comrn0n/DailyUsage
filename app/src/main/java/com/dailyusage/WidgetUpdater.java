package com.dailyusage;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;

/** Monta e aplica o conteúdo de todos os widgets (pequeno, médio e grande). */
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

    /** Recalcula o dia atual e atualiza os widgets. Retorna null se não houver permissão. */
    static synchronized UsageCalculator.DayUsage updateAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        UsageCalculator.DayUsage day = null;
        boolean computed = false;
        for (int i = 0; i < PROVIDERS.length; i++) {
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, PROVIDERS[i]));
            if (ids == null || ids.length == 0) continue;
            if (!computed) {
                day = UsageCalculator.hasPermission(context) ? UsageCalculator.computeDay(context, 0, false) : null;
                computed = true;
            }
            manager.updateAppWidget(ids, build(context, LAYOUTS[i], day));
        }
        return day;
    }

    private static RemoteViews build(Context context, int layout, UsageCalculator.DayUsage day) {
        RemoteViews v = new RemoteViews(context.getPackageName(), layout);

        Intent open = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(android.R.id.background, pi);

        if (day == null) {
            v.setTextViewText(R.id.w_total, "--");
            v.setTextViewText(R.id.w_message, context.getString(R.string.widget_need_permission));
            v.setViewVisibility(R.id.w_message, View.VISIBLE);
            v.setViewVisibility(R.id.w_stats, View.GONE);
            return v;
        }

        v.setViewVisibility(R.id.w_message, View.GONE);
        v.setViewVisibility(R.id.w_stats, View.VISIBLE);
        v.setTextViewText(R.id.w_total, UsageCalculator.formatDuration(day.screenOnMs));

        if (layout == R.layout.widget_small) {
            v.setTextViewText(R.id.w_unlocks, context.getResources().getQuantityString(R.plurals.unlocks, day.unlocks, day.unlocks));
            return v;
        }

        v.setTextViewText(R.id.w_unlocks, String.valueOf(day.unlocks));
        v.setTextViewText(R.id.w_apps, UsageCalculator.formatDuration(day.totalMs));
        v.setTextViewText(R.id.w_outside, UsageCalculator.formatDuration(day.outsideAppsMs()));
        int share = day.screenOnMs > 0 ? (int) (day.totalMs * 1000 / day.screenOnMs) : 0;
        v.setProgressBar(R.id.w_bar, 1000, share, false);
        return v;
    }
}
