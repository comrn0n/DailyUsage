package com.dailyusage;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class MainActivity extends Activity {

    /** O Android guarda os eventos detalhados por cerca de uma semana. */
    private static final int MAX_DAYS_BACK = 6;

    private int dayOffset = 0;
    private int requestId = 0;

    private TextView dateText, totalText, countText, emptyText;
    private View prevButton, nextButton, permissionCard, summaryCard;
    private ListView list;
    private final AppAdapter adapter = new AppAdapter();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        dateText = findViewById(R.id.date_text);
        totalText = findViewById(R.id.total_text);
        countText = findViewById(R.id.count_text);
        emptyText = findViewById(R.id.empty_text);
        prevButton = findViewById(R.id.prev_day);
        nextButton = findViewById(R.id.next_day);
        permissionCard = findViewById(R.id.permission_card);
        summaryCard = findViewById(R.id.summary_card);
        list = findViewById(R.id.app_list);
        list.setAdapter(adapter);
        list.setEmptyView(emptyText);

        prevButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (dayOffset > -MAX_DAYS_BACK) { dayOffset--; load(); } }
        });
        nextButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (dayOffset < 0) { dayOffset++; load(); } }
        });
        findViewById(R.id.grant_button).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openUsageAccessSettings(); }
        });
        findViewById(R.id.weekly_btn).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, WeeklySummaryActivity.class)); }
        });
        findViewById(R.id.customize_btn).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, CustomizeActivity.class)); }
        });
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                UsageCalculator.AppUsage app = adapter.getItem(position);
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.packageName));
                try { startActivity(i); } catch (Exception ignored) { }
            }
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        dayOffset = 0; // aberto pelo widget: mostrar hoje
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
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

    private void load() {
        updateHeader();
        boolean granted = UsageCalculator.hasPermission(this);
        permissionCard.setVisibility(granted ? View.GONE : View.VISIBLE);
        summaryCard.setVisibility(granted ? View.VISIBLE : View.GONE);
        list.setVisibility(granted ? View.VISIBLE : View.GONE);
        if (!granted) {
            adapter.setData(new ArrayList<UsageCalculator.AppUsage>(), 0);
            emptyText.setVisibility(View.GONE);
            return;
        }

        final int myRequest = ++requestId;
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
                        if (myRequest != requestId || isFinishing()) return;
                        totalText.setText(UsageCalculator.formatDuration(day.screenOnMs));
                        String appsUsed = getResources().getQuantityString(R.plurals.apps_used, day.apps.size(), day.apps.size());
                        String unlocks = getResources().getQuantityString(R.plurals.unlocks, day.unlocks, day.unlocks);
                        countText.setText(getString(R.string.summary_detail, UsageCalculator.formatDuration(day.totalMs), UsageCalculator.formatDuration(day.outsideAppsMs()), unlocks, appsUsed));
                        emptyText.setText(R.string.no_usage);
                        long max = day.apps.isEmpty() ? 0 : day.apps.get(0).timeMs;
                        adapter.setData(day.apps, max);
                    }
                });
            }
        }).start();
    }

    private void updateHeader() {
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
