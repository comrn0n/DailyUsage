package com.dailyusage;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;

/**
 * Base dos três widgets. A atualização em tempo real é feita pelo {@link LiveUpdateService};
 * o alarme de 15 minutos é só uma garantia caso o serviço seja encerrado pelo sistema.
 */
public abstract class BaseWidget extends AppWidgetProvider {

    static final String ACTION_REFRESH = "com.dailyusage.action.REFRESH";
    private static final long FALLBACK_INTERVAL = 15 * 60 * 1000L;

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (ACTION_REFRESH.equals(intent.getAction())) refresh(context);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        scheduleFallback(context);
        refresh(context);
    }

    @Override
    public void onEnabled(Context context) {
        scheduleFallback(context);
        LiveUpdateService.start(context);
    }

    @Override
    public void onDisabled(Context context) {
        if (!WidgetUpdater.hasWidgets(context)) {
            LiveUpdateService.stop(context);
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            am.cancel(fallbackIntent(context));
        }
    }

    private void refresh(Context context) {
        final Context app = context.getApplicationContext();
        final PendingResult pending = goAsync();
        new Thread(new Runnable() {
            @Override public void run() {
                try { WidgetUpdater.updateAll(app); } finally { pending.finish(); }
            }
        }).start();
        LiveUpdateService.start(context);
    }

    private static PendingIntent fallbackIntent(Context context) {
        Intent i = new Intent(context, UsageWidget.class).setAction(ACTION_REFRESH);
        return PendingIntent.getBroadcast(context, 1, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void scheduleFallback(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + FALLBACK_INTERVAL, FALLBACK_INTERVAL, fallbackIntent(context));
    }
}
