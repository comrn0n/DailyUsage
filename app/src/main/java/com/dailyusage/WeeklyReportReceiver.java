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

import java.util.Calendar;

/**
 * Agenda e dispara toda segunda-feira às 08:00 uma notificação com o resumo comparativo
 * da semana que terminou, abrindo diretamente a aba Semanal com os gráficos.
 */
public class WeeklyReportReceiver extends BroadcastReceiver {

    static final String ACTION_WEEKLY_REPORT = "com.dailyusage.action.WEEKLY_REPORT";
    static final String EXTRA_OPEN_WEEKLY = "open_weekly_tab";
    static final String EXTRA_WEEK_OFFSET = "week_offset";

    private static final String PREFS = "weekly_report";
    private static final String KEY_LAST_FIRED_DAY = "last_fired_day";
    private static final String CHANNEL_ID = "weekly_report_channel";
    private static final int NOTIFICATION_ID = 2;
    private static final int REQUEST_ALARM = 20;
    private static final int REQUEST_OPEN = 21;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!ACTION_WEEKLY_REPORT.equals(intent.getAction())) return;
        scheduleNext(context);

        if (!AppPrefs.isWeeklyNotifEnabled(context)) return;
        if (!UsageCalculator.hasPermission(context)) return;

        // Evita disparo duplicado na mesma segunda-feira caso o horário seja reajustado.
        Calendar nowCal = Calendar.getInstance();
        int dayKey = nowCal.get(Calendar.YEAR) * 1000 + nowCal.get(Calendar.DAY_OF_YEAR);
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (prefs.getInt(KEY_LAST_FIRED_DAY, -1) == dayKey) return;
        prefs.edit().putInt(KEY_LAST_FIRED_DAY, dayKey).apply();

        final Context app = context.getApplicationContext();
        final PendingResult pending = goAsync();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    UsageCalculator.WeeklySummary data = UsageCalculator.computeWeekly(app, -1, false);
                    postNotification(app, data);
                } finally {
                    pending.finish();
                }
            }
        }).start();
    }

    public static void scheduleNext(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        Intent i = new Intent(context, WeeklyReportReceiver.class).setAction(ACTION_WEEKLY_REPORT);
        PendingIntent pi = PendingIntent.getBroadcast(
                context, REQUEST_ALARM, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (!AppPrefs.isWeeklyNotifEnabled(context)) {
            am.cancel(pi);
            return;
        }

        long now = System.currentTimeMillis();
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, 8);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);

        int dow = c.get(Calendar.DAY_OF_WEEK);
        int daysUntilMonday = (Calendar.MONDAY - dow + 7) % 7;
        if (daysUntilMonday == 0 && c.getTimeInMillis() <= now) {
            daysUntilMonday = 7;
        }
        c.add(Calendar.DAY_OF_YEAR, daysUntilMonday);

        am.setWindow(AlarmManager.RTC_WAKEUP, c.getTimeInMillis(), 5 * 60 * 1000L, pi);
    }

    private static void postNotification(Context ctx, UsageCalculator.WeeklySummary data) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, ctx.getString(R.string.weekly_notif_channel), NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription(ctx.getString(R.string.weekly_notif_channel_desc));
        nm.createNotificationChannel(channel);

        String total = UsageCalculator.formatDuration(data.currentComparedMs);
        String avg = UsageCalculator.formatDuration(data.currentComparedMs / 7);
        long diff = data.currentComparedMs - data.previousComparedMs;

        String body;
        if (data.previousComparedMs > 0 && Math.abs(diff) >= 60_000L) {
            int pct = Math.max(1, (int) Math.round(Math.abs(diff) * 100.0 / data.previousComparedMs));
            if (diff < 0) {
                body = ctx.getString(R.string.weekly_notif_improved, total, avg, pct);
            } else {
                body = ctx.getString(R.string.weekly_notif_worsened, total, avg, pct);
            }
        } else {
            body = ctx.getString(R.string.weekly_notif_neutral, total, avg);
        }

        Intent open = new Intent(ctx, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(EXTRA_OPEN_WEEKLY, true)
                .putExtra(EXTRA_WEEK_OFFSET, -1);
        PendingIntent pi = PendingIntent.getActivity(
                ctx, REQUEST_OPEN, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification n = new Notification.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(ctx.getString(R.string.weekly_notif_title))
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build();

        try {
            nm.notify(NOTIFICATION_ID, n);
        } catch (SecurityException ignored) { }
    }
}
