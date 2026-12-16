package com.dailyusage;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Religa a atualização em tempo real após reiniciar o aparelho ou atualizar o app. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) return;
        if (!WidgetUpdater.hasWidgets(context)) return;
        BaseWidget.scheduleFallback(context);
        LiveUpdateService.start(context);
    }
}
