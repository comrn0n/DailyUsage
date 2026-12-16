package com.dailyusage;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.PowerManager;
import android.os.Process;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Calcula o tempo em primeiro plano de cada app a partir dos eventos do UsageStatsManager.
 * Os eventos (abertura/pausa de atividades, tela ligada/desligada) dão um resultado bem mais
 * preciso que os "buckets" diários de queryUsageStats, parecido com o Bem-estar digital.
 */
public final class UsageCalculator {

    // Constantes de UsageEvents.Event (algumas só existem como campo público em APIs novas).
    private static final int ACTIVITY_RESUMED = 1;
    private static final int ACTIVITY_PAUSED = 2;
    private static final int SCREEN_INTERACTIVE = 15;
    private static final int SCREEN_NON_INTERACTIVE = 16;
    private static final int KEYGUARD_SHOWN = 17;
    private static final int KEYGUARD_HIDDEN = 18;
    private static final int ACTIVITY_STOPPED = 23;
    private static final int DEVICE_SHUTDOWN = 26;
    private static final int DEVICE_STARTUP = 27;

    private static final long MIN_VISIBLE_MS = 1000;

    public static final class AppUsage {
        public final String packageName;
        public final long timeMs;
        public CharSequence label;
        public Drawable icon;

        AppUsage(String packageName, long timeMs) {
            this.packageName = packageName;
            this.timeMs = timeMs;
        }
    }

    public static final class WeeklyAppUsage {
        public final String packageName;
        public final long currentMs;
        public final long previousMs;
        public CharSequence label;
        public Drawable icon;

        WeeklyAppUsage(String packageName, long currentMs, long previousMs) {
            this.packageName = packageName;
            this.currentMs = currentMs;
            this.previousMs = previousMs;
        }
    }

    public static final class WeeklySummary {
        public long currentTotalMs;
        public long previousTotalMs;
        public final List<WeeklyAppUsage> apps = new ArrayList<>();
    }

    public static final class DayUsage {
        /** Soma do tempo em apps (sem launcher e interface do sistema). */
        public long totalMs;
        /** Tempo total com a tela ligada, inclusive tela inicial e tela de bloqueio. */
        public long screenOnMs;
        /** Quantidade de desbloqueios do aparelho. */
        public int unlocks;

        public long outsideAppsMs() { return Math.max(0, screenOnMs - totalMs); }
        public final List<AppUsage> apps = new ArrayList<>();
    }

    private UsageCalculator() {}

    public static boolean hasPermission(Context ctx) {
        AppOpsManager ops = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
        int mode;
        if (Build.VERSION.SDK_INT >= 29) {
            mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.getPackageName());
        } else {
            mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.getPackageName());
        }
        if (mode == AppOpsManager.MODE_DEFAULT) {
            return ctx.checkCallingOrSelfPermission("android.permission.PACKAGE_USAGE_STATS") == PackageManager.PERMISSION_GRANTED;
        }
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    /** Meia-noite local do dia atual somado a {@code offsetDays} (0 = hoje, -1 = ontem...). */
    public static long startOfDay(int offsetDays) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        c.add(Calendar.DAY_OF_YEAR, offsetDays);
        return c.getTimeInMillis();
    }

    public static DayUsage computeDay(Context ctx, int offsetDays, boolean loadDetails) {
        long start = startOfDay(offsetDays);
        long end = startOfDay(offsetDays + 1);
        return compute(ctx, start, end, loadDetails);
    }

    public static DayUsage compute(Context ctx, long dayStart, long dayEnd, boolean loadDetails) {
        DayUsage result = new DayUsage();
        long end = Math.min(dayEnd, System.currentTimeMillis());
        if (end <= dayStart) return result;

        UsageStatsManager usm = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
        UsageEvents events = usm.queryEvents(dayStart, end);
        if (events == null) return result;

        Map<String, Long> totals = new HashMap<>();
        Map<String, Set<String>> resumed = new HashMap<>(); // pacote -> atividades em primeiro plano
        Map<String, Long> sessionStart = new HashMap<>();   // pacote -> início da sessão atual
        Set<String> seen = new HashSet<>();
        boolean screenOffSeen = false;

        // Estado da tela: null = desconhecido (nenhum evento de tela ainda).
        Boolean screenOn = null;
        long screenOnStart = 0;
        long screenOnMs = 0;
        long lastEventTime = dayStart;
        long firstSessionEvent = -1;
        int screenOnCount = 0;
        int keyguardShown = 0;
        int keyguardHidden = 0;

        UsageEvents.Event e = new UsageEvents.Event();
        while (events.hasNextEvent()) {
            events.getNextEvent(e);
            int type = e.getEventType();
            long t = e.getTimeStamp();
            String pkg = e.getPackageName();
            if (firstSessionEvent < 0) firstSessionEvent = t;

            if (type == DEVICE_STARTUP) {
                // O aparelho/container iniciou aqui: qualquer sessão anterior aberta foi encerrada no último evento.
                closeAll(totals, resumed, sessionStart, lastEventTime);
                if (screenOn != null && screenOn) {
                    screenOnMs += Math.max(0, lastEventTime - screenOnStart);
                }
                screenOn = null;
                firstSessionEvent = -1;
                screenOffSeen = true;
                lastEventTime = t;
                continue;
            }

            if (type == ACTIVITY_RESUMED) {
                Set<String> set = resumed.get(pkg);
                if (set == null) { set = new HashSet<>(); resumed.put(pkg, set); }
                if (set.isEmpty()) sessionStart.put(pkg, t);
                set.add(String.valueOf(e.getClassName()));
                seen.add(pkg);
            } else if (type == ACTIVITY_PAUSED || type == ACTIVITY_STOPPED) {
                Set<String> set = resumed.get(pkg);
                String cls = String.valueOf(e.getClassName());
                if (set != null && set.remove(cls)) {
                    if (set.isEmpty()) {
                        Long s = sessionStart.remove(pkg);
                        if (s != null) add(totals, pkg, t - s);
                    }
                } else if (type == ACTIVITY_PAUSED && !seen.contains(pkg) && !screenOffSeen) {
                    // App já estava aberto antes da meia-noite: conta desde o início do dia.
                    add(totals, pkg, t - dayStart);
                }
                seen.add(pkg);
            } else if (type == SCREEN_INTERACTIVE) {
                if (screenOn == null || !screenOn) {
                    screenOn = Boolean.TRUE;
                    screenOnStart = t;
                    screenOnCount++;
                }
            } else if (type == SCREEN_NON_INTERACTIVE || type == DEVICE_SHUTDOWN) {
                closeAll(totals, resumed, sessionStart, t);
                screenOffSeen = true;
                if (screenOn == null) {
                    // Não assume tela ligada desde 00:00 sem evidência; usa o primeiro evento da sessão.
                    if (firstSessionEvent >= 0) screenOnMs += Math.max(0, t - firstSessionEvent);
                } else if (screenOn) {
                    screenOnMs += t - screenOnStart;
                }
                screenOn = Boolean.FALSE;
            } else if (type == KEYGUARD_SHOWN) {
                keyguardShown++;
            } else if (type == KEYGUARD_HIDDEN) {
                keyguardHidden++;
            }
            lastEventTime = t;
        }

        boolean isToday = dayEnd > System.currentTimeMillis();
        PowerManager power = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
        boolean interactiveNow = isToday && power != null && power.isInteractive();

        if (screenOn != null && screenOn) {
            // Se a sessão ficou sem evento de tela desligada (ex.: Waydroid fechado ou queda de energia),
            // fecha no último evento real em vez de somar até a meia-noite.
            boolean stale = isToday ? !interactiveNow : (end - lastEventTime > 10 * 60_000L);
            long closeAt = stale ? lastEventTime : end;
            closeAll(totals, resumed, sessionStart, closeAt);
            screenOnMs += Math.max(0, closeAt - screenOnStart);
        } else {
            long closeAt = isToday && interactiveNow ? end : lastEventTime;
            closeAll(totals, resumed, sessionStart, closeAt);
            if (screenOn == null) {
                if (Build.VERSION.SDK_INT >= 28 && interactiveNow && firstSessionEvent >= 0) {
                    screenOnMs = end - firstSessionEvent;
                } else {
                    screenOnMs = -1; // calculado abaixo a partir do tempo em apps
                }
            }
        }
        // Sem tela de bloqueio configurada não há eventos de keyguard: conta cada vez que a tela ligou.
        result.unlocks = keyguardShown == 0 && keyguardHidden == 0 ? screenOnCount : keyguardHidden;

        Set<String> ignored = ignoredPackages(ctx);
        PackageManager pm = ctx.getPackageManager();
        for (Map.Entry<String, Long> entry : totals.entrySet()) {
            String pkg = entry.getKey();
            long ms = entry.getValue();
            if (ms < MIN_VISIBLE_MS || ignored.contains(pkg)) continue;
            AppUsage app = new AppUsage(pkg, ms);
            if (loadDetails) {
                app.label = labelOf(pm, pkg);
                try { app.icon = pm.getApplicationIcon(pkg); } catch (PackageManager.NameNotFoundException ignoredEx) { app.icon = null; }
            }
            result.apps.add(app);
            result.totalMs += ms;
        }
        Collections.sort(result.apps, new Comparator<AppUsage>() {
            @Override public int compare(AppUsage a, AppUsage b) { return Long.compare(b.timeMs, a.timeMs); }
        });
        result.screenOnMs = Math.max(screenOnMs, result.totalMs);
        return result;
    }

    private static void add(Map<String, Long> totals, String pkg, long ms) {
        if (ms <= 0) return;
        Long cur = totals.get(pkg);
        totals.put(pkg, (cur == null ? 0 : cur) + ms);
    }

    private static void closeAll(Map<String, Long> totals, Map<String, Set<String>> resumed, Map<String, Long> sessionStart, long t) {
        for (Map.Entry<String, Long> s : sessionStart.entrySet()) add(totals, s.getKey(), t - s.getValue());
        sessionStart.clear();
        resumed.clear();
    }

    /** Telas iniciais (launchers) e a interface do sistema não contam como uso de app. */
    private static Set<String> ignoredPackages(Context ctx) {
        Set<String> out = new HashSet<>();
        out.add("com.android.systemui");
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        List<ResolveInfo> list = ctx.getPackageManager().queryIntentActivities(home, 0);
        for (ResolveInfo ri : list) {
            if (ri.activityInfo != null) out.add(ri.activityInfo.packageName);
        }
        return out;
    }

    private static CharSequence labelOf(PackageManager pm, String pkg) {
        try {
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(ai);
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    /** Compara os últimos 7 dias (incluindo hoje) com os 7 dias anteriores. */
    public static WeeklySummary computeWeekly(Context ctx) {
        WeeklySummary summary = new WeeklySummary();
        long now = System.currentTimeMillis();
        long currentStart = startOfDay(-6);
        long previousStart = startOfDay(-13);

        UsageStatsManager usm = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
        Set<String> ignored = ignoredPackages(ctx);

        Map<String, Long> currentMap = aggregateRange(usm, currentStart, now, ignored);
        Map<String, Long> previousMap = aggregateRange(usm, previousStart, currentStart, ignored);

        for (Long v : currentMap.values()) summary.currentTotalMs += v;
        for (Long v : previousMap.values()) summary.previousTotalMs += v;

        Set<String> allPkgs = new HashSet<>(currentMap.keySet());
        PackageManager pm = ctx.getPackageManager();
        for (String pkg : allPkgs) {
            long cur = currentMap.containsKey(pkg) ? currentMap.get(pkg) : 0L;
            long prev = previousMap.containsKey(pkg) ? previousMap.get(pkg) : 0L;
            if (cur < MIN_VISIBLE_MS) continue;
            WeeklyAppUsage app = new WeeklyAppUsage(pkg, cur, prev);
            app.label = labelOf(pm, pkg);
            try { app.icon = pm.getApplicationIcon(pkg); } catch (PackageManager.NameNotFoundException ignoredEx) { app.icon = null; }
            summary.apps.add(app);
        }
        Collections.sort(summary.apps, new Comparator<WeeklyAppUsage>() {
            @Override public int compare(WeeklyAppUsage a, WeeklyAppUsage b) { return Long.compare(b.currentMs, a.currentMs); }
        });
        return summary;
    }

    private static Map<String, Long> aggregateRange(UsageStatsManager usm, long start, long end, Set<String> ignored) {
        Map<String, Long> out = new HashMap<>();
        if (usm == null || end <= start) return out;
        Map<String, UsageStats> stats = usm.queryAndAggregateUsageStats(start, end);
        if (stats == null) return out;
        for (Map.Entry<String, UsageStats> entry : stats.entrySet()) {
            String pkg = entry.getKey();
            if (ignored.contains(pkg) || entry.getValue() == null) continue;
            long ms = entry.getValue().getTotalTimeInForeground();
            if (ms >= MIN_VISIBLE_MS) out.put(pkg, ms);
        }
        return out;
    }

    public static String formatDuration(long ms) {
        if (ms <= 0) return "0min";
        long minutes = ms / 60000;
        if (minutes < 1) return "<1min";
        long h = minutes / 60;
        long m = minutes % 60;
        if (h == 0) return m + "min";
        if (m == 0) return h + "h";
        return h + "h " + m + "min";
    }
}
