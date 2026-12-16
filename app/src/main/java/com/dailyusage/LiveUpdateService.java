package com.dailyusage;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.PowerManager;

/**
 * Mantém os widgets em tempo real: reage na hora a tela ligada/desligada e desbloqueio
 * e, com a tela ligada, atualiza exatamente quando o tempo de tela vira o minuto.
 * Com a tela desligada fica parado, sem gastar bateria.
 */
public class LiveUpdateService extends Service {

    private static final String CHANNEL_ID = "live_updates";
    private static final int NOTIFICATION_ID = 1;

    private HandlerThread thread;
    private Handler handler;

    private final Runnable tick = new Runnable() {
        @Override public void run() { refresh(); }
    };

    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { refreshNow(); }
    };

    public static void start(Context context) {
        if (!WidgetUpdater.hasWidgets(context)) return;
        try {
            context.startForegroundService(new Intent(context, LiveUpdateService.class));
        } catch (Exception e) {
            // Android 12+ não permite iniciar a partir de segundo plano em alguns casos;
            // o serviço será iniciado na próxima vez que o app ou o widget for aberto.
        }
    }

    public static void stop(Context context) {
        context.stopService(new Intent(context, LiveUpdateService.class));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            goForeground();
        } catch (Exception e) {
            stopSelf();
            return;
        }
        thread = new HandlerThread("daily-usage-live");
        thread.start();
        handler = new Handler(thread.getLooper());

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        filter.addAction(Intent.ACTION_DATE_CHANGED);
        filter.addAction(Intent.ACTION_CONFIGURATION_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenReceiver, filter, null, handler, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(screenReceiver, filter, null, handler);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (handler != null) refreshNow();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (handler != null) {
            handler.removeCallbacksAndMessages(null);
            try { unregisterReceiver(screenReceiver); } catch (Exception ignored) { }
            thread.quitSafely();
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    private void refreshNow() {
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    private void refresh() {
        handler.removeCallbacks(tick);
        if (!WidgetUpdater.hasWidgets(this)) {
            stopSelf();
            return;
        }
        UsageCalculator.DayUsage day = WidgetUpdater.updateAll(this);

        PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
        long now = System.currentTimeMillis();
        long untilMidnight = UsageCalculator.startOfDay(1) - now + 1000;
        long delay;
        if (power != null && power.isInteractive()) {
            if (day != null) {
                // Próxima virada de minuto do tempo de tela.
                delay = 60000 - (day.screenOnMs % 60000) + 250;
                delay = Math.max(2000, Math.min(61000, delay));
            } else {
                delay = 60000; // sem permissão: verifica de novo em 1 minuto
            }
        } else {
            delay = untilMidnight; // tela desligada: só a virada do dia (ou quando a tela ligar)
        }
        handler.postDelayed(tick, Math.min(delay, Math.max(1000, untilMidnight)));
    }

    private void goForeground() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID, getString(R.string.live_channel), NotificationManager.IMPORTANCE_MIN);
        channel.setDescription(getString(R.string.live_channel_description));
        channel.setShowBadge(false);
        nm.createNotificationChannel(channel);

        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(getString(R.string.live_title))
                .setContentText(getString(R.string.live_text))
                .setContentIntent(pi)
                .setOngoing(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_SERVICE)
                .build();

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, n);
        }
    }
}
