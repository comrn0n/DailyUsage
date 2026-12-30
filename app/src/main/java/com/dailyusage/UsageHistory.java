package com.dailyusage;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

/**
 * Persiste localmente o resumo diário de dias já encerrados para que o histórico semanal
 * e diário não seja perdido quando o Android podar os eventos/buckets após ~7–10 dias.
 */
final class UsageHistory {

    private static final String PREFS = "usage_history_v1";
    private static final String PREFIX = "d_";
    private static final String MONTHLY_PREFS = "monthly_consistency_v1";
    private static final String KEY_MONTH = "month";
    private static final String KEY_MONTH_DAYS = "days";
    /**
     * Semanas mantidas no histórico: a atual, a anterior e a "anterior da anterior"
     * (usada como base de comparação da semana anterior). Dias mais antigos não aparecem
     * mais na aba Semanal e podem ser removidos para não ocupar espaço desnecessário.
     */
    private static final int WEEKS_TO_KEEP = 3;

    static final class SavedDay {
        final long totalMs;
        final long screenOnMs;
        final int unlocks;
        final long firstUnlockMs;
        final long[] periodMs;
        final Map<String, Long> apps;

        SavedDay(long totalMs, long screenOnMs, int unlocks, long firstUnlockMs, long[] periodMs, Map<String, Long> apps) {
            this.totalMs = totalMs;
            this.screenOnMs = screenOnMs;
            this.unlocks = unlocks;
            this.firstUnlockMs = firstUnlockMs;
            this.periodMs = periodMs;
            this.apps = apps;
        }
    }

    private UsageHistory() {}

    private static String dayKey(long dayStartMs) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(dayStartMs));
    }

    static synchronized SavedDay loadDay(Context ctx, long dayStartMs) {
        SharedPreferences prefs = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = prefs.getString(PREFIX + dayKey(dayStartMs), null);
        if (raw == null || raw.isEmpty()) return null;
        try {
            JSONObject obj = new JSONObject(raw);
            long totalMs = obj.optLong("totalMs", 0L);
            long screenOnMs = obj.optLong("screenOnMs", totalMs);
            int unlocks = obj.optInt("unlocks", -1);
            long firstUnlockMs = obj.optLong("firstUnlockMs", 0L);
            long[] periodMs = new long[4];
            JSONArray pArr = obj.optJSONArray("periodMs");
            if (pArr != null) {
                for (int i = 0; i < 4 && i < pArr.length(); i++) {
                    periodMs[i] = Math.max(0L, pArr.optLong(i, 0L));
                }
            }
            Map<String, Long> apps = new HashMap<>();
            JSONObject appsObj = obj.optJSONObject("apps");
            if (appsObj != null) {
                Iterator<String> keys = appsObj.keys();
                while (keys.hasNext()) {
                    String pkg = keys.next();
                    long ms = appsObj.optLong(pkg, 0L);
                    if (ms > 0) apps.put(pkg, ms);
                }
            }
            return new SavedDay(totalMs, screenOnMs, unlocks, firstUnlockMs, periodMs, apps);
        } catch (JSONException e) {
            return null;
        }
    }

    static synchronized void saveDayIfBetter(
            Context ctx, long dayStartMs, long totalMs, long screenOnMs, int unlocks, Map<String, Long> apps) {
        saveDayIfBetter(ctx, dayStartMs, totalMs, screenOnMs, unlocks, 0L, null, apps);
    }

    static synchronized void saveDayIfBetter(
            Context ctx, long dayStartMs, long totalMs, long screenOnMs, int unlocks,
            long firstUnlockMs, long[] periodMs, Map<String, Long> apps) {
        if (dayStartMs >= UsageCalculator.startOfDay(0)) return;
        if (totalMs <= 0 && unlocks <= 0 && screenOnMs <= 0) return;

        SharedPreferences prefs = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String prefKey = PREFIX + dayKey(dayStartMs);
        SavedDay existing = loadDay(ctx, dayStartMs);
        if (existing != null) {
            boolean existingHasPeriods = existing.periodMs != null &&
                    (existing.periodMs[0] + existing.periodMs[1] + existing.periodMs[2] + existing.periodMs[3]) > 0;
            boolean newHasPeriods = periodMs != null &&
                    (periodMs[0] + periodMs[1] + periodMs[2] + periodMs[3]) > 0;
            if (existing.totalMs > totalMs) return;
            if (existing.totalMs == totalMs && existing.unlocks >= unlocks
                    && (existing.firstUnlockMs > 0 || firstUnlockMs <= 0)
                    && (existingHasPeriods || !newHasPeriods)) return;
            if (unlocks < 0 && existing.unlocks >= 0) {
                unlocks = existing.unlocks;
            }
            if (screenOnMs < existing.screenOnMs) {
                screenOnMs = existing.screenOnMs;
            }
            if (firstUnlockMs <= 0 && existing.firstUnlockMs > 0) {
                firstUnlockMs = existing.firstUnlockMs;
            }
            if (!newHasPeriods && existingHasPeriods) {
                periodMs = existing.periodMs;
            }
        }

        try {
            JSONObject obj = new JSONObject();
            obj.put("totalMs", totalMs);
            obj.put("screenOnMs", Math.max(screenOnMs, totalMs));
            obj.put("unlocks", unlocks);
            if (firstUnlockMs > 0) obj.put("firstUnlockMs", firstUnlockMs);
            if (periodMs != null && periodMs.length >= 4) {
                JSONArray pArr = new JSONArray();
                for (int i = 0; i < 4; i++) pArr.put(Math.max(0L, periodMs[i]));
                obj.put("periodMs", pArr);
            }
            JSONObject appsObj = new JSONObject();
            if (apps != null) {
                for (Map.Entry<String, Long> e : apps.entrySet()) {
                    if (e.getValue() != null && e.getValue() > 0) {
                        appsObj.put(e.getKey(), e.getValue());
                    }
                }
            }
            obj.put("apps", appsObj);

            SharedPreferences.Editor ed = prefs.edit().putString(prefKey, obj.toString());
            ed.apply();
            String curMonth = new SimpleDateFormat("yyyy-MM", Locale.US).format(new Date());
            String dayMonth = new SimpleDateFormat("yyyy-MM", Locale.US).format(new Date(dayStartMs));
            if (curMonth.equals(dayMonth)) {
                java.util.Calendar cal = java.util.Calendar.getInstance();
                cal.setTimeInMillis(dayStartMs);
                int dom = cal.get(java.util.Calendar.DAY_OF_MONTH);
                long[] monthDays = loadMonthDays(ctx, curMonth);
                long val = Math.max(screenOnMs, totalMs);
                if (val > monthDays[dom]) {
                    monthDays[dom] = val;
                    saveMonthDays(ctx, curMonth, monthDays, 31);
                }
            }
        } catch (JSONException ignored) { }

        pruneObsolete(ctx);
    }

    /**
     * Remove os dias que já saíram da janela exibida na aba Semanal. Mantém apenas as
     * {@link #WEEKS_TO_KEEP} semanas necessárias: a atual, a anterior e a "anterior da
     * anterior" (usada como base de comparação da semana anterior). Dias mais antigos não
     * são mais consultados em lugar nenhum e podem ser apagados para economizar espaço.
     */
    static synchronized void pruneObsolete(Context ctx) {
        SharedPreferences prefs = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        // A "anterior da anterior" começa (WEEKS_TO_KEEP - 1) semanas antes da segunda-feira atual.
        long keepFromMs = UsageCalculator.startOfDay(
                -UsageCalculator.mondayDayIndex(System.currentTimeMillis()) - (WEEKS_TO_KEEP - 1) * 7);
        String cutoff = PREFIX + dayKey(keepFromMs);

        SharedPreferences.Editor ed = prefs.edit();
        boolean changed = false;
        for (String key : prefs.getAll().keySet()) {
            if (key.startsWith(PREFIX) && key.compareTo(cutoff) < 0) {
                ed.remove(key);
                changed = true;
            }
        }
        if (changed) ed.apply();
    }

    static void saveFromDayUsage(Context ctx, long dayStartMs, UsageCalculator.DayUsage day) {
        if (day == null) return;
        Map<String, Long> map = new HashMap<>();
        for (UsageCalculator.AppUsage a : day.apps) {
            map.put(a.packageName, a.timeMs);
        }
        saveDayIfBetter(ctx, dayStartMs, day.totalMs, day.screenOnMs, day.unlocks, day.firstUnlockMs, day.periodMs, map);
    }

    /** Carrega os tempos diários do mês informado; se o mês salvo for outro, retorna tudo zerado (reset automático). */
    static synchronized long[] loadMonthDays(Context ctx, String monthKey) {
        long[] out = new long[32];
        SharedPreferences prefs = ctx.getApplicationContext().getSharedPreferences(MONTHLY_PREFS, Context.MODE_PRIVATE);
        if (!monthKey.equals(prefs.getString(KEY_MONTH, ""))) {
            return out;
        }
        String raw = prefs.getString(KEY_MONTH_DAYS, null);
        if (raw == null || raw.isEmpty()) return out;
        try {
            JSONObject obj = new JSONObject(raw);
            for (int d = 1; d <= 31; d++) {
                long ms = obj.optLong(String.valueOf(d), 0L);
                if (ms > 0) out[d] = ms;
            }
        } catch (JSONException ignored) { }
        return out;
    }

    /** Persiste o mês inteiro (dias 1..todayDay) e descarta o mês anterior ao virar o mês. */
    static synchronized void saveMonthDays(Context ctx, String monthKey, long[] dayScreenMs, int maxDay) {
        try {
            JSONObject obj = new JSONObject();
            for (int d = 1; d <= Math.min(31, maxDay); d++) {
                if (dayScreenMs[d] > 0) {
                    obj.put(String.valueOf(d), dayScreenMs[d]);
                }
            }
            ctx.getApplicationContext().getSharedPreferences(MONTHLY_PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_MONTH, monthKey)
                    .putString(KEY_MONTH_DAYS, obj.toString())
                    .apply();
        } catch (JSONException ignored) { }
    }
}
