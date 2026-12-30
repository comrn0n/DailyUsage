package com.dailyusage;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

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
    private static final String REPO_URL = "https://github.com/comrn0n/DailyUsage";
    // Cole aqui o link da sua plataforma de doação (Pix, Ko-fi, Buy Me a Coffee, etc.) quando configurar.
    private static final String DONATION_URL = "https://buymeacoffee.com/comrn0n";

    private static final int TAB_DAILY = 0;
    private static final int TAB_WEEKLY = 1;
    private static final int TAB_SETTINGS = 2;
    private static final int TAB_UPDATES = 3;
    private static final int TAB_ABOUT = 4;

    private static final String[] LANG_CODES = { AppPrefs.LANG_AUTO, "pt", "en", "es", "fr" };
    private static final String[] LANG_LABELS = { null, "Português", "English", "Español", "Français" };
    private static final int[] GOAL_OPTIONS_MIN = { 0, 120, 180, 240, 300, 360, 480 };

    private int activeTab = TAB_DAILY;
    private int dayOffset = 0;
    private int weekOffset = 0;
    private int dailyRequestId = 0;
    private int weeklyRequestId = 0;

    private TextView tabDaily, tabWeekly, tabSettings, tabUpdates, tabAbout;
    private View permissionCard, dailyContainer, weeklyContainer, settingsContainer, updatesContainer, aboutContainer;

    // Aba Atualizações
    private TextView updateCurrentVersion, updateStatus, updateNotes;
    private ProgressBar updateProgress;
    private Button checkUpdateBtn, installUpdateBtn;
    private AppUpdater.ReleaseInfo latestRelease;
    private boolean downloadedReady = false;
    private boolean updateBusy = false;

    // Aba Diário
    private TextView dateText, totalText, countText, emptyText, dailyFirstUnlock;
    private final TextView[] periodLabels = new TextView[4];
    private final TextView[] periodValues = new TextView[4];
    private View prevButton, nextButton, summaryCard, dailyPeriodsBox;
    private DayPeriodsBarView dailyPeriodsBar;
    private ListView list;
    private final AppAdapter adapter = new AppAdapter();

    // Aba Configuração
    private LinearLayout themeGroup, langGroup, settingsGoalGroup, settingsFontGroup, settingsScaleGroup, settingsWidgetSizeGroup;
    private Switch switchNotifUpdate, switchNotifWeekly;
    private TextView settingsOpacityValue;
    private SeekBar settingsOpacitySeek;
    private int selectedWidgetSize = 1; // 0=Pequeno, 1=Médio, 2=Grande
    private AlertDialog onboardingDialog;
    private boolean onboardingWaitingPerm = false;
    private View previewWidgetSmall, previewWidgetMedium, previewWidgetLarge;
    private UsageCalculator.DayUsage lastSampleDay;

    // Aba Semanal
    private TextView weekTitleText, weeklyPeriodSub, weeklyStatus;
    private TextView weeklyCurLabel, weeklyCurTotal, weeklyCurAvg, weeklyCurUnlocks, weeklyPrevTotal, weeklyPrevAvg, weeklyPrevUnlocks, weeklyPrevFullTotal, weeklyPeakMin, weeklyEmpty;
    private TextView monthlySummaryText, monthlyLegendOk, monthlyDayDetail;
    private View prevWeekBtn, nextWeekBtn, monthlyCard;
    private WeeklyBarChartView barChart, unlocksChart;
    private WeeklyTrendChartView trendChart;
    private MonthlyHeatmapView monthlyHeatmap;
    private LinearLayout weeklyAppsContainer;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(AppPrefs.wrapContext(newBase));
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("active_tab", activeTab);
        outState.putInt("day_offset", dayOffset);
        outState.putInt("week_offset", weekOffset);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tabDaily = findViewById(R.id.tab_daily);
        tabWeekly = findViewById(R.id.tab_weekly);
        tabSettings = findViewById(R.id.tab_settings);
        tabUpdates = findViewById(R.id.tab_updates);
        tabAbout = findViewById(R.id.tab_about);
        permissionCard = findViewById(R.id.permission_card);
        dailyContainer = findViewById(R.id.daily_container);
        weeklyContainer = findViewById(R.id.weekly_container);
        settingsContainer = findViewById(R.id.settings_container);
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
        periodLabels[0] = findViewById(R.id.period_label_0);
        periodLabels[1] = findViewById(R.id.period_label_1);
        periodLabels[2] = findViewById(R.id.period_label_2);
        periodLabels[3] = findViewById(R.id.period_label_3);
        periodValues[0] = findViewById(R.id.period_val_0);
        periodValues[1] = findViewById(R.id.period_val_1);
        periodValues[2] = findViewById(R.id.period_val_2);
        periodValues[3] = findViewById(R.id.period_val_3);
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
        monthlyCard = findViewById(R.id.monthly_card);
        monthlySummaryText = findViewById(R.id.monthly_summary_text);
        monthlyLegendOk = findViewById(R.id.monthly_legend_ok);
        monthlyDayDetail = findViewById(R.id.monthly_day_detail);
        monthlyHeatmap = findViewById(R.id.monthly_heatmap);
        monthlyHeatmap.setOnDaySelectedListener(new MonthlyHeatmapView.OnDaySelectedListener() {
            @Override public void onDaySelected(int dayOfMonth, long screenMs) {
                if (dayOfMonth <= 0) {
                    monthlyDayDetail.setVisibility(View.GONE);
                } else {
                    monthlyDayDetail.setVisibility(View.VISIBLE);
                    monthlyDayDetail.setText(getString(R.string.monthly_day_detail, dayOfMonth, UsageCalculator.formatDuration(screenMs)));
                }
            }
        });
        weeklyAppsContainer = findViewById(R.id.weekly_apps_container);

        tabDaily.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(TAB_DAILY); }
        });
        tabWeekly.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(TAB_WEEKLY); }
        });
        tabSettings.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(TAB_SETTINGS); }
        });
        tabUpdates.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(TAB_UPDATES); }
        });
        tabAbout.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(TAB_ABOUT); }
        });
        findViewById(R.id.about_repo_btn).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(REPO_URL));
                try { startActivity(i); } catch (Exception ignored) { }
            }
        });
        findViewById(R.id.about_coffee_btn).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!DONATION_URL.isEmpty()) {
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(DONATION_URL));
                    try { startActivity(i); } catch (Exception ignored) { }
                    return;
                }
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle(R.string.about_support_title)
                        .setMessage(R.string.about_support_soon)
                        .setPositiveButton(android.R.string.ok, null)
                        .setNeutralButton(R.string.about_repo_btn, new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface dialog, int which) {
                                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(REPO_URL));
                                try { startActivity(i); } catch (Exception ignored) { }
                            }
                        })
                        .show();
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
        initSettingsTab();
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                UsageCalculator.AppUsage app = adapter.getItem(position);
                openAppDetails(app.packageName);
            }
        });

        WeeklyReportReceiver.scheduleNext(this);
        UpdateCheckReceiver.schedule(this);
        if (savedInstanceState != null) {
            activeTab = savedInstanceState.getInt("active_tab", TAB_DAILY);
            dayOffset = savedInstanceState.getInt("day_offset", 0);
            weekOffset = savedInstanceState.getInt("week_offset", 0);
            updateTabUi();
        } else {
            applyIncomingIntent(getIntent());
            showOnboardingIfNeeded();
        }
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
            if (onboardingWaitingPerm) {
                onboardingWaitingPerm = false;
                if (onboardingDialog != null && onboardingDialog.isShowing()) {
                    onboardingDialog.dismiss();
                }
                showOnboardingWidgetStep();
            }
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
        TextView[] tabs = { tabDaily, tabWeekly, tabSettings, tabUpdates, tabAbout };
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
        if (activeTab == TAB_SETTINGS || activeTab == TAB_UPDATES || activeTab == TAB_ABOUT) {
            permissionCard.setVisibility(View.GONE);
            dailyContainer.setVisibility(View.GONE);
            weeklyContainer.setVisibility(View.GONE);
            settingsContainer.setVisibility(activeTab == TAB_SETTINGS ? View.VISIBLE : View.GONE);
            updatesContainer.setVisibility(activeTab == TAB_UPDATES ? View.VISIBLE : View.GONE);
            aboutContainer.setVisibility(activeTab == TAB_ABOUT ? View.VISIBLE : View.GONE);
            if (activeTab == TAB_SETTINGS) {
                refreshSettingsTab();
            } else if (activeTab == TAB_UPDATES && latestRelease == null && !updateBusy) {
                checkForUpdates();
            }
            return;
        }
        settingsContainer.setVisibility(View.GONE);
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
                    lastSampleDay = day;
                    WidgetUpdater.updateAll(getApplicationContext());
                    LiveUpdateService.start(getApplicationContext());
                }
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (myRequest != dailyRequestId || isFinishing()) return;
                        totalText.setText(UsageCalculator.formatDuration(day.screenOnMs));
                        String appsUsed = getResources().getQuantityString(R.plurals.apps_used, day.apps.size(), day.apps.size());
                        String unlocks = getResources().getQuantityString(R.plurals.unlocks, day.unlocks, day.unlocks);
                        countText.setText(getString(R.string.summary_detail, unlocks, appsUsed));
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
                final UsageCalculator.MonthHeatmap heatmap = UsageCalculator.computeMonthHeatmap(getApplicationContext());
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (myRequest != weeklyRequestId || isFinishing()) return;
                        renderWeekly(data);
                        renderMonthlyHeatmap(heatmap);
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
            String[] dayNames = getDayShortNames();
            String periodRange = days == 1 ? dayNames[0] : (dayNames[0] + "–" + dayNames[days - 1]);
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

    private String[] getDayShortNames() {
        String[] arr = getString(R.string.days_short).split(",");
        if (arr.length == 7) return arr;
        return new String[]{ "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom" };
    }

    private void renderDailyPeriods(UsageCalculator.DayUsage day) {
        if (day.firstUnlockMs > 0) {
            String hhmm = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(day.firstUnlockMs));
            dailyFirstUnlock.setText(getString(R.string.daily_first_unlock, hhmm));
            dailyFirstUnlock.setVisibility(View.VISIBLE);
        } else {
            dailyFirstUnlock.setVisibility(View.GONE);
        }

        long periodSum = 0;
        for (long v : day.periodMs) periodSum += v;
        if (periodSum <= 0) {
            dailyPeriodsBox.setVisibility(View.GONE);
            return;
        }
        dailyPeriodsBox.setVisibility(View.VISIBLE);
        dailyPeriodsBar.setPeriods(day.periodMs);

        String[] names = getString(R.string.periods_short).split(",");
        if (names.length < 4) names = new String[]{ "Madrug.", "Manhã", "Tarde", "Noite" };
        for (int i = 0; i < 4; i++) {
            SpannableStringBuilder sb = new SpannableStringBuilder("● " + names[i]);
            sb.setSpan(new ForegroundColorSpan(DayPeriodsBarView.COLORS[i]), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            periodLabels[i].setText(sb);
            periodValues[i].setText(UsageCalculator.formatDuration(day.periodMs[i]));
        }
    }

    private void renderWeeklyPeakMin(UsageCalculator.WeeklySummary data, int days) {
        String[] dayNames = getDayShortNames();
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

    private void renderMonthlyHeatmap(UsageCalculator.MonthHeatmap hm) {
        if (hm == null) {
            monthlyCard.setVisibility(View.GONE);
            return;
        }
        int limitMin = AppPrefs.getDailyGoalMinutes(this);
        if (limitMin <= 0) {
            monthlyCard.setVisibility(View.GONE);
            return;
        }
        monthlyCard.setVisibility(View.VISIBLE);
        long limitMs = limitMin * 60_000L;
        monthlyHeatmap.setData(hm, limitMs);
        monthlyDayDetail.setVisibility(View.GONE);

        String monthName = new SimpleDateFormat("MMMM", Locale.getDefault()).format(new Date(hm.monthStartMs));
        if (!monthName.isEmpty()) {
            monthName = monthName.substring(0, 1).toUpperCase(Locale.getDefault()) + monthName.substring(1);
        }

        int okDays = 0;
        for (int d = 1; d <= hm.todayDay; d++) {
            if (hm.dayScreenMs[d] > 0 && hm.dayScreenMs[d] <= limitMs) okDays++;
        }
        monthlyLegendOk.setVisibility(View.VISIBLE);
        monthlySummaryText.setText(getString(
                R.string.monthly_summary_limit,
                monthName,
                UsageCalculator.formatDuration(limitMs),
                okDays,
                hm.todayDay));
    }

    private void initSettingsTab() {
        themeGroup = findViewById(R.id.theme_group);
        langGroup = findViewById(R.id.lang_group);
        switchNotifUpdate = findViewById(R.id.switch_notif_update);
        switchNotifWeekly = findViewById(R.id.switch_notif_weekly);
        settingsGoalGroup = findViewById(R.id.settings_goal_group);
        settingsFontGroup = findViewById(R.id.settings_font_group);
        settingsScaleGroup = findViewById(R.id.settings_scale_group);
        settingsWidgetSizeGroup = findViewById(R.id.settings_widget_size_group);
        settingsOpacityValue = findViewById(R.id.settings_opacity_value);
        settingsOpacitySeek = findViewById(R.id.settings_opacity_seek);

        previewWidgetSmall = findViewById(R.id.preview_widget_small);
        previewWidgetMedium = findViewById(R.id.preview_widget_medium);
        previewWidgetLarge = findViewById(R.id.preview_widget_large);

        settingsOpacitySeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                settingsOpacityValue.setText(progress + "%");
                if (!fromUser) return;
                WidgetPrefs.saveInt(MainActivity.this, WidgetPrefs.KEY_BG_ALPHA, Math.round(progress * 255f / 100f));
                applyWidgetPreview(false);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                new Thread(new Runnable() {
                    @Override public void run() { WidgetUpdater.updateAll(getApplicationContext()); }
                }).start();
            }
        });

        findViewById(R.id.settings_reset_btn).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                WidgetPrefs.saveInt(MainActivity.this, WidgetPrefs.KEY_BG_ALPHA, WidgetPrefs.DEFAULT_BG_ALPHA);
                WidgetPrefs.saveInt(MainActivity.this, WidgetPrefs.KEY_FONT, WidgetPrefs.FONT_DEFAULT);
                WidgetPrefs.saveInt(MainActivity.this, WidgetPrefs.KEY_TEXT_SCALE, WidgetPrefs.DEFAULT_TEXT_SCALE);
                refreshSettingsTab();
                applyWidgetPreview(true);
            }
        });
        findViewById(R.id.settings_pin_widget_btn).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                requestPinSelectedWidget(selectedWidgetSize);
            }
        });
    }

    private void requestPinSelectedWidget(int sizeIndex) {
        if (!WidgetUpdater.pinWidget(this, sizeIndex)) {
            Toast.makeText(this, R.string.widget_pin_unsupported, Toast.LENGTH_LONG).show();
        }
    }

    private void showOnboardingIfNeeded() {
        if (AppPrefs.isOnboardingDone(this)) return;
        if (UsageCalculator.hasPermission(this)) {
            showOnboardingWidgetStep();
            return;
        }
        onboardingDialog = new AlertDialog.Builder(this)
                .setTitle(R.string.onboarding_welcome_title)
                .setMessage(R.string.onboarding_welcome_desc)
                .setCancelable(false)
                .setPositiveButton(R.string.grant, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        onboardingWaitingPerm = true;
                        openUsageAccessSettings();
                    }
                })
                .setNegativeButton(R.string.onboarding_skip, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        AppPrefs.setOnboardingDone(MainActivity.this, true);
                    }
                })
                .show();
    }

    private void showOnboardingWidgetStep() {
        if (isFinishing() || AppPrefs.isOnboardingDone(this)) return;
        float d = getResources().getDisplayMetrics().density;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Math.round(22 * d), Math.round(12 * d), Math.round(22 * d), Math.round(4 * d));

        TextView desc = new TextView(this);
        desc.setText(R.string.onboarding_widget_desc);
        desc.setTextColor(getColor(R.color.text_secondary));
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        box.addView(desc);

        android.widget.HorizontalScrollView hsv = new android.widget.HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Math.round(14 * d);
        hsv.setLayoutParams(rlp);

        final LinearLayout chipsRow = new LinearLayout(this);
        chipsRow.setOrientation(LinearLayout.HORIZONTAL);
        hsv.addView(chipsRow);
        box.addView(hsv);

        final String[] sizeNames = getString(R.string.widget_size_names).split(",");
        final int[] chosenSize = { selectedWidgetSize };
        final Runnable[] rebuild = new Runnable[1];
        rebuild[0] = new Runnable() {
            @Override public void run() {
                buildSettingsChips(chipsRow, sizeNames, chosenSize[0], new ChipClick() {
                    @Override public void onClick(int index) {
                        chosenSize[0] = index;
                        selectedWidgetSize = index;
                        rebuild[0].run();
                    }
                });
            }
        };
        rebuild[0].run();

        onboardingDialog = new AlertDialog.Builder(this)
                .setTitle(R.string.onboarding_widget_title)
                .setView(box)
                .setCancelable(false)
                .setPositiveButton(R.string.widget_pin_btn, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        AppPrefs.setOnboardingDone(MainActivity.this, true);
                        requestPinSelectedWidget(chosenSize[0]);
                    }
                })
                .setNeutralButton(R.string.onboarding_customize_first, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        AppPrefs.setOnboardingDone(MainActivity.this, true);
                        switchTab(TAB_SETTINGS);
                    }
                })
                .setNegativeButton(R.string.onboarding_later, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        AppPrefs.setOnboardingDone(MainActivity.this, true);
                    }
                })
                .show();
    }

    private void refreshSettingsTab() {
        String[] themeLabels = {
                getString(R.string.theme_auto),
                getString(R.string.theme_light),
                getString(R.string.theme_dark)
        };
        int curTheme = AppPrefs.getTheme(this);
        buildSettingsChips(themeGroup, themeLabels, curTheme, new ChipClick() {
            @Override public void onClick(int index) {
                if (index == AppPrefs.getTheme(MainActivity.this)) return;
                AppPrefs.setTheme(MainActivity.this, index);
                recreate();
            }
        });

        String[] langNames = new String[LANG_LABELS.length];
        langNames[0] = getString(R.string.lang_auto);
        for (int i = 1; i < LANG_LABELS.length; i++) langNames[i] = LANG_LABELS[i];
        String curLang = AppPrefs.getLanguage(this);
        int curLangIdx = 0;
        for (int i = 0; i < LANG_CODES.length; i++) {
            if (LANG_CODES[i].equals(curLang)) { curLangIdx = i; break; }
        }
        buildSettingsChips(langGroup, langNames, curLangIdx, new ChipClick() {
            @Override public void onClick(int index) {
                String code = LANG_CODES[index];
                if (code.equals(AppPrefs.getLanguage(MainActivity.this))) return;
                AppPrefs.setLanguage(MainActivity.this, code);
                new Thread(new Runnable() {
                    @Override public void run() { WidgetUpdater.updateAll(getApplicationContext()); }
                }).start();
                recreate();
            }
        });

        switchNotifUpdate.setOnCheckedChangeListener(null);
        switchNotifUpdate.setChecked(AppPrefs.isUpdateNotifEnabled(this));
        switchNotifUpdate.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                AppPrefs.setUpdateNotifEnabled(MainActivity.this, isChecked);
                if (isChecked) maybeRequestNotificationPermission();
                UpdateCheckReceiver.schedule(MainActivity.this);
                if (isChecked) UpdateCheckReceiver.checkIfDueAsync(MainActivity.this);
            }
        });

        switchNotifWeekly.setOnCheckedChangeListener(null);
        switchNotifWeekly.setChecked(AppPrefs.isWeeklyNotifEnabled(this));
        switchNotifWeekly.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                AppPrefs.setWeeklyNotifEnabled(MainActivity.this, isChecked);
                if (isChecked) maybeRequestNotificationPermission();
                WeeklyReportReceiver.scheduleNext(MainActivity.this);
            }
        });

        int curGoal = AppPrefs.getDailyGoalMinutes(this);
        String[] goalLabels = new String[GOAL_OPTIONS_MIN.length];
        int curGoalIdx = 0;
        for (int i = 0; i < GOAL_OPTIONS_MIN.length; i++) {
            int m = GOAL_OPTIONS_MIN[i];
            goalLabels[i] = m == 0 ? getString(R.string.goal_none) : (m / 60) + "h";
            if (m == curGoal) curGoalIdx = i;
        }
        buildSettingsChips(settingsGoalGroup, goalLabels, curGoalIdx, new ChipClick() {
            @Override public void onClick(int index) {
                AppPrefs.setDailyGoalMinutes(MainActivity.this, GOAL_OPTIONS_MIN[index]);
                refreshSettingsTab();
                applyWidgetPreview(true);
            }
        });

        WidgetPrefs prefs = WidgetPrefs.load(this);
        int pct = Math.round(prefs.bgAlpha * 100f / 255f);
        settingsOpacitySeek.setProgress(pct);
        settingsOpacityValue.setText(pct + "%");

        String[] fontNames = getString(R.string.font_names).split(",");
        buildSettingsChips(settingsFontGroup, fontNames, prefs.fontStyle, new ChipClick() {
            @Override public void onClick(int index) {
                WidgetPrefs.saveInt(MainActivity.this, WidgetPrefs.KEY_FONT, index);
                refreshSettingsTab();
                applyWidgetPreview(true);
            }
        });

        String[] scaleNames = getString(R.string.scale_names).split(",");
        buildSettingsChips(settingsScaleGroup, scaleNames, prefs.textScale, new ChipClick() {
            @Override public void onClick(int index) {
                WidgetPrefs.saveInt(MainActivity.this, WidgetPrefs.KEY_TEXT_SCALE, index);
                refreshSettingsTab();
                applyWidgetPreview(true);
            }
        });

        String[] sizeNames = getString(R.string.widget_size_names).split(",");
        buildSettingsChips(settingsWidgetSizeGroup, sizeNames, selectedWidgetSize, new ChipClick() {
            @Override public void onClick(int index) {
                selectedWidgetSize = index;
                refreshSettingsTab();
                applyWidgetPreview(false);
            }
        });

        applyWidgetPreview(false);
        if (lastSampleDay == null && UsageCalculator.hasPermission(this)) {
            new Thread(new Runnable() {
                @Override public void run() {
                    lastSampleDay = UsageCalculator.computeDay(getApplicationContext(), 0, false);
                    runOnUiThread(new Runnable() {
                        @Override public void run() { applyWidgetPreview(false); }
                    });
                }
            }).start();
        }
    }

    private interface ChipClick {
        void onClick(int index);
    }

    private void buildSettingsChips(LinearLayout container, String[] labels, int selected, final ChipClick listener) {
        container.removeAllViews();
        float d = getResources().getDisplayMetrics().density;
        int margin = Math.round(8 * d);
        int padH = Math.round(13 * d);
        int padV = Math.round(7 * d);
        int radius = Math.round(16 * d);
        int stroke = Math.max(1, Math.round(1 * d));

        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView chip = new TextView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(margin);
            chip.setLayoutParams(lp);
            chip.setText(labels[i]);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(padH, padV, padH, padV);

            boolean isSelected = idx == selected;
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(radius);
            gd.setColor(isSelected ? getColor(R.color.accent) : getColor(R.color.card));
            if (!isSelected) gd.setStroke(stroke, 0x33888888);
            chip.setBackground(gd);
            chip.setTextColor(isSelected ? Color.WHITE : getColor(R.color.text_primary));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { listener.onClick(idx); }
            });
            container.addView(chip);
        }
    }

    private void applyWidgetPreview(boolean updateRemote) {
        WidgetPrefs prefs = WidgetPrefs.load(this);
        int primary = getColor(R.color.widget_text_primary);
        int secondary = getColor(R.color.widget_text_secondary);
        int accent = getColor(R.color.widget_accent);
        float s = prefs.scaleFactor();
        Typeface tf = prefs.previewTypeface();

        previewWidgetSmall.setVisibility(selectedWidgetSize == 0 ? View.VISIBLE : View.GONE);
        previewWidgetMedium.setVisibility(selectedWidgetSize == 1 ? View.VISIBLE : View.GONE);
        previewWidgetLarge.setVisibility(selectedWidgetSize == 2 ? View.VISIBLE : View.GONE);

        View activeRoot = selectedWidgetSize == 0 ? previewWidgetSmall
                : (selectedWidgetSize == 2 ? previewWidgetLarge : previewWidgetMedium);

        ImageView pBg = activeRoot.findViewById(R.id.w_bg);
        ImageView pDot = activeRoot.findViewById(R.id.w_dot);
        ImageView pIcUnlock = activeRoot.findViewById(R.id.w_ic_unlock);
        ImageView pPillUnlocks = activeRoot.findViewById(R.id.w_pill_unlocks);
        TextView pTitle = activeRoot.findViewById(R.id.w_title);
        TextView pTotal = activeRoot.findViewById(R.id.w_total);
        TextView pUnlocks = activeRoot.findViewById(R.id.w_unlocks);
        TextView pUnlocksLabel = activeRoot.findViewById(R.id.w_unlocks_label);
        TextView pGoalText = activeRoot.findViewById(R.id.w_goal_text);
        View pGoalBarWrap = activeRoot.findViewById(R.id.w_goal_bar_wrap);
        ProgressBar pGoalBarGreen = activeRoot.findViewById(R.id.w_goal_bar_green);
        ProgressBar pGoalBarYellow = activeRoot.findViewById(R.id.w_goal_bar_yellow);
        ProgressBar pGoalBarRed = activeRoot.findViewById(R.id.w_goal_bar_red);

        pBg.setColorFilter(getColor(R.color.widget_bg));
        pBg.setImageAlpha(prefs.bgAlpha);
        pDot.setColorFilter(accent);
        pIcUnlock.setColorFilter(accent);
        pPillUnlocks.setColorFilter(getColor(R.color.widget_pill));

        long totalMs = lastSampleDay != null ? lastSampleDay.screenOnMs : 2 * 3600_000L + 15 * 60_000L;
        int unlocks = lastSampleDay != null ? lastSampleDay.unlocks : 18;

        pTotal.setText(UsageCalculator.formatDuration(totalMs));
        pUnlocks.setText(String.valueOf(unlocks));

        pTotal.setTextColor(primary);
        pTotal.setTypeface(tf);
        pUnlocks.setTextColor(primary);
        pUnlocks.setTypeface(tf);
        pTitle.setTextColor(secondary);
        pTitle.setTypeface(tf);

        if (selectedWidgetSize == 0) {
            pTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f * s);
            pTotal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f * s);
            pUnlocks.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * s);
        } else if (selectedWidgetSize == 1) {
            pTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f * s);
            pTotal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f * s);
            pUnlocks.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * s);
            if (pUnlocksLabel != null) {
                pUnlocksLabel.setTextColor(secondary);
                pUnlocksLabel.setTypeface(tf);
                pUnlocksLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * s);
            }
        } else {
            pTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * s);
            pTotal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f * s);
            pUnlocks.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f * s);
            if (pUnlocksLabel != null) {
                pUnlocksLabel.setTextColor(secondary);
                pUnlocksLabel.setTypeface(tf);
                pUnlocksLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f * s);
            }
        }

        int limitMin = AppPrefs.getDailyGoalMinutes(this);
        if (limitMin > 0) {
            long limitMs = limitMin * 60_000L;
            double ratio = (double) totalMs / limitMs;
            int progress = Math.min(1000, (int) (totalMs * 1000 / limitMs));
            boolean exceeded = totalMs > limitMs;

            pGoalBarWrap.setVisibility(View.VISIBLE);
            pGoalBarGreen.setVisibility(ratio < 0.50 ? View.VISIBLE : View.GONE);
            pGoalBarYellow.setVisibility(ratio >= 0.50 && ratio < 0.80 ? View.VISIBLE : View.GONE);
            pGoalBarRed.setVisibility(ratio >= 0.80 ? View.VISIBLE : View.GONE);
            ProgressBar activeBar = ratio < 0.50 ? pGoalBarGreen
                    : (ratio < 0.80 ? pGoalBarYellow : pGoalBarRed);
            activeBar.setProgress(progress);

            if (selectedWidgetSize == 0 && !exceeded) {
                pGoalText.setVisibility(View.GONE);
            } else {
                pGoalText.setVisibility(View.VISIBLE);
                pGoalText.setTextColor(secondary);
                pGoalText.setTypeface(tf);
                float baseSp = selectedWidgetSize == 2 ? 10.5f : (selectedWidgetSize == 1 ? 10f : 9f);
                pGoalText.setTextSize(TypedValue.COMPLEX_UNIT_SP, baseSp * s);
                pGoalText.setText(exceeded
                        ? getString(selectedWidgetSize == 0 ? R.string.widget_limit_exceeded_short : R.string.widget_limit_exceeded,
                                UsageCalculator.formatDuration(totalMs - limitMs))
                        : getString(R.string.widget_limit_label, UsageCalculator.formatDuration(limitMs)));
            }
        } else {
            pGoalText.setVisibility(View.GONE);
            pGoalBarWrap.setVisibility(View.GONE);
        }

        if (updateRemote) {
            new Thread(new Runnable() {
                @Override public void run() { WidgetUpdater.updateAll(getApplicationContext()); }
            }).start();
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
