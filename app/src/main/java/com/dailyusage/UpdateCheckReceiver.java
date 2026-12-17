package com.dailyusage;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;

/**
 * Verifica novas versões no GitHub 1 vez por dia (sem acordar o aparelho do sono)
 * e exibe uma notificação discreta quando houver atualização disponível.
 */
public class UpdateCheckReceiver extends BroadcastReceiver {

    static final String ACTION_CHECK_UPDATE = "com.dailyusage.action.CHECK_UPDATE";
    static final String EXTRA_OPEN_UPDATES = "open_updates_tab";

    private static final String PREFS = "update_check";
    private static final String KEY_LAST_NOTIFIED = "last_notified_version";
    private static final String KEY_LAST_CHECK_MS = "last_check_ms";
    private static final String CHANNEL_ID = "app_updates_channel";
    private static final int NOTIFICATION_ID = 3;
    private static final int REQUEST_ALARM = 30;
    private static final int REQUEST_OPEN = 31;
    private static final long CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!ACTION_CHECK_UPDATE.equals(intent.getAction())) return;
        final Context app = context.getApplicationContext();
        final PendingResult pending = goAsync();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    checkAndNotify(app);
                } finally {
                    pending.finish();
                }
            }
        }).start();
    }

    public static void schedule(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent i = new Intent(context, UpdateCheckReceiver.class).setAction(ACTION_CHECK_UPDATE);
        PendingIntent pi = PendingIntent.getBroadcast(
                context, REQUEST_ALARM, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        // ELAPSED_REALTIME (sem WAKEUP): só executa quando o aparelho já estiver ativo.
        am.setInexactRepeating(
                AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + CHECK_INTERVAL_MS,
                CHECK_INTERVAL_MS,
                pi);
    }

    /** Verifica no máximo 1x a cada 12h ao abrir o app ou no alarme diário. */
    static void checkIfDueAsync(Context context) {
        final Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long last = prefs.getLong(KEY_LAST_CHECK_MS, 0);
        if (System.currentTimeMillis() - last < 12 * 60 * 60 * 1000L) return;
        new Thread(new Runnable() {
            @Override public void run() { checkAndNotify(app); }
        }).start();
    }

    static void checkAndNotify(Context ctx) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        prefs.edit().putLong(KEY_LAST_CHECK_MS, System.currentTimeMillis()).apply();

        try {
            String current = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionName;
            AppUpdater.ReleaseInfo info = AppUpdater.fetchLatest();
            if (info.apkUrl == null || !AppUpdater.isNewer(info.version, current)) return;

            String lastNotified = prefs.getString(KEY_LAST_NOTIFIED, "");
            if (info.version.equals(lastNotified)) return;

            prefs.edit().putString(KEY_LAST_NOTIFIED, info.version).apply();
            postNotification(ctx, info.version);
        } catch (Exception ignored) {
            // Sem rede ou limite da API: tenta novamente no próximo ciclo sem incomodar o usuário.
        }
    }

    private static void postNotification(Context ctx, String version) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, ctx.getString(R.string.update_notif_channel), NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription(ctx.getString(R.string.update_notif_channel_desc));
        nm.createNotificationChannel(channel);

        Intent open = new Intent(ctx, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(EXTRA_OPEN_UPDATES, true);
        PendingIntent pi = PendingIntent.getActivity(
                ctx, REQUEST_OPEN, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String title = ctx.getString(R.string.update_notif_title, version);
        String body = ctx.getString(R.string.update_notif_body);

        Notification n = new Notification.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(body)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build();

        try {
            nm.notify(NOTIFICATION_ID, n);
        } catch (SecurityException ignored) { }
    }
}
