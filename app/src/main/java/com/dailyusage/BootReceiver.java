package com.dailyusage;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Reagenda o resumo de segunda-feira às 8h e religa os widgets após reinício ou atualização. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                && !Intent.ACTION_TIME_CHANGED.equals(action)
                && !Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            return;
        }
        WeeklyReportReceiver.scheduleNext(context);
        UpdateCheckReceiver.schedule(context);
        if (!WidgetUpdater.hasWidgets(context)) return;
        BaseWidget.scheduleFallback(context);
        LiveUpdateService.start(context);
    }
}
