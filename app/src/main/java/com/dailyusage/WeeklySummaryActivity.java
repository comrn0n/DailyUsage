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

import java.util.ArrayList;
import java.util.List;

public class WeeklySummaryActivity extends Activity {

    private TextView statusText, curTotalText, curAvgText, prevTotalText, prevAvgText, emptyText;
    private final WeeklyAdapter adapter = new WeeklyAdapter();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_weekly);

        findViewById(R.id.back_btn).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });

        statusText = findViewById(R.id.weekly_status);
        curTotalText = findViewById(R.id.weekly_cur_total);
        curAvgText = findViewById(R.id.weekly_cur_avg);
        prevTotalText = findViewById(R.id.weekly_prev_total);
        prevAvgText = findViewById(R.id.weekly_prev_avg);
        emptyText = findViewById(R.id.weekly_empty);

        ListView list = findViewById(R.id.weekly_list);
        list.setAdapter(adapter);
        list.setEmptyView(emptyText);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                UsageCalculator.WeeklyAppUsage app = adapter.getItem(position);
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.packageName));
                try { startActivity(i); } catch (Exception ignored) { }
            }
        });

        load();
    }

    private void load() {
        new Thread(new Runnable() {
            @Override public void run() {
                final UsageCalculator.WeeklySummary data = UsageCalculator.computeWeekly(getApplicationContext());
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (isFinishing()) return;
                        render(data);
                    }
                });
            }
        }).start();
    }

    private void render(UsageCalculator.WeeklySummary data) {
        curTotalText.setText(UsageCalculator.formatDuration(data.currentTotalMs));
        curAvgText.setText(getString(R.string.weekly_avg, UsageCalculator.formatDuration(data.currentTotalMs / 7)));
        prevTotalText.setText(UsageCalculator.formatDuration(data.previousTotalMs));
        prevAvgText.setText(getString(R.string.weekly_avg, UsageCalculator.formatDuration(data.previousTotalMs / 7)));

        long diff = data.currentTotalMs - data.previousTotalMs;
        if (data.previousTotalMs <= 0) {
            statusText.setText(R.string.weekly_no_prev);
            statusText.setTextColor(0xFFFFFFFF);
        } else {
            int pct = Math.max(1, (int) Math.round(Math.abs(diff) * 100.0 / data.previousTotalMs));
            if (diff < -60_000L) {
                statusText.setText(getString(R.string.weekly_improved, UsageCalculator.formatDuration(-diff), pct));
                statusText.setTextColor(0xFF86EFAC);
            } else if (diff > 60_000L) {
                statusText.setText(getString(R.string.weekly_worsened, UsageCalculator.formatDuration(diff), pct));
                statusText.setTextColor(0xFFFCA5A5);
            } else {
                statusText.setText(R.string.weekly_same);
                statusText.setTextColor(0xFFFFFFFF);
            }
        }

        emptyText.setText(R.string.no_usage);
        long max = data.apps.isEmpty() ? 0 : data.apps.get(0).currentMs;
        adapter.setData(data.apps, max);
    }

    private final class WeeklyAdapter extends BaseAdapter {
        private List<UsageCalculator.WeeklyAppUsage> items = new ArrayList<>();
        private long max;

        void setData(List<UsageCalculator.WeeklyAppUsage> data, long max) {
            this.items = data;
            this.max = max;
            notifyDataSetChanged();
        }

        @Override public int getCount() { return items.size(); }
        @Override public UsageCalculator.WeeklyAppUsage getItem(int position) { return items.get(position); }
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
            UsageCalculator.WeeklyAppUsage app = items.get(position);
            h.name.setText(app.label);

            String curStr = UsageCalculator.formatDuration(app.currentMs);
            long diff = app.currentMs - app.previousMs;
            if (app.previousMs > 0 && Math.abs(diff) >= 60_000L) {
                String sign = diff > 0 ? "+" : "-";
                h.time.setText(curStr + " (" + sign + UsageCalculator.formatDuration(Math.abs(diff)) + ")");
            } else {
                h.time.setText(curStr);
            }

            if (app.icon != null) h.icon.setImageDrawable(app.icon);
            else h.icon.setImageResource(android.R.drawable.sym_def_app_icon);
            h.bar.setProgress(max > 0 ? (int) (app.currentMs * 1000 / max) : 0);
            return convertView;
        }
    }

    private static final class Holder {
        ImageView icon;
        TextView name, time;
        ProgressBar bar;
    }
}
