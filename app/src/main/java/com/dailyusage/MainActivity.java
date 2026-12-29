package com.dailyusage;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final int MAX_DAYS_BACK = 6;
    private static final int MAX_WEEKS_BACK = 1;
    private static final int REQ_NOTIF_PERMISSION = 100;

    private static final int TAB_DAILY = 0;
    private static final int TAB_WEEKLY = 1;
    private static final int TAB_UPDATES = 2;
    private static final int TAB_ABOUT = 3;

    private int activeTab = TAB_DAILY;
    private int dayOffset = 0;
    private int weekOffset = 0;
    private int dailyRequestId = 0;
    private int weeklyRequestId = 0;

    private TextView tabDaily, tabWeekly, tabUpdates, tabAbout;
    private View permissionCard, dailyContainer, weeklyContainer, updatesContainer, aboutContainer;

    // Aba Atualizações
    private TextView updateCurrentVersion, updateStatus, updateNotes;
    private ProgressBar updateProgress;
    private Button checkUpdateBtn, installUpdateBtn;
    private AppUpdater.ReleaseInfo latestRelease;
    private boolean downloadedReady = false;
    private boolean updateBusy = false;

    // Aba Diário
    private TextView dateText, totalText, countText, emptyText, dailyFirstUnlock, dailyPeriodsLegend;
    private View prevButton, nextButton, summaryCard, dailyPeriodsBox;
    private DayPeriodsBarView dailyPeriodsBar;
    private ListView list;
    private final AppAdapter adapter = new AppAdapter();

    // Aba Semanal
    private TextView weekTitleText, weeklyPeriodSub, weeklyStatus;
    private TextView weeklyCurLabel, weeklyCurTotal, weeklyCurAvg, weeklyCurUnlocks, weeklyPrevTotal, weeklyPrevAvg, weeklyPrevUnlocks, weeklyPrevFullTotal, weeklyPeakMin, weeklyEmpty;
    private View prevWeekBtn, nextWeekBtn;
    private WeeklyBarChartView barChart, unlocksChart;
    private WeeklyTrendChartView trendChart;
    private LinearLayout weeklyAppsContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tabDaily = findViewById(R.id.tab_daily);
        tabWeekly = findViewById(R.id.tab_weekly);
        tabUpdates = findViewById(R.id.tab_updates);
        tabAbout = findViewById(R.id.tab_about);
        permissionCard = findViewById(R.id.permission_card);
        dailyContainer = findViewById(R.id.daily_container);
        weeklyContainer = findViewById(R.id.weekly_container);
        updatesContainer = findViewById(R.id.updates_container);
        aboutContainer = findViewById(R.id.about_container);

        TextView aboutVersion = findViewById(R.id.about_version);
        aboutVersion.setText("v" + getAppVersionName());

        updateCurrentVersion = findViewById(R.id.update_current_version);
        updateStatus = findViewById(R.id.update_status);
        updateNotes = findViewById(R.id.update_notes);
        updateProgress = findViewById(R.id.update_progress);
        checkUpdateBtn = findViewById(R.id.check_update_btn);
        installUpdateBtn = findViewById(R.id.install_update_btn);
        updateCurrentVersion.setText(getString(R.string.update_current, getAppVersionName()));

        dateText = findViewById(R.id.date_text);
        totalText = findViewById(R.id.total_text);
        countText = findViewById(R.id.count_text);
        emptyText = findViewById(R.id.empty_text);
        prevButton = findViewById(R.id.prev_day);
        nextButton = findViewById(R.id.next_day);
        summaryCard = findViewById(R.id.summary_card);
        dailyPeriodsBox = findViewById(R.id.daily_periods_box);
        dailyFirstUnlock = findViewById(R.id.daily_first_unlock);
        dailyPeriodsBar = findViewById(R.id.daily_periods_bar);
        dailyPeriodsLegend = findViewById(R.id.daily_periods_legend);
        list = findViewById(R.id.app_list);
        list.setAdapter(adapter);
        list.setEmptyView(emptyText);

        weekTitleText = findViewById(R.id.week_title_text);
        weeklyPeriodSub = findViewById(R.id.weekly_period_sub);
        weeklyStatus = findViewById(R.id.weekly_status);
        weeklyCurLabel = findViewById(R.id.weekly_cur_label);
        weeklyCurTotal = findViewById(R.id.weekly_cur_total);
        weeklyCurAvg = findViewById(R.id.weekly_cur_avg);
        weeklyCurUnlocks = findViewById(R.id.weekly_cur_unlocks);
        weeklyPrevTotal = findViewById(R.id.weekly_prev_total);
        weeklyPrevAvg = findViewById(R.id.weekly_prev_avg);
        weeklyPrevUnlocks = findViewById(R.id.weekly_prev_unlocks);
        weeklyPrevFullTotal = findViewById(R.id.weekly_prev_full_total);
        weeklyPeakMin = findViewById(R.id.weekly_peak_min);
        weeklyEmpty = findViewById(R.id.weekly_empty);
        prevWeekBtn = findViewById(R.id.prev_week);
        nextWeekBtn = findViewById(R.id.next_week);
        barChart = findViewById(R.id.chart_daily_bars);
        unlocksChart = findViewById(R.id.chart_daily_unlocks);
        trendChart = findViewById(R.id.chart_weekly_trend);
        weeklyAppsContainer = findViewById(R.id.weekly_apps_container);

        tabDaily.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(TAB_DAILY); }
        });
        tabWeekly.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(TAB_WEEKLY); }
        });
        tabUpdates.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(TAB_UPDATES); }
        });
        tabAbout.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(TAB_ABOUT); }
        });
        findViewById(R.id.about_repo_btn).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/comrn0n/DailyUsage"));
                try { startActivity(i); } catch (Exception ignored) { }
            }
        });
        checkUpdateBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { checkForUpdates(); }
        });
        installUpdateBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startDownloadOrInstall(); }
        });

        prevButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (dayOffset > -MAX_DAYS_BACK) { dayOffset--; loadDaily(); } }
        });
        nextButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (dayOffset < 0) { dayOffset++; loadDaily(); } }
        });

        prevWeekBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (weekOffset > -MAX_WEEKS_BACK) { weekOffset--; loadWeekly(); } }
        });
        nextWeekBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (weekOffset < 0) { weekOffset++; loadWeekly(); } }
        });

        findViewById(R.id.grant_button).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openUsageAccessSettings(); }
        });
        findViewById(R.id.customize_btn).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, CustomizeActivity.class)); }
        });
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                UsageCalculator.AppUsage app = adapter.getItem(position);
                openAppDetails(app.packageName);
            }
        });

        WeeklyReportReceiver.scheduleNext(this);
        UpdateCheckReceiver.schedule(this);
        applyIncomingIntent(getIntent());
        UpdateCheckReceiver.checkIfDueAsync(this);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        applyIncomingIntent(intent);
    }

    private void applyIncomingIntent(Intent intent) {
        if (intent != null && intent.getBooleanExtra(UpdateCheckReceiver.EXTRA_OPEN_UPDATES, false)) {
            activeTab = TAB_UPDATES;
        } else if (intent != null && intent.getBooleanExtra(WeeklyReportReceiver.EXTRA_OPEN_WEEKLY, false)) {
            weekOffset = intent.getIntExtra(WeeklyReportReceiver.EXTRA_WEEK_OFFSET, -1);
            activeTab = TAB_WEEKLY;
        } else {
            dayOffset = 0;
        }
        updateTabUi();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == AppUpdater.REQ_INSTALL_UNKNOWN && downloadedReady) {
            if (Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls()) {
                AppUpdater.installApk(this);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean granted = UsageCalculator.hasPermission(this);
        if (granted) {
            maybeRequestNotificationPermission();
            WeeklyReportReceiver.scheduleNext(this);
        }
        refreshActiveTab();
    }

    private void maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) return;
        if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED) return;
        SharedPreferences p = getSharedPreferences("weekly_report", MODE_PRIVATE);
        if (p.getBoolean("asked_notif", false)) return;
        p.edit().putBoolean("asked_notif", true).apply();
        requestPermissions(new String[]{ "android.permission.POST_NOTIFICATIONS" }, REQ_NOTIF_PERMISSION);
    }

    private void switchTab(int tab) {
        if (activeTab == tab) return;
        activeTab = tab;
        updateTabUi();
        refreshActiveTab();
    }

    private void updateTabUi() {
        TextView[] tabs = { tabDaily, tabWeekly, tabUpdates, tabAbout };
        for (int i = 0; i < tabs.length; i++) {
            if (i == activeTab) {
                tabs[i].setBackgroundResource(R.drawable.tab_selected_bg);
                tabs[i].setTextColor(Color.WHITE);
            } else {
                tabs[i].setBackground(null);
                tabs[i].setTextColor(getColor(R.color.text_secondary));
            }
        }
    }

    private void refreshActiveTab() {
        if (activeTab == TAB_UPDATES || activeTab == TAB_ABOUT) {
            permissionCard.setVisibility(View.GONE);
            dailyContainer.setVisibility(View.GONE);
            weeklyContainer.setVisibility(View.GONE);
            updatesContainer.setVisibility(activeTab == TAB_UPDATES ? View.VISIBLE : View.GONE);
            aboutContainer.setVisibility(activeTab == TAB_ABOUT ? View.VISIBLE : View.GONE);
            if (activeTab == TAB_UPDATES && latestRelease == null && !updateBusy) {
                checkForUpdates();
            }
            return;
        }
        updatesContainer.setVisibility(View.GONE);
        aboutContainer.setVisibility(View.GONE);
        boolean granted = UsageCalculator.hasPermission(this);
        permissionCard.setVisibility(granted ? View.GONE : View.VISIBLE);
        if (!granted) {
            dailyContainer.setVisibility(View.GONE);
            weeklyContainer.setVisibility(View.GONE);
            return;
        }
        dailyContainer.setVisibility(activeTab == TAB_DAILY ? View.VISIBLE : View.GONE);
        weeklyContainer.setVisibility(activeTab == TAB_WEEKLY ? View.VISIBLE : View.GONE);
        if (activeTab == TAB_WEEKLY) {
            loadWeekly();
        } else {
            loadDaily();
        }
    }

    private String getAppVersionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "1.0";
        }
    }

    private void checkForUpdates() {
        if (updateBusy) return;
        updateBusy = true;
        downloadedReady = false;
        latestRelease = null;
        checkUpdateBtn.setEnabled(false);
        installUpdateBtn.setVisibility(View.GONE);
        updateNotes.setVisibility(View.GONE);
        updateProgress.setVisibility(View.GONE);
        updateStatus.setText(R.string.update_checking);

        final String current = getAppVersionName();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final AppUpdater.ReleaseInfo info = AppUpdater.fetchLatest();
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            updateBusy = false;
                            checkUpdateBtn.setEnabled(true);
                            if (AppUpdater.isNewer(info.version, current) && info.apkUrl != null) {
                                latestRelease = info;
                                String sizeMb = info.sizeBytes > 0
                                        ? String.format(java.util.Locale.getDefault(), "%.1f MB", info.sizeBytes / (1024.0 * 1024.0))
                                        : "APK";
                                updateStatus.setText(getString(R.string.update_available, info.version, sizeMb));
                                if (!info.notes.isEmpty()) {
                                    updateNotes.setText(info.notes);
                                    updateNotes.setVisibility(View.VISIBLE);
                                }
                                installUpdateBtn.setText(R.string.update_install_btn);
                                installUpdateBtn.setVisibility(View.VISIBLE);
                            } else {
                                updateStatus.setText(getString(R.string.update_up_to_date, current));
                            }
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            updateBusy = false;
                            checkUpdateBtn.setEnabled(true);
                            String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                            updateStatus.setText(getString(R.string.update_error, msg));
                        }
                    });
                }
            }
        }).start();
    }

    private void startDownloadOrInstall() {
        if (updateBusy) return;
        if (downloadedReady) {
            if (!AppUpdater.installApk(this)) {
                updateStatus.setText(R.string.update_need_perm);
            }
            return;
        }
        if (latestRelease == null || latestRelease.apkUrl == null) return;
        updateBusy = true;
        checkUpdateBtn.setEnabled(false);
        installUpdateBtn.setEnabled(false);
        updateProgress.setVisibility(View.VISIBLE);
        updateProgress.setProgress(0);
        updateStatus.setText(getString(R.string.update_downloading, 0));

        final AppUpdater.ReleaseInfo rel = latestRelease;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    AppUpdater.downloadApk(getApplicationContext(), rel.apkUrl, rel.sizeBytes, new AppUpdater.ProgressCallback() {
                        @Override public void onProgress(final int percent) {
                            runOnUiThread(new Runnable() {
                                @Override public void run() {
                                    updateProgress.setProgress(percent);
                                    updateStatus.setText(getString(R.string.update_downloading, percent));
                                }
                            });
                        }
                    });
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            updateBusy = false;
                            downloadedReady = true;
                            checkUpdateBtn.setEnabled(true);
                            installUpdateBtn.setEnabled(true);
                            installUpdateBtn.setText(R.string.update_install_now_btn);
                            updateProgress.setProgress(100);
                            updateStatus.setText(R.string.update_ready);
                            if (!AppUpdater.installApk(MainActivity.this)) {
                                updateStatus.setText(R.string.update_need_perm);
                            }
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            updateBusy = false;
                            checkUpdateBtn.setEnabled(true);
                            installUpdateBtn.setEnabled(true);
                            String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                            updateStatus.setText(getString(R.string.update_error, msg));
                        }
                    });
                }
            }
        }).start();
    }

    private void openUsageAccessSettings() {
        Intent i = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
        i.setData(Uri.parse("package:" + getPackageName()));
        try {
            startActivity(i);
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        }
    }

    private void openAppDetails(String pkg) {
        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg));
        try { startActivity(i); } catch (Exception ignored) { }
    }

    private void loadDaily() {
        updateDailyHeader();
        final int myRequest = ++dailyRequestId;
        final int offset = dayOffset;
        totalText.setText("…");
        countText.setText("");
        emptyText.setText(R.string.loading);
        new Thread(new Runnable() {
            @Override public void run() {
                final UsageCalculator.DayUsage day = UsageCalculator.computeDay(getApplicationContext(), offset, true);
                if (offset == 0) {
                    WidgetUpdater.updateAll(getApplicationContext());
                    LiveUpdateService.start(getApplicationContext());
                }
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (myRequest != dailyRequestId || isFinishing()) return;
                        totalText.setText(UsageCalculator.formatDuration(day.screenOnMs));
                        String appsUsed = getResources().getQuantityString(R.plurals.apps_used, day.apps.size(), day.apps.size());
                        String unlocks = getResources().getQuantityString(R.plurals.unlocks, day.unlocks, day.unlocks);
                        countText.setText(getString(R.string.summary_detail, UsageCalculator.formatDuration(day.totalMs), UsageCalculator.formatDuration(day.outsideAppsMs()), unlocks, appsUsed));
                        renderDailyPeriods(day);
                        emptyText.setText(R.string.no_usage);
                        long max = day.apps.isEmpty() ? 0 : day.apps.get(0).timeMs;
                        adapter.setData(day.apps, max);
                    }
                });
            }
        }).start();
    }

    private void updateDailyHeader() {
        if (dayOffset == 0) {
            dateText.setText(R.string.today);
        } else if (dayOffset == -1) {
            dateText.setText(R.string.yesterday);
        } else {
            Date d = new Date(UsageCalculator.startOfDay(dayOffset));
            dateText.setText(DateFormat.getDateInstance(DateFormat.MEDIUM).format(d));
        }
        nextButton.setEnabled(dayOffset < 0);
        nextButton.setAlpha(dayOffset < 0 ? 1f : 0.3f);
        prevButton.setEnabled(dayOffset > -MAX_DAYS_BACK);
        prevButton.setAlpha(dayOffset > -MAX_DAYS_BACK ? 1f : 0.3f);
    }

    private void loadWeekly() {
        updateWeeklyHeader();
        final int myRequest = ++weeklyRequestId;
        final int wOff = weekOffset;
        weeklyStatus.setText(R.string.loading);
        weeklyStatus.setTextColor(Color.WHITE);
        new Thread(new Runnable() {
            @Override public void run() {
                final UsageCalculator.WeeklySummary data = UsageCalculator.computeWeekly(getApplicationContext(), wOff, true);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (myRequest != weeklyRequestId || isFinishing()) return;
                        renderWeekly(data);
                    }
                });
            }
        }).start();
    }

    private void updateWeeklyHeader() {
        if (weekOffset == 0) {
            weekTitleText.setText(R.string.weekly_this);
            weeklyCurLabel.setText(R.string.weekly_this);
        } else if (weekOffset == -1) {
            weekTitleText.setText(R.string.weekly_last);
            weeklyCurLabel.setText(R.string.weekly_last);
        } else {
            int todayDow = UsageCalculator.mondayDayIndex(System.currentTimeMillis());
            Date start = new Date(UsageCalculator.startOfDay(-todayDow + weekOffset * 7));
            String formatted = DateFormat.getDateInstance(DateFormat.SHORT).format(start);
            weekTitleText.setText(formatted);
            weeklyCurLabel.setText(formatted);
        }
        nextWeekBtn.setEnabled(weekOffset < 0);
        nextWeekBtn.setAlpha(weekOffset < 0 ? 1f : 0.3f);
        prevWeekBtn.setEnabled(weekOffset > -MAX_WEEKS_BACK);
        prevWeekBtn.setAlpha(weekOffset > -MAX_WEEKS_BACK ? 1f : 0.3f);
    }

    private void renderWeekly(UsageCalculator.WeeklySummary data) {
        int days = Math.max(1, data.comparedDays);
        boolean partialCurrentWeek = (data.weekOffset == 0 && days < 7);
        if (partialCurrentWeek) {
            String[] dayNames = { "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom" };
            String periodRange = days == 1 ? "Seg" : ("Seg–" + dayNames[days - 1]);
            weeklyPeriodSub.setText(getString(R.string.weekly_period_partial, periodRange));
        } else {
            weeklyPeriodSub.setText(R.string.weekly_period_full);
        }

        int curAvgDiv = (data.weekOffset == 0)
                ? days
                : ((data.currentFromWeeklyBucket || data.currentActiveDays == 0) ? 7 : data.currentActiveDays);
        int prevAvgDiv = partialCurrentWeek
                ? days
                : ((data.previousFromWeeklyBucket || data.previousActiveDays == 0) ? 7 : data.previousActiveDays);

        long curDailyAvg = data.currentComparedMs / Math.max(1, curAvgDiv);
        long prevRefTotal = partialCurrentWeek ? data.previousComparedMs : data.previousFullWeekMs;
        long prevDailyAvg = prevRefTotal / Math.max(1, prevAvgDiv);
        int prevRefUnlocks = partialCurrentWeek ? data.previousComparedUnlocks : data.previousFullWeekUnlocks;
        int prevRefUnlockDays = partialCurrentWeek ? data.previousComparedUnlockDays : data.previousUnlockDays;

        weeklyCurTotal.setText(UsageCalculator.formatDuration(data.currentComparedMs));
        weeklyCurAvg.setText(getString(R.string.weekly_avg, UsageCalculator.formatDuration(curDailyAvg)));
        weeklyCurUnlocks.setText(getString(R.string.weekly_unlocks_summary, data.currentComparedUnlocks, Math.round((float) data.currentComparedUnlocks / Math.max(1, curAvgDiv))));

        weeklyPrevTotal.setText(UsageCalculator.formatDuration(prevRefTotal));
        weeklyPrevAvg.setText(getString(R.string.weekly_avg, UsageCalculator.formatDuration(prevDailyAvg)));
        if (prevRefUnlockDays > 0) {
            weeklyPrevUnlocks.setText(getString(R.string.weekly_unlocks_summary, prevRefUnlocks, Math.round((float) prevRefUnlocks / Math.max(1, prevAvgDiv))));
        } else {
            weeklyPrevUnlocks.setText(R.string.weekly_unlocks_unavailable);
        }

        if (partialCurrentWeek && data.previousFullWeekMs > 0) {
            weeklyPrevFullTotal.setVisibility(View.VISIBLE);
            weeklyPrevFullTotal.setText(getString(
                    R.string.weekly_prev_full_summary,
                    UsageCalculator.formatDuration(data.previousFullWeekMs),
                    UsageCalculator.formatDuration(data.previousFullWeekMs / 7)));
        } else {
            weeklyPrevFullTotal.setVisibility(View.GONE);
        }

        renderWeeklyPeakMin(data, days);

        long avgDiff = curDailyAvg - prevDailyAvg;
        if (prevRefTotal <= 0) {
            weeklyStatus.setText(R.string.weekly_no_prev);
            weeklyStatus.setTextColor(Color.WHITE);
        } else if (avgDiff < -60_000L) {
            int pct = Math.max(1, (int) Math.round(-avgDiff * 100.0 / prevDailyAvg));
            weeklyStatus.setText(getString(R.string.weekly_improved_avg, UsageCalculator.formatDuration(-avgDiff), pct));
            weeklyStatus.setTextColor(0xFF86EFAC);
        } else if (avgDiff > 60_000L) {
            int pct = Math.max(1, (int) Math.round(avgDiff * 100.0 / prevDailyAvg));
            weeklyStatus.setText(getString(R.string.weekly_worsened_avg, UsageCalculator.formatDuration(avgDiff), pct));
            weeklyStatus.setTextColor(0xFFFCA5A5);
        } else {
            weeklyStatus.setText(R.string.weekly_same);
            weeklyStatus.setTextColor(Color.WHITE);
        }

        barChart.setData(data.currentDaysMs, data.previousDaysMs, days);
        unlocksChart.setCountData(data.currentUnlocks, data.previousUnlocks, days);
        trendChart.setData(data.currentDaysMs, data.previousDaysMs, days);

        weeklyAppsContainer.removeAllViews();
        if (data.apps.isEmpty()) {
            weeklyEmpty.setVisibility(View.VISIBLE);
            return;
        }
        weeklyEmpty.setVisibility(View.GONE);

        long maxAppMs = 0;
        for (UsageCalculator.WeeklyAppUsage a : data.apps) {
            maxAppMs = Math.max(maxAppMs, Math.max(a.currentMs, a.previousMs));
        }

        LayoutInflater inflater = LayoutInflater.from(this);
        int limit = Math.min(data.apps.size(), 25);
        for (int i = 0; i < limit; i++) {
            final UsageCalculator.WeeklyAppUsage app = data.apps.get(i);
            View row = inflater.inflate(R.layout.item_weekly_app, weeklyAppsContainer, false);
            ImageView icon = row.findViewById(R.id.app_icon);
            TextView name = row.findViewById(R.id.app_name);
            TextView time = row.findViewById(R.id.app_time);
            TextView delta = row.findViewById(R.id.app_delta);
            ProgressBar barCur = row.findViewById(R.id.app_bar_cur);
            ProgressBar barPrev = row.findViewById(R.id.app_bar_prev);

            name.setText(app.label);
            time.setText(UsageCalculator.formatDuration(app.currentMs));
            if (app.icon != null) icon.setImageDrawable(app.icon);
            else icon.setImageResource(android.R.drawable.sym_def_app_icon);

            long appDiff = app.currentMs - app.previousMs;
            if (app.previousMs > 0 && Math.abs(appDiff) >= 60_000L) {
                delta.setVisibility(View.VISIBLE);
                if (appDiff < 0) {
                    delta.setText("-" + UsageCalculator.formatDuration(-appDiff));
                    delta.setTextColor(0xFF16A34A);
                } else {
                    delta.setText("+" + UsageCalculator.formatDuration(appDiff));
                    delta.setTextColor(0xFFDC2626);
                }
            } else {
                delta.setVisibility(View.GONE);
            }

            barCur.setProgress(maxAppMs > 0 ? (int) (app.currentMs * 1000 / maxAppMs) : 0);
            barPrev.setProgress(maxAppMs > 0 ? (int) (app.previousMs * 1000 / maxAppMs) : 0);

            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openAppDetails(app.packageName); }
            });
            weeklyAppsContainer.addView(row);
        }
    }

    private void renderDailyPeriods(UsageCalculator.DayUsage day) {
        long periodSum = 0;
        for (long v : day.periodMs) periodSum += v;
        if (day.firstUnlockMs <= 0 && periodSum <= 0) {
            dailyPeriodsBox.setVisibility(View.GONE);
            return;
        }
        dailyPeriodsBox.setVisibility(View.VISIBLE);

        if (day.firstUnlockMs > 0) {
            String hhmm = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(day.firstUnlockMs));
            dailyFirstUnlock.setText(getString(R.string.daily_first_unlock, hhmm));
            dailyFirstUnlock.setVisibility(View.VISIBLE);
        } else {
            dailyFirstUnlock.setVisibility(View.GONE);
        }

        if (periodSum > 0) {
            dailyPeriodsBar.setVisibility(View.VISIBLE);
            dailyPeriodsLegend.setVisibility(View.VISIBLE);
            dailyPeriodsBar.setPeriods(day.periodMs);

            String[] labels = { "Madrug.", "Manhã", "Tarde", "Noite" };
            SpannableStringBuilder sb = new SpannableStringBuilder();
            for (int i = 0; i < 4; i++) {
                if (i > 0) sb.append("  ");
                int dotStart = sb.length();
                sb.append("●");
                sb.setSpan(new ForegroundColorSpan(DayPeriodsBarView.COLORS[i]), dotStart, dotStart + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.append(" ").append(labels[i]).append(" ").append(UsageCalculator.formatDuration(day.periodMs[i]));
            }
            dailyPeriodsLegend.setText(sb);
        } else {
            dailyPeriodsBar.setVisibility(View.GONE);
            dailyPeriodsLegend.setVisibility(View.GONE);
        }
    }

    private void renderWeeklyPeakMin(UsageCalculator.WeeklySummary data, int days) {
        String[] dayNames = { "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom" };
        int maxIdx = -1;
        int minIdx = -1;
        for (int i = 0; i < days && i < 7; i++) {
            long ms = data.currentDaysMs[i];
            if (ms <= 0) continue;
            if (maxIdx < 0 || ms > data.currentDaysMs[maxIdx]) maxIdx = i;
            if (minIdx < 0 || ms < data.currentDaysMs[minIdx]) minIdx = i;
        }
        if (maxIdx < 0) {
            weeklyPeakMin.setVisibility(View.GONE);
            return;
        }
        weeklyPeakMin.setVisibility(View.VISIBLE);
        if (maxIdx == minIdx) {
            weeklyPeakMin.setText(getString(
                    R.string.weekly_peak_only,
                    dayNames[maxIdx],
                    UsageCalculator.formatDuration(data.currentDaysMs[maxIdx])));
        } else {
            weeklyPeakMin.setText(getString(
                    R.string.weekly_peak_min,
                    dayNames[maxIdx],
                    UsageCalculator.formatDuration(data.currentDaysMs[maxIdx]),
                    dayNames[minIdx],
                    UsageCalculator.formatDuration(data.currentDaysMs[minIdx])));
        }
    }

    private final class AppAdapter extends BaseAdapter {
        private List<UsageCalculator.AppUsage> items = new ArrayList<>();
        private long max;

        void setData(List<UsageCalculator.AppUsage> data, long max) {
            this.items = data;
            this.max = max;
            notifyDataSetChanged();
        }

        @Override public int getCount() { return items.size(); }
        @Override public UsageCalculator.AppUsage getItem(int position) { return items.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Holder h;
            if (convertView == null) {
                convertView = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_app, parent, false);
                h = new Holder();
                h.icon = convertView.findViewById(R.id.app_icon);
                h.name = convertView.findViewById(R.id.app_name);
                h.time = convertView.findViewById(R.id.app_time);
                h.bar = convertView.findViewById(R.id.app_bar);
                convertView.setTag(h);
            } else {
                h = (Holder) convertView.getTag();
            }
            UsageCalculator.AppUsage app = items.get(position);
            h.name.setText(app.label);
            h.time.setText(UsageCalculator.formatDuration(app.timeMs));
            if (app.icon != null) h.icon.setImageDrawable(app.icon);
            else h.icon.setImageResource(android.R.drawable.sym_def_app_icon);
            h.bar.setProgress(max > 0 ? (int) (app.timeMs * 1000 / max) : 0);
            return convertView;
        }
    }

    private static final class Holder {
        ImageView icon;
        TextView name, time;
        ProgressBar bar;
    }
}
