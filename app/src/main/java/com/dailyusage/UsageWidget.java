package com.dailyusage;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import java.text.DateFormat;
import java.util.Date;

public class UsageWidget extends AppWidgetProvider {

    static final String ACTION_REFRESH = "com.dailyusage.action.REFRESH";
    private static final long REFRESH_INTERVAL = 15 * 60 * 1000L;

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (ACTION_REFRESH.equals(intent.getAction())) {
            updateAllAsync(context, goAsync());
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        scheduleRefresh(context);
        updateAllAsync(context, goAsync());
    }

    @Override
    public void onEnabled(Context context) {
        scheduleRefresh(context);
    }

    @Override
    public void onDisabled(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        am.cancel(refreshIntent(context));
    }

    /** Atualiza todos os widgets (chamado também pela tela principal). */
    public static void updateAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, UsageWidget.class));
        if (ids == null || ids.length == 0) return;
        RemoteViews views = buildViews(context);
        manager.updateAppWidget(ids, views);
    }

    private static void updateAllAsync(final Context context, final PendingResult pending) {
        final Context app = context.getApplicationContext();
        new Thread(new Runnable() {
            @Override public void run() {
                try { updateAll(app); } finally { if (pending != null) pending.finish(); }
            }
        }).start();
    }

    private static RemoteViews buildViews(Context context) {
        RemoteViews v = new RemoteViews(context.getPackageName(), R.layout.widget_usage);

        Intent open = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.widget_root, pi);

        if (!UsageCalculator.hasPermission(context)) {
            v.setTextViewText(R.id.widget_total, "--");
            v.setTextViewText(R.id.widget_top, context.getString(R.string.widget_need_permission));
            v.setViewVisibility(R.id.widget_updated, View.GONE);
            return v;
        }

        UsageCalculator.DayUsage day = UsageCalculator.computeDay(context, 0, false);
        v.setTextViewText(R.id.widget_total, UsageCalculator.formatDuration(day.totalMs));
        if (day.apps.isEmpty()) {
            v.setTextViewText(R.id.widget_top, context.getString(R.string.widget_no_usage));
        } else {
            UsageCalculator.AppUsage top = day.apps.get(0);
            v.setTextViewText(R.id.widget_top, context.getString(R.string.widget_top_app, top.label, UsageCalculator.formatDuration(top.timeMs)));
        }
        String time = DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date());
        v.setTextViewText(R.id.widget_updated, context.getString(R.string.widget_updated, time));
        v.setViewVisibility(R.id.widget_updated, View.VISIBLE);
        return v;
    }

    private static PendingIntent refreshIntent(Context context) {
        Intent i = new Intent(context, UsageWidget.class).setAction(ACTION_REFRESH);
        return PendingIntent.getBroadcast(context, 1, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Alarme inexato e sem "wakeup": só dispara com o aparelho acordado, poupando bateria. */
    private static void scheduleRefresh(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + REFRESH_INTERVAL, REFRESH_INTERVAL, refreshIntent(context));
    }
}
