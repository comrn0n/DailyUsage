package com.dailyusage;

import android.app.AppOpsManager;
import android.app.KeyguardManager;
import android.app.usage.EventStats;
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
    private static final int ACTIVITY_DESTROYED = 24;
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
        /** Offset de semanas (0 = semana atual Seg–Dom, -1 = semana passada Seg–Dom...). */
        public int weekOffset;
        /** Início (segunda 00:00) da semana selecionada. */
        public long weekStartMs;
        /** Quantidade de dias decorridos para comparação justa (1..7 na semana atual, 7 em semanas fechadas). */
        public int comparedDays;
        /** Uso em apps por dia da semana (0 = Seg .. 6 = Dom) na semana selecionada. */
        public final long[] currentDaysMs = new long[7];
        /** Uso em apps por dia da semana (0 = Seg .. 6 = Dom) na semana anterior. */
        public final long[] previousDaysMs = new long[7];
        /** Desbloqueios por dia da semana (0 = Seg .. 6 = Dom). */
        public final int[] currentUnlocks = new int[7];
        public final int[] previousUnlocks = new int[7];
        /** Soma dos dias comparados (0..comparedDays-1) na semana selecionada. */
        public long currentComparedMs;
        public int currentComparedUnlocks;
        /** Soma dos mesmos dias (0..comparedDays-1) na semana anterior. */
        public long previousComparedMs;
        public int previousComparedUnlocks;
        public int previousComparedUnlockDays;
        /** Soma completa (Seg..Dom) da semana anterior. */
        public long previousFullWeekMs;
        public int previousFullWeekUnlocks;
        /** Quantidade de dias da semana anterior com eventos de desbloqueio disponíveis. */
        public int previousUnlockDays;
        /** Quantidade de dias com dados diários disponíveis na semana selecionada e na anterior. */
        public int currentActiveDays;
        public int previousActiveDays;
        /** Indica se o total semanal veio do bucket INTERVAL_WEEKLY do Android (sem detalhamento diário completo). */
        public boolean currentFromWeeklyBucket;
        public boolean previousFromWeeklyBucket;
        public final List<WeeklyAppUsage> apps = new ArrayList<>();
    }

    public static final class MonthHeatmap {
        public long monthStartMs;
        public int daysInMonth;
        public int firstDayDow; // 0 = Seg .. 6 = Dom
        public int todayDay;
        public final long[] dayScreenMs = new long[32]; // 1-indexed
    }

    public static final class DayUsage {
        /** Soma do tempo em apps (sem launcher e interface do sistema). */
        public long totalMs;
        /** Tempo total com a tela ligada, inclusive tela inicial e tela de bloqueio. */
        public long screenOnMs;
        /** Quantidade de desbloqueios do aparelho. */
        public int unlocks;
        /** Timestamp (ms) do primeiro desbloqueio do dia, ou 0 se não houver. */
        public long firstUnlockMs;
        /** Tempo de tela ligada por período: 0=Madrugada, 1=Manhã, 2=Tarde, 3=Noite. */
        public final long[] periodMs = new long[4];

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
        DayUsage result = compute(ctx, start, end, loadDetails);
        if (offsetDays >= 0) return result;

        if (result.totalMs > 0 || result.unlocks > 0) {
            UsageHistory.saveFromDayUsage(ctx, start, result);
        }

        UsageHistory.SavedDay saved = UsageHistory.loadDay(ctx, start);
        if (saved != null && saved.totalMs > result.totalMs) {
            return buildDayUsageFromMap(ctx, saved.apps, saved.screenOnMs, Math.max(0, saved.unlocks), saved.firstUnlockMs, saved.periodMs, loadDetails);
        }

        if (result.totalMs == 0) {
            UsageStatsManager usm = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
            if (usm != null) {
                List<UsageStats> dailyBuckets = usm.queryUsageStats(
                        UsageStatsManager.INTERVAL_DAILY, start - 86400_000L, end + 86400_000L);
                Map<String, Long> bucketMap = extractDailyBucketApps(dailyBuckets, start, end, ignoredPackages(ctx));
                long sum = sumValues(bucketMap);
                if (sum > 0) {
                    UsageHistory.saveDayIfBetter(ctx, start, sum, sum, -1, bucketMap);
                    return buildDayUsageFromMap(ctx, bucketMap, sum, 0, 0L, null, loadDetails);
                }
            }
        }
        return result;
    }

    private static DayUsage buildDayUsageFromMap(
            Context ctx, Map<String, Long> appsMap, long screenOnMs, int unlocks,
            long firstUnlockMs, long[] periodMs, boolean loadDetails) {
        DayUsage out = new DayUsage();
        out.unlocks = Math.max(0, unlocks);
        out.firstUnlockMs = firstUnlockMs;
        if (periodMs != null && periodMs.length >= 4) {
            System.arraycopy(periodMs, 0, out.periodMs, 0, 4);
        }
        PackageManager pm = ctx.getPackageManager();
        for (Map.Entry<String, Long> entry : appsMap.entrySet()) {
            long ms = entry.getValue();
            if (ms < MIN_VISIBLE_MS) continue;
            AppUsage app = new AppUsage(entry.getKey(), ms);
            if (loadDetails) {
                app.label = labelOf(pm, entry.getKey());
                try { app.icon = pm.getApplicationIcon(entry.getKey()); } catch (PackageManager.NameNotFoundException ignoredEx) { app.icon = null; }
            }
            out.apps.add(app);
            out.totalMs += ms;
        }
        Collections.sort(out.apps, new Comparator<AppUsage>() {
            @Override public int compare(AppUsage a, AppUsage b) { return Long.compare(b.timeMs, a.timeMs); }
        });
        out.screenOnMs = Math.max(screenOnMs, out.totalMs);
        return out;
    }

    public static DayUsage compute(Context ctx, long dayStart, long dayEnd, boolean loadDetails) {
        DayUsage result = new DayUsage();
        long end = Math.min(dayEnd, System.currentTimeMillis());
        if (end <= dayStart) return result;

        UsageStatsManager usm = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
        // Consulta eventos desde 12h antes da meia-noite para saber o estado exato da tela em dayStart.
        long preStart = dayStart - 12 * 3600_000L;
        UsageEvents events = usm.queryEvents(preStart, end);
        if (events == null) return result;

        Map<String, Long> totals = new HashMap<>();
        String activePkg = null;
        String activeClass = null;
        long activeStart = 0;
        Set<String> seen = new HashSet<>();
        boolean screenOffSeen = false;

        KeyguardManager km = (KeyguardManager) ctx.getSystemService(Context.KEYGUARD_SERVICE);
        boolean hasLockScreen = km != null && km.isDeviceSecure();

        // Sessão de uso ativa (somente com tela ligada E desbloqueada).
        boolean screenOn = false;
        boolean unlocked = false;
        long usageStart = -1;
        long screenOnMs = 0;
        long lastEventTime = dayStart;
        int screenOnCount = 0;
        int keyguardShown = 0;
        int keyguardHidden = 0;
        long firstKeyguardUnlock = 0;
        long firstScreenInteractive = 0;
        boolean crossedMidnight = false;
        boolean hasMidnightCarryOver = false;
        long lastClosedAt = -1;
        long lastClosedStart = 0;
        long lastClosedDur = 0;
        long lastClosedGapBefore = 0;
        String lastClosedPkg = null;
        long lastClosedAppDur = 0;
        long carryOverStart = 0;
        String carryOverPkg = null;
        long carryOverAppMs = 0;
        boolean sessionHadActivity = false;
        long[] periodBounds = buildPeriodBounds(dayStart);

        UsageEvents.Event e = new UsageEvents.Event();
        while (events.hasNextEvent()) {
            events.getNextEvent(e);
            int type = e.getEventType();
            long t = e.getTimeStamp();
            String pkg = e.getPackageName();

            if (t < dayStart) {
                // Antes da meia-noite: apenas acompanha o estado para saber se a tela estava ligada/desbloqueada em dayStart.
                if (type == DEVICE_STARTUP) {
                    activePkg = null;
                    activeClass = null;
                    screenOn = true;
                    unlocked = !hasLockScreen;
                } else if (type == ACTIVITY_RESUMED) {
                    String cls = String.valueOf(e.getClassName());
                    activePkg = pkg;
                    activeClass = cls;
                    screenOn = true;
                    unlocked = true;
                } else if (type == ACTIVITY_PAUSED || type == ACTIVITY_STOPPED || type == ACTIVITY_DESTROYED) {
                    String cls = String.valueOf(e.getClassName());
                    if (activePkg != null && activePkg.equals(pkg) && cls.equals(activeClass)) {
                        activePkg = null;
                        activeClass = null;
                    }
                } else if (type == SCREEN_INTERACTIVE) {
                    screenOn = true;
                    if (!hasLockScreen) unlocked = true;
                } else if (type == SCREEN_NON_INTERACTIVE || type == DEVICE_SHUTDOWN) {
                    activePkg = null;
                    activeClass = null;
                    screenOn = false;
                    if (type == DEVICE_SHUTDOWN && hasLockScreen) unlocked = false;
                } else if (type == KEYGUARD_SHOWN) {
                    hasLockScreen = true;
                    activePkg = null;
                    activeClass = null;
                    unlocked = false;
                } else if (type == KEYGUARD_HIDDEN) {
                    hasLockScreen = true;
                    unlocked = true;
                    screenOn = true;
                }
                continue;
            }

            if (!crossedMidnight) {
                crossedMidnight = true;
                if (screenOn && unlocked && type != DEVICE_STARTUP) {
                    usageStart = dayStart;
                    hasMidnightCarryOver = true;
                    carryOverStart = dayStart;
                    if (activePkg != null) {
                        activeStart = dayStart;
                        carryOverPkg = activePkg;
                        seen.add(activePkg);
                    }
                } else {
                    usageStart = -1;
                    activePkg = null;
                    activeClass = null;
                    screenOffSeen = true;
                }
                lastEventTime = dayStart;
            }

            if (type == DEVICE_STARTUP) {
                // Se o aparelho reiniciou após um período silencioso (>5 min sem eventos, ex.: bateria
                // acabou) e o boot gerou KEYGUARD_SHOWN/SCREEN_NON_INTERACTIVE instantes antes de
                // DEVICE_STARTUP, desfaz esse intervalo falso em qualquer hora do dia.
                if (hasMidnightCarryOver) {
                    hasMidnightCarryOver = false;
                } else if (lastClosedAt >= 0 && (t - lastClosedAt) <= 2 * 60_000L && lastClosedGapBefore > 5 * 60_000L) {
                    screenOnMs = Math.max(0, screenOnMs - lastClosedDur);
                    if (lastClosedPkg != null && lastClosedAppDur > 0) {
                        Long cur = totals.get(lastClosedPkg);
                        if (cur != null) {
                            long rem = cur - lastClosedAppDur;
                            if (rem <= 0) totals.remove(lastClosedPkg);
                            else totals.put(lastClosedPkg, rem);
                        }
                    }
                    subtractPeriodDuration(result.periodMs, periodBounds, lastClosedStart, lastClosedAt);
                    lastClosedAt = -1;
                }
                // Reinício do aparelho/container: fecha qualquer sessão anterior no último evento real.
                if (activePkg != null) {
                    add(totals, activePkg, Math.max(0, lastEventTime - activeStart));
                    activePkg = null;
                    activeClass = null;
                }
                if (usageStart >= 0) {
                    long segEnd = Math.max(usageStart, lastEventTime);
                    screenOnMs += segEnd - usageStart;
                    addPeriodDuration(result.periodMs, periodBounds, usageStart, segEnd);
                    usageStart = -1;
                }
                screenOn = true;
                unlocked = !hasLockScreen;
                sessionHadActivity = false;
                if (unlocked) usageStart = t;
                if (screenOnCount == 0) screenOnCount = 1;
                screenOffSeen = true;
                lastEventTime = t;
                continue;
            }

            if (type == ACTIVITY_RESUMED) {
                String cls = String.valueOf(e.getClassName());
                if (activePkg != null && !activePkg.equals(pkg)) {
                    add(totals, activePkg, t - activeStart);
                    activePkg = pkg;
                    activeClass = cls;
                    activeStart = t;
                } else if (activePkg == null) {
                    activePkg = pkg;
                    activeClass = cls;
                    activeStart = t;
                } else {
                    activeClass = cls;
                }
                // Se houve atividade em primeiro plano (app ou launcher), a tela está ligada e desbloqueada.
                if (!screenOn) screenOn = true;
                if (!unlocked) unlocked = true;
                if (usageStart < 0) usageStart = t;
                sessionHadActivity = true;
                seen.add(pkg);
            } else if (type == ACTIVITY_PAUSED || type == ACTIVITY_STOPPED || type == ACTIVITY_DESTROYED) {
                String cls = String.valueOf(e.getClassName());
                if (activePkg != null && activePkg.equals(pkg) && cls.equals(activeClass)) {
                    add(totals, activePkg, t - activeStart);
                    activePkg = null;
                    activeClass = null;
                } else if (type == ACTIVITY_PAUSED && !seen.contains(pkg) && !screenOffSeen && activePkg == null) {
                    // App já estava aberto antes da meia-noite.
                    add(totals, pkg, t - dayStart);
                }
                seen.add(pkg);
            } else if (type == SCREEN_INTERACTIVE) {
                if (!screenOn) {
                    screenOnCount++;
                    if (firstScreenInteractive == 0) firstScreenInteractive = t;
                }
                screenOn = true;
                if ((!hasLockScreen || unlocked) && usageStart < 0) {
                    unlocked = true;
                    usageStart = t;
                    sessionHadActivity = false;
                }
            } else if (type == SCREEN_NON_INTERACTIVE || type == DEVICE_SHUTDOWN) {
                long appDur = 0;
                String closedPkg = activePkg;
                if (activePkg != null) {
                    appDur = Math.max(0, t - activeStart);
                    add(totals, activePkg, appDur);
                    if (hasMidnightCarryOver && activePkg.equals(carryOverPkg)) {
                        carryOverAppMs += appDur;
                    }
                    activePkg = null;
                    activeClass = null;
                }
                screenOffSeen = true;
                if (usageStart >= 0) {
                    long segEnd = Math.max(usageStart, t);
                    long dur = segEnd - usageStart;
                    // Sem tela de bloqueio, ignora acendimentos breves (<15s) sem abertura de app (ex.: notificação).
                    boolean ignoreBriefWake = !hasLockScreen && !sessionHadActivity && dur < 15_000L;
                    if (ignoreBriefWake) {
                        if (screenOnCount > 0) screenOnCount--;
                    } else {
                        screenOnMs += dur;
                        addPeriodDuration(result.periodMs, periodBounds, usageStart, segEnd);
                        lastClosedAt = segEnd;
                        lastClosedStart = hasMidnightCarryOver ? carryOverStart : usageStart;
                        lastClosedDur = dur;
                        lastClosedGapBefore = Math.max(0, segEnd - lastEventTime);
                        lastClosedPkg = hasMidnightCarryOver ? carryOverPkg : closedPkg;
                        lastClosedAppDur = hasMidnightCarryOver ? carryOverAppMs : appDur;
                    }
                    hasMidnightCarryOver = false;
                    usageStart = -1;
                }
                screenOn = false;
                if (type == DEVICE_SHUTDOWN && hasLockScreen) unlocked = false;
            } else if (type == KEYGUARD_SHOWN) {
                hasLockScreen = true;
                long appDur = 0;
                String closedPkg = activePkg;
                if (activePkg != null) {
                    appDur = Math.max(0, t - activeStart);
                    add(totals, activePkg, appDur);
                    if (hasMidnightCarryOver && activePkg.equals(carryOverPkg)) {
                        carryOverAppMs += appDur;
                    }
                    activePkg = null;
                    activeClass = null;
                }
                if (usageStart >= 0) {
                    long segEnd = Math.max(usageStart, t);
                    long dur = segEnd - usageStart;
                    screenOnMs += dur;
                    addPeriodDuration(result.periodMs, periodBounds, usageStart, segEnd);
                    lastClosedAt = segEnd;
                    lastClosedStart = hasMidnightCarryOver ? carryOverStart : usageStart;
                    lastClosedDur = dur;
                    lastClosedGapBefore = Math.max(0, segEnd - lastEventTime);
                    lastClosedPkg = hasMidnightCarryOver ? carryOverPkg : closedPkg;
                    lastClosedAppDur = hasMidnightCarryOver ? carryOverAppMs : appDur;
                    hasMidnightCarryOver = false;
                    usageStart = -1;
                }
                unlocked = false;
                keyguardShown++;
            } else if (type == KEYGUARD_HIDDEN) {
                hasLockScreen = true;
                unlocked = true;
                screenOn = true;
                if (usageStart < 0) {
                    usageStart = t;
                    sessionHadActivity = false;
                }
                if (firstKeyguardUnlock == 0) firstKeyguardUnlock = t;
                keyguardHidden++;
            }
            if (t > lastEventTime) lastEventTime = t;
        }

        if (!crossedMidnight) {
            if (screenOn && unlocked) {
                usageStart = dayStart;
                if (activePkg != null) activeStart = dayStart;
            } else {
                usageStart = -1;
                activePkg = null;
                activeClass = null;
            }
            lastEventTime = dayStart;
        }

        boolean isToday = dayEnd > System.currentTimeMillis();
        PowerManager power = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
        boolean interactiveNow = isToday && power != null && power.isInteractive();
        boolean lockedNow = km != null && km.isKeyguardLocked();
        boolean activeNow = interactiveNow && (!hasLockScreen || !lockedNow);

        if (usageStart >= 0) {
            boolean stale = isToday ? !activeNow : (end - lastEventTime > 10 * 60_000L);
            long closeAt = stale ? lastEventTime : end;
            if (activePkg != null) {
                add(totals, activePkg, closeAt - activeStart);
                activePkg = null;
            }
            long segEnd = Math.max(usageStart, closeAt);
            screenOnMs += segEnd - usageStart;
            addPeriodDuration(result.periodMs, periodBounds, usageStart, segEnd);
        } else if (activePkg != null) {
            long closeAt = isToday && activeNow ? end : lastEventTime;
            add(totals, activePkg, closeAt - activeStart);
            activePkg = null;
        }
        // Sem tela de bloqueio configurada não há eventos de keyguard: conta cada vez que a tela ligou.
        boolean noLock = keyguardShown == 0 && keyguardHidden == 0;
        result.unlocks = noLock ? screenOnCount : keyguardHidden;
        result.firstUnlockMs = noLock ? firstScreenInteractive : firstKeyguardUnlock;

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

    private static long[] buildPeriodBounds(long dayStart) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(dayStart);
        long[] bounds = new long[5];
        bounds[0] = dayStart;
        for (int i = 1; i <= 4; i++) {
            c.set(Calendar.HOUR_OF_DAY, i * 6);
            c.set(Calendar.MINUTE, 0);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            if (i == 4) {
                c.setTimeInMillis(dayStart);
                c.add(Calendar.DAY_OF_YEAR, 1);
            }
            bounds[i] = c.getTimeInMillis();
        }
        return bounds;
    }

    /** Salva localmente os últimos dias encerrados caso ainda não estejam no histórico (útil mesmo sem widget ativo). */
    public static void syncRecentHistory(Context ctx) {
        if (!hasPermission(ctx)) return;
        for (int off = -1; off >= -7; off--) {
            long start = startOfDay(off);
            if (UsageHistory.loadDay(ctx, start) == null) {
                computeDay(ctx, off, false);
            }
        }
    }

    private static void addPeriodDuration(long[] periodMs, long[] bounds, long segStart, long segEnd) {
        if (segEnd <= segStart) return;
        for (int p = 0; p < 4; p++) {
            long ovStart = Math.max(segStart, bounds[p]);
            long ovEnd = Math.min(segEnd, bounds[p + 1]);
            if (ovEnd > ovStart) {
                periodMs[p] += ovEnd - ovStart;
            }
        }
    }

    private static void subtractPeriodDuration(long[] periodMs, long[] bounds, long segStart, long segEnd) {
        if (segEnd <= segStart) return;
        for (int p = 0; p < 4; p++) {
            long ovStart = Math.max(segStart, bounds[p]);
            long ovEnd = Math.min(segEnd, bounds[p + 1]);
            if (ovEnd > ovStart) {
                periodMs[p] = Math.max(0, periodMs[p] - (ovEnd - ovStart));
            }
        }
    }

    private static void add(Map<String, Long> totals, String pkg, long ms) {
        if (ms <= 0) return;
        Long cur = totals.get(pkg);
        totals.put(pkg, (cur == null ? 0 : cur) + ms);
    }

    /** Telas iniciais (launchers) e a interface do sistema não contam como uso de app. */
    private static Set<String> ignoredPackages(Context ctx) {
        Set<String> out = new HashSet<>();
        out.add("com.android.systemui");
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        List<ResolveInfo> list = ctx.getPackageManager().queryIntentActivities(home, PackageManager.MATCH_ALL);
        for (ResolveInfo ri : list) {
            if (ri.activityInfo != null) out.add(ri.activityInfo.packageName);
        }
        List<ResolveInfo> defList = ctx.getPackageManager().queryIntentActivities(home, 0);
        for (ResolveInfo ri : defList) {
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

    /** Índice do dia da semana começando na segunda-feira (0 = Seg .. 6 = Dom). */
    public static int mondayDayIndex(long timeMs) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(timeMs);
        return (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;
    }

    /**
     * Compara a semana {@code weekOffset} (0 = esta semana Seg–Dom, -1 = semana passada Seg–Dom)
     * com a semana imediatamente anterior, dia a dia e por aplicativo.
     */
    public static WeeklySummary computeWeekly(Context ctx, int weekOffset, boolean loadIcons) {
        // Remove do histórico local os dias que já saíram da janela exibida (mantém apenas as
        // semanas atual, anterior e a "anterior da anterior", que é usada na comparação).
        UsageHistory.pruneObsolete(ctx);

        WeeklySummary summary = new WeeklySummary();
        summary.weekOffset = weekOffset;

        long now = System.currentTimeMillis();
        int todayDow = mondayDayIndex(now); // 0 = Seg .. 6 = Dom
        int mondayOffsetDays = -todayDow + (weekOffset * 7);
        summary.weekStartMs = startOfDay(mondayOffsetDays);
        summary.comparedDays = (weekOffset == 0) ? (todayDow + 1) : 7;

        UsageStatsManager usm = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
        Set<String> ignored = ignoredPackages(ctx);

        // Pré-carrega buckets diários e semanais para cobrir dias/semanas em que queryEvents já foi limpo.
        long prevWeekStart = startOfDay(mondayOffsetDays - 7);
        long curWeekStart = summary.weekStartMs;
        long curWeekEnd = startOfDay(mondayOffsetDays + 7);
        long rangeStart = prevWeekStart - 86400_000L;
        long rangeEnd = Math.min(now, curWeekEnd) + 86400_000L;
        List<UsageStats> dailyBuckets = (usm != null && rangeEnd > rangeStart)
                ? usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, rangeStart, rangeEnd)
                : null;
        List<UsageStats> weeklyBuckets = (usm != null && rangeEnd > rangeStart)
                ? usm.queryUsageStats(UsageStatsManager.INTERVAL_WEEKLY, rangeStart, rangeEnd)
                : null;
        // EventStats semanais agregam KEYGUARD_HIDDEN (desbloqueios) por semana, com retenção
        // bem maior que os eventos diários. Usado para recuperar os desbloqueios da semana anterior.
        List<EventStats> weeklyEventStats = (usm != null && Build.VERSION.SDK_INT >= 28 && rangeEnd > rangeStart)
                ? usm.queryEventStats(UsageStatsManager.INTERVAL_WEEKLY, rangeStart, rangeEnd)
                : null;

        Map<String, Long> currentApps = new HashMap<>();
        Map<String, Long> previousApps = new HashMap<>();

        // Semana anterior (7 dias completos: Seg..Dom)
        for (int i = 0; i < 7; i++) {
            int dayOff = mondayOffsetDays - 7 + i;
            int[] dayUnlocks = new int[1];
            long[] dayScreenMs = new long[1];
            Map<String, Long> dayMap = computeDayAppTotals(ctx, dayOff, ignored, dailyBuckets, dayUnlocks, dayScreenMs);
            long dayTotal = dayScreenMs[0];
            summary.previousDaysMs[i] = dayTotal;
            summary.previousFullWeekMs += dayTotal;
            if (dayTotal > 0) summary.previousActiveDays++;
            if (dayUnlocks[0] >= 0) {
                summary.previousUnlocks[i] = dayUnlocks[0];
                summary.previousFullWeekUnlocks += dayUnlocks[0];
                summary.previousUnlockDays++;
            }
            mergeInto(previousApps, dayMap);
            if (i < summary.comparedDays) {
                summary.previousComparedMs += dayTotal;
                if (dayUnlocks[0] >= 0) {
                    summary.previousComparedUnlocks += dayUnlocks[0];
                    summary.previousComparedUnlockDays++;
                }
            }
        }

        // Fallback via INTERVAL_WEEKLY caso o Android já tenha podado os arquivos diários da semana anterior.
        if (weeklyBuckets != null) {
            Map<String, Long> prevWeeklyMap = extractWeeklyBucketApps(weeklyBuckets, prevWeekStart, curWeekStart, ignored);
            long prevWeeklySum = sumValues(prevWeeklyMap);
            if (prevWeeklySum > summary.previousFullWeekMs) {
                summary.previousFullWeekMs = prevWeeklySum;
                summary.previousFromWeeklyBucket = true;
                previousApps.clear();
                previousApps.putAll(prevWeeklyMap);
                // O bucket semanal não tem detalhe por dia. Como os eventos/buckets diários foram
                // podados, distribui o total semanal nos dias que ficaram vazios para que os gráficos
                // representem a semana anterior inteira (e não apenas os poucos dias recuperados).
                fillWeekDays(summary.previousDaysMs, prevWeeklySum);
                summary.previousActiveDays = 7;
                if (summary.weekOffset < 0) {
                    summary.previousComparedMs = prevWeeklySum;
                } else {
                    long partialSum = 0;
                    for (int i = 0; i < summary.comparedDays; i++) partialSum += summary.previousDaysMs[i];
                    summary.previousComparedMs = partialSum;
                }
            }
        }

        // Fallback para os desbloqueios da semana anterior via EventStats semanais
        // (queryEventStats), já que o Android pode ter podado os eventos diários de keyguard.
        int prevWeeklyUnlocks = extractWeeklyUnlocks(weeklyEventStats, prevWeekStart, curWeekStart);
        if (prevWeeklyUnlocks > summary.previousFullWeekUnlocks) {
            summary.previousFullWeekUnlocks = prevWeeklyUnlocks;
            fillWeekUnlocks(summary.previousUnlocks, prevWeeklyUnlocks);
            summary.previousUnlockDays = 7;
            int partialUnlocks = 0;
            for (int i = 0; i < summary.comparedDays; i++) partialUnlocks += summary.previousUnlocks[i];
            summary.previousComparedUnlocks = partialUnlocks;
            summary.previousComparedUnlockDays = summary.comparedDays;
        }

        // Semana selecionada (Seg..Hoje se weekOffset == 0, ou Seg..Dom se semana fechada)
        for (int i = 0; i < summary.comparedDays; i++) {
            int dayOff = mondayOffsetDays + i;
            int[] dayUnlocks = new int[1];
            long[] dayScreenMs = new long[1];
            Map<String, Long> dayMap = computeDayAppTotals(ctx, dayOff, ignored, dailyBuckets, dayUnlocks, dayScreenMs);
            long dayTotal = dayScreenMs[0];
            summary.currentDaysMs[i] = dayTotal;
            summary.currentComparedMs += dayTotal;
            if (dayTotal > 0) summary.currentActiveDays++;
            if (dayUnlocks[0] >= 0) {
                summary.currentUnlocks[i] = dayUnlocks[0];
                summary.currentComparedUnlocks += dayUnlocks[0];
            }
            mergeInto(currentApps, dayMap);
        }

        if (weekOffset < 0 && weeklyBuckets != null) {
            Map<String, Long> curWeeklyMap = extractWeeklyBucketApps(weeklyBuckets, curWeekStart, curWeekEnd, ignored);
            long curWeeklySum = sumValues(curWeeklyMap);
            if (curWeeklySum > summary.currentComparedMs) {
                summary.currentComparedMs = curWeeklySum;
                summary.currentFromWeeklyBucket = true;
                currentApps.clear();
                currentApps.putAll(curWeeklyMap);
                // Mesmo tratamento da semana anterior: quando só há o bucket semanal, preenche os
                // dias vazios para que a semana selecionada (passada) apareça completa nos gráficos.
                fillWeekDays(summary.currentDaysMs, curWeeklySum);
                summary.currentActiveDays = 7;
            }
        }

        // Mesmo tratamento de desbloqueios para uma semana selecionada já encerrada (passada).
        if (weekOffset < 0) {
            int curWeeklyUnlocks = extractWeeklyUnlocks(weeklyEventStats, curWeekStart, curWeekEnd);
            if (curWeeklyUnlocks > summary.currentComparedUnlocks) {
                summary.currentComparedUnlocks = curWeeklyUnlocks;
                fillWeekUnlocks(summary.currentUnlocks, curWeeklyUnlocks);
            }
        }

        PackageManager pm = ctx.getPackageManager();
        for (Map.Entry<String, Long> entry : currentApps.entrySet()) {
            String pkg = entry.getKey();
            long cur = entry.getValue();
            if (cur < MIN_VISIBLE_MS) continue;
            long prev = previousApps.containsKey(pkg) ? previousApps.get(pkg) : 0L;
            WeeklyAppUsage app = new WeeklyAppUsage(pkg, cur, prev);
            app.label = labelOf(pm, pkg);
            if (loadIcons) {
                try { app.icon = pm.getApplicationIcon(pkg); } catch (PackageManager.NameNotFoundException ignoredEx) { app.icon = null; }
            }
            summary.apps.add(app);
        }
        Collections.sort(summary.apps, new Comparator<WeeklyAppUsage>() {
            @Override public int compare(WeeklyAppUsage a, WeeklyAppUsage b) { return Long.compare(b.currentMs, a.currentMs); }
        });
        return summary;
    }

    /** Coleta o tempo de tela diário de todos os dias do mês atual até hoje (persistido por mês e resetado ao virar o mês). */
    public static MonthHeatmap computeMonthHeatmap(Context ctx) {
        MonthHeatmap hm = new MonthHeatmap();
        Calendar cal = Calendar.getInstance();
        hm.todayDay = cal.get(Calendar.DAY_OF_MONTH);
        hm.daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH);

        cal.set(Calendar.DAY_OF_MONTH, 1);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        hm.monthStartMs = cal.getTimeInMillis();
        hm.firstDayDow = mondayDayIndex(hm.monthStartMs);

        String monthKey = new java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(new java.util.Date(hm.monthStartMs));
        long[] savedMonth = UsageHistory.loadMonthDays(ctx, monthKey);

        for (int day = 1; day <= hm.todayDay; day++) {
            int offsetDays = day - hm.todayDay; // 0 para hoje, negativo para dias anteriores
            if (offsetDays == 0) {
                hm.dayScreenMs[day] = computeDay(ctx, 0, false).screenOnMs;
            } else {
                long best = savedMonth[day];
                long dayStart = startOfDay(offsetDays);
                UsageHistory.SavedDay saved = UsageHistory.loadDay(ctx, dayStart);
                if (saved != null) {
                    best = Math.max(best, Math.max(saved.screenOnMs, saved.totalMs));
                }
                if (best == 0 && offsetDays >= -9) {
                    best = computeDay(ctx, offsetDays, false).screenOnMs;
                }
                hm.dayScreenMs[day] = best;
            }
        }
        UsageHistory.saveMonthDays(ctx, monthKey, hm.dayScreenMs, hm.todayDay);
        return hm;
    }

    private static Map<String, Long> computeDayAppTotals(
            Context ctx, int offsetDays, Set<String> ignored, List<UsageStats> dailyBuckets, int[] outUnlocks, long[] outScreenMs) {
        long dayStart = startOfDay(offsetDays);
        long dayEnd = startOfDay(offsetDays + 1);
        long now = System.currentTimeMillis();
        outUnlocks[0] = -1;
        outScreenMs[0] = 0;
        if (dayStart >= now) return new HashMap<>();

        // 1. Eventos detalhados (exatos na meia-noite local, com tempo de tela ligada e desbloqueios).
        Map<String, Long> eventMap = new HashMap<>();
        DayUsage precise = compute(ctx, dayStart, dayEnd, false);
        for (AppUsage a : precise.apps) eventMap.put(a.packageName, a.timeMs);
        long eventSum = sumValues(eventMap);
        long eventScreen = Math.max(precise.screenOnMs, eventSum);
        if (precise.unlocks > 0 || !precise.apps.isEmpty() || eventScreen > 0) {
            outUnlocks[0] = precise.unlocks;
        }
        boolean completedPastDay = dayEnd <= now;
        if (completedPastDay && (eventScreen > 0 || precise.unlocks > 0)) {
            UsageHistory.saveDayIfBetter(ctx, dayStart, eventSum, eventScreen, precise.unlocks, precise.firstUnlockMs, precise.periodMs, eventMap);
        }
        if (offsetDays >= -5 && eventScreen > 0) {
            outScreenMs[0] = eventScreen;
            return eventMap;
        }

        // 2. Histórico salvo localmente pelo app (preserva dias antigos após a poda do Android).
        UsageHistory.SavedDay saved = completedPastDay ? UsageHistory.loadDay(ctx, dayStart) : null;
        if (saved != null && Math.max(saved.screenOnMs, saved.totalMs) >= eventScreen) {
            if (saved.unlocks >= 0) outUnlocks[0] = saved.unlocks;
            outScreenMs[0] = Math.max(saved.screenOnMs, saved.totalMs);
            return saved.apps;
        }

        // 3. Fallback nos buckets diários do sistema (quando ainda não foram podados).
        Map<String, Long> bucketMap = extractDailyBucketApps(dailyBuckets, dayStart, dayEnd, ignored);
        long bucketSum = sumValues(bucketMap);
        if (bucketSum > eventScreen) {
            if (completedPastDay) {
                UsageHistory.saveDayIfBetter(ctx, dayStart, bucketSum, bucketSum, -1, bucketMap);
            }
            outScreenMs[0] = bucketSum;
            return bucketMap;
        }

        outScreenMs[0] = eventScreen;
        return eventMap;
    }

    private static Map<String, Long> extractDailyBucketApps(
            List<UsageStats> dailyBuckets, long dayStart, long dayEnd, Set<String> ignored) {
        Map<String, Long> out = new HashMap<>();
        if (dailyBuckets == null) return out;
        for (UsageStats s : dailyBuckets) {
            if (s == null) continue;
            String pkg = s.getPackageName();
            long fg = s.getTotalTimeInForeground();
            if (fg < MIN_VISIBLE_MS || ignored.contains(pkg)) continue;
            long bStart = s.getFirstTimeStamp();
            long bEnd = s.getLastTimeStamp();
            long ref;
            if (bStart > 0 && bEnd > bStart && (bEnd - bStart) <= 36 * 3600_000L) {
                ref = bStart + (bEnd - bStart) / 2;
            } else {
                long lastUsed = s.getLastTimeUsed();
                ref = lastUsed > 0 ? lastUsed : bEnd;
            }
            if (ref >= dayStart && ref < dayEnd) {
                Long prev = out.get(pkg);
                if (prev == null || fg > prev) out.put(pkg, fg);
            }
        }
        return out;
    }

    private static Map<String, Long> extractWeeklyBucketApps(
            List<UsageStats> weeklyBuckets, long weekStart, long weekEnd, Set<String> ignored) {
        Map<String, Long> out = new HashMap<>();
        if (weeklyBuckets == null) return out;
        for (UsageStats s : weeklyBuckets) {
            if (s == null) continue;
            String pkg = s.getPackageName();
            long fg = s.getTotalTimeInForeground();
            if (fg < MIN_VISIBLE_MS || ignored.contains(pkg)) continue;
            long bStart = s.getFirstTimeStamp();
            long bEnd = s.getLastTimeStamp();
            long ref;
            if (bStart > 0 && bEnd > bStart && (bEnd - bStart) <= 10 * 86400_000L) {
                ref = bStart + (bEnd - bStart) / 2;
            } else if (bStart > 0 && bEnd > bStart) {
                continue;
            } else {
                long lastUsed = s.getLastTimeUsed();
                ref = lastUsed > 0 ? lastUsed : bEnd;
            }
            if (ref >= weekStart && ref < weekEnd) {
                Long prev = out.get(pkg);
                if (prev == null || fg > prev) out.put(pkg, fg);
            }
        }
        return out;
    }

    /**
     * Soma os desbloqueios de uma semana a partir dos EventStats semanais (queryEventStats).
     * O Android agrega KEYGUARD_HIDDEN, KEYGUARD_SHOWN e SCREEN_INTERACTIVE por intervalo.
     * Segue a mesma lógica de contagem de {@link #compute}: quando há eventos de keyguard,
     * conta KEYGUARD_HIDDEN; caso contrário (sem tela de bloqueio), conta as ligadas de tela.
     * Retorna -1 quando não há dados para a semana informada.
     */
    private static int extractWeeklyUnlocks(List<EventStats> eventStats, long weekStart, long weekEnd) {
        if (eventStats == null) return -1;
        int keyguardShown = 0;
        int keyguardHidden = 0;
        int screenInteractive = 0;
        boolean found = false;

        for (EventStats s : eventStats) {
            if (s == null) continue;
            long bStart = s.getFirstTimeStamp();
            long bEnd = s.getLastTimeStamp();
            long ref;
            if (bStart > 0 && bEnd > bStart && (bEnd - bStart) <= 10 * 86400_000L) {
                ref = bStart + (bEnd - bStart) / 2;
            } else if (bStart > 0 && bEnd > bStart) {
                continue;
            } else {
                long lastEvent = s.getLastEventTime();
                ref = lastEvent > 0 ? lastEvent : bEnd;
            }
            if (ref < weekStart || ref >= weekEnd) continue;

            found = true;
            int type = s.getEventType();
            int count = Math.max(0, s.getCount());
            if (type == SCREEN_INTERACTIVE) {
                screenInteractive = Math.max(screenInteractive, count);
            } else if (type == KEYGUARD_SHOWN) {
                keyguardShown = Math.max(keyguardShown, count);
            } else if (type == KEYGUARD_HIDDEN) {
                keyguardHidden = Math.max(keyguardHidden, count);
            }
        }

        if (!found) return -1;
        return (keyguardShown == 0 && keyguardHidden == 0) ? screenInteractive : keyguardHidden;
    }

    private static long sumValues(Map<String, Long> map) {
        long sum = 0;
        for (Long v : map.values()) sum += v;
        return sum;
    }

    private static void mergeInto(Map<String, Long> target, Map<String, Long> src) {
        for (Map.Entry<String, Long> e : src.entrySet()) add(target, e.getKey(), e.getValue());
    }

    /**
     * Completa os 7 dias da semana com o total do bucket INTERVAL_WEEKLY quando não há
     * detalhamento diário disponível. Os dias que já possuem valor são preservados; a diferença
     * entre o total semanal e o que foi recuperado é distribuída igualmente nos dias vazios.
     * Assim a soma do array passa a refletir a semana inteira nos gráficos.
     */
    private static void fillWeekDays(long[] days, long weeklyTotal) {
        long recovered = 0;
        int missingDays = 0;
        for (int i = 0; i < 7; i++) {
            recovered += days[i];
            if (days[i] <= 0) missingDays++;
        }

        long missing = weeklyTotal - recovered;
        if (missing <= 0) return;

        // Se todos os dias já tinham algum valor (bucket diário subestimou), distribui por todos.
        int fillCount = missingDays > 0 ? missingDays : 7;
        long share = missing / fillCount;
        long remainder = missing % fillCount;
        int filled = 0;
        for (int i = 0; i < 7; i++) {
            boolean target = missingDays > 0 ? days[i] <= 0 : true;
            if (!target) continue;
            days[i] += share + (filled < remainder ? 1 : 0);
            filled++;
        }
    }

    /**
     * Versão de {@link #fillWeekDays} para contagens de desbloqueio: completa os dias sem
     * contagem usando o total semanal dos EventStats, preservando os dias já recuperados.
     */
    private static void fillWeekUnlocks(int[] unlocks, int weeklyTotal) {
        int recovered = 0;
        int missingDays = 0;
        for (int i = 0; i < 7; i++) {
            recovered += unlocks[i];
            if (unlocks[i] <= 0) missingDays++;
        }

        int missing = weeklyTotal - recovered;
        if (missing <= 0) return;

        int fillCount = missingDays > 0 ? missingDays : 7;
        int share = missing / fillCount;
        int remainder = missing % fillCount;
        int filled = 0;
        for (int i = 0; i < 7; i++) {
            boolean target = missingDays > 0 ? unlocks[i] <= 0 : true;
            if (!target) continue;
            unlocks[i] += share + (filled < remainder ? 1 : 0);
            filled++;
        }
    }

    public static String formatDuration(long ms) {
        if (ms <= 0) return "0min";
        long minutes = ms / 60000;
        if (minutes < 1) return "0min";
        long h = minutes / 60;
        long m = minutes % 60;
        if (h == 0) return m + "min";
        if (m == 0) return h + "h";
        return h + "h " + m + "min";
    }
}
