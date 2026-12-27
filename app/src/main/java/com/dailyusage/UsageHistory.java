package com.dailyusage;

import android.content.Context;
import android.content.SharedPreferences;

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
        final Map<String, Long> apps;

        SavedDay(long totalMs, long screenOnMs, int unlocks, Map<String, Long> apps) {
            this.totalMs = totalMs;
            this.screenOnMs = screenOnMs;
            this.unlocks = unlocks;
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
            return new SavedDay(totalMs, screenOnMs, unlocks, apps);
        } catch (JSONException e) {
            return null;
        }
    }

    static synchronized void saveDayIfBetter(
            Context ctx, long dayStartMs, long totalMs, long screenOnMs, int unlocks, Map<String, Long> apps) {
        if (dayStartMs >= UsageCalculator.startOfDay(0)) return;
        if (totalMs <= 0 && unlocks <= 0) return;

        SharedPreferences prefs = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String prefKey = PREFIX + dayKey(dayStartMs);
        SavedDay existing = loadDay(ctx, dayStartMs);
        if (existing != null) {
            if (existing.totalMs > totalMs) return;
            if (existing.totalMs == totalMs && existing.unlocks >= unlocks) return;
            if (unlocks < 0 && existing.unlocks >= 0) {
                unlocks = existing.unlocks;
            }
            if (screenOnMs < existing.screenOnMs) {
                screenOnMs = existing.screenOnMs;
            }
        }

        try {
            JSONObject obj = new JSONObject();
            obj.put("totalMs", totalMs);
            obj.put("screenOnMs", Math.max(screenOnMs, totalMs));
            obj.put("unlocks", unlocks);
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
        saveDayIfBetter(ctx, dayStartMs, day.totalMs, day.screenOnMs, day.unlocks, map);
    }
}
