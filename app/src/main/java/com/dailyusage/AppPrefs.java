package com.dailyusage;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import java.util.Locale;

/** Armazena e aplica preferências gerais do app (tema e idioma). */
final class AppPrefs {

    private static final String PREFS = "app_settings";
    static final String KEY_THEME = "app_theme";
    static final String KEY_LANG = "app_lang";
    static final String KEY_NOTIF_UPDATE = "notif_update";
    static final String KEY_NOTIF_WEEKLY = "notif_weekly";
    static final String KEY_ONBOARDING_DONE = "onboarding_done";
    static final String KEY_DAILY_GOAL_MIN = "daily_goal_min";

    static final int THEME_AUTO = 0;
    static final int THEME_LIGHT = 1;
    static final int THEME_DARK = 2;

    static final String LANG_AUTO = "auto";

    private AppPrefs() {}

    static boolean isUpdateNotifEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_NOTIF_UPDATE, true);
    }

    static void setUpdateNotifEnabled(Context ctx, boolean enabled) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_NOTIF_UPDATE, enabled).apply();
    }

    static boolean isWeeklyNotifEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_NOTIF_WEEKLY, true);
    }

    static void setWeeklyNotifEnabled(Context ctx, boolean enabled) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_NOTIF_WEEKLY, enabled).apply();
    }

    static boolean isOnboardingDone(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ONBOARDING_DONE, false);
    }

    static void setOnboardingDone(Context ctx, boolean done) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ONBOARDING_DONE, done).apply();
    }

    static int getDailyGoalMinutes(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_DAILY_GOAL_MIN, 0);
    }

    static void setDailyGoalMinutes(Context ctx, int minutes) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_DAILY_GOAL_MIN, Math.max(0, minutes)).apply();
    }

    static int getTheme(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_THEME, THEME_AUTO);
    }

    static void setTheme(Context ctx, int theme) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_THEME, theme).apply();
    }

    static String getLanguage(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LANG, LANG_AUTO);
    }

    static void setLanguage(Context ctx, String lang) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_LANG, lang).apply();
    }

    static Context wrapContext(Context base) {
        SharedPreferences p = base.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int theme = p.getInt(KEY_THEME, THEME_AUTO);
        String lang = p.getString(KEY_LANG, LANG_AUTO);

        Configuration config = new Configuration(base.getResources().getConfiguration());
        if (theme == THEME_LIGHT) {
            config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | Configuration.UI_MODE_NIGHT_NO;
        } else if (theme == THEME_DARK) {
            config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | Configuration.UI_MODE_NIGHT_YES;
        }

        if (!LANG_AUTO.equals(lang) && lang != null && !lang.isEmpty()) {
            Locale loc = new Locale(lang);
            Locale.setDefault(loc);
            config.setLocale(loc);
        }
        return base.createConfigurationContext(config);
    }
}
