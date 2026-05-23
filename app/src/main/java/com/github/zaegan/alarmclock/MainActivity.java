package com.github.zaegan.alarmclock;

import android.Manifest;
import android.app.AlarmManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.util.List;

public class MainActivity extends AppCompatActivity implements AlarmAdapter.Listener {

    private static final String PREFS_SETTINGS = "alarmclock_settings";
    private static final String KEY_THEME      = "theme_mode";

    private static final int REQ_NOTIFICATIONS = 1001;

    private AlarmStorage  storage;
    private AlarmAdapter  adapter;
    private TextView      tvEmpty;

    // ── Lifecycle ──────────────────────────────────────────────────────────

    public static void applyTheme(String mode) {
        switch (mode) {
            case "dark":   AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);  break;
            case "light":  AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);   break;
            default:       AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM); break;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        applyTheme(getSharedPreferences(PREFS_SETTINGS, MODE_PRIVATE)
                .getString(KEY_THEME, "system"));
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setTitle(R.string.app_name);

        storage = new AlarmStorage(this);

        RecyclerView rv = findViewById(R.id.rvAlarms);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new AlarmAdapter(storage.load(), this);
        rv.setAdapter(adapter);

        tvEmpty = findViewById(R.id.tvEmpty);
        updateEmptyState();

        FloatingActionButton fab = findViewById(R.id.fabAdd);
        fab.setOnClickListener(v -> showEditDialog(null));

        requestNotificationPermissionIfNeeded();
        warnIfExactAlarmsBlocked();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Reload in case anything changed underneath us.
        adapter.setAlarms(storage.load());
        updateEmptyState();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_theme) {
            showThemeDialog();
            return true;
        } else if (id == R.id.action_privacy) {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse(getString(R.string.privacy_policy_url))));
            return true;
        } else if (id == R.id.action_rate) {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("market://details?id=" + getPackageName())));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    // ── Adapter callbacks ─────────────────────────────────────────────────

    @Override
    public void onAlarmClicked(Alarm alarm) {
        showEditDialog(alarm);
    }

    @Override
    public void onAlarmToggled(Alarm alarm, boolean enabled) {
        alarm.enabled = enabled;
        storage.upsert(alarm);
        if (enabled) {
            AlarmScheduler.schedule(this, alarm);
            showNextFireToast(alarm);
        } else {
            AlarmScheduler.cancel(this, alarm);
        }
    }

    @Override
    public void onAlarmLongPressed(Alarm alarm) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete_title)
                .setMessage(getString(R.string.delete_message_fmt,
                        formatTime(alarm.hour, alarm.minute)))
                .setPositiveButton(R.string.delete, (d, w) -> {
                    AlarmScheduler.cancel(this, alarm);
                    storage.delete(alarm.id);
                    adapter.setAlarms(storage.load());
                    updateEmptyState();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    // ── Edit dialog (create new + edit existing) ──────────────────────────

    private void showEditDialog(final Alarm existing) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_alarm_edit, null);
        TimePicker timePicker = view.findViewById(R.id.timePicker);
        EditText etLabel      = view.findViewById(R.id.etLabel);

        timePicker.setIs24HourView(android.text.format.DateFormat.is24HourFormat(this));

        if (existing != null) {
            timePicker.setHour(existing.hour);
            timePicker.setMinute(existing.minute);
            etLabel.setText(existing.label);
        } else {
            java.util.Calendar c = java.util.Calendar.getInstance();
            timePicker.setHour(c.get(java.util.Calendar.HOUR_OF_DAY));
            timePicker.setMinute(0);
        }

        int titleRes = existing == null ? R.string.new_alarm : R.string.edit_alarm;

        new MaterialAlertDialogBuilder(this)
                .setTitle(titleRes)
                .setView(view)
                .setPositiveButton(R.string.save, (d, w) -> {
                    timePicker.clearFocus();   // commit any in-progress text input
                    int hour   = timePicker.getHour();
                    int minute = timePicker.getMinute();
                    String label = etLabel.getText().toString().trim();
                    Alarm a = existing == null
                            ? Alarm.createNew(hour, minute, label)
                            : new Alarm(existing.id, hour, minute, label, true);
                    storage.upsert(a);
                    AlarmScheduler.schedule(this, a);
                    adapter.setAlarms(storage.load());
                    updateEmptyState();
                    showNextFireToast(a);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    // ── Theme picker (matches ZaeganPass pattern) ─────────────────────────

    private void showThemeDialog() {
        String current = getSharedPreferences(PREFS_SETTINGS, MODE_PRIVATE)
                .getString(KEY_THEME, "system");
        final String[] labels = {
                getString(R.string.theme_light),
                getString(R.string.theme_dark),
                getString(R.string.theme_system)
        };
        final String[] values = {"light", "dark", "system"};
        int checked = 2;
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(current)) { checked = i; break; }
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.theme_dialog_title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    String mode = values[which];
                    getSharedPreferences(PREFS_SETTINGS, MODE_PRIVATE)
                            .edit().putString(KEY_THEME, mode).apply();
                    applyTheme(mode);
                    dialog.dismiss();
                    recreate();
                })
                .show();
    }

    // ── Permissions ───────────────────────────────────────────────────────

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) return;
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                REQ_NOTIFICATIONS);
    }

    /**
     * On Android 12/13, SCHEDULE_EXACT_ALARM can be revoked by the user.
     * USE_EXACT_ALARM (granted automatically on 14+) doesn't have this
     * problem. If we land in the "exact alarms not allowed" state, prompt
     * the user once to fix it in system settings.
     */
    private void warnIfExactAlarmsBlocked() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return;          // < 12
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return; // 14+, USE_EXACT_ALARM covers us
        AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
        if (am == null || am.canScheduleExactAlarms()) return;

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.exact_alarms_title)
                .setMessage(R.string.exact_alarms_message)
                .setPositiveButton(R.string.open_settings, (d, w) -> {
                    Intent i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                    i.setData(Uri.parse("package:" + getPackageName()));
                    try {
                        startActivity(i);
                    } catch (Exception e) {
                        Toast.makeText(this, R.string.exact_alarms_settings_unavailable,
                                Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton(R.string.dismiss, null)
                .show();
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    private void updateEmptyState() {
        boolean empty = adapter.getItemCount() == 0;
        tvEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
    }

    private void showNextFireToast(Alarm a) {
        long ms = a.nextTriggerMillis() - System.currentTimeMillis();
        long hrs = ms / (1000L * 60L * 60L);
        long mins = (ms / (1000L * 60L)) % 60L;
        String msg;
        if (hrs == 0 && mins == 0) {
            msg = getString(R.string.next_fire_soon);
        } else if (hrs == 0) {
            msg = getString(R.string.next_fire_minutes_fmt, mins);
        } else {
            msg = getString(R.string.next_fire_hours_minutes_fmt, hrs, mins);
        }
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private String formatTime(int h, int m) {
        if (android.text.format.DateFormat.is24HourFormat(this)) {
            return String.format(java.util.Locale.getDefault(), "%02d:%02d", h, m);
        }
        int hour12 = h == 0 ? 12 : (h > 12 ? h - 12 : h);
        String ampm = h < 12 ? "AM" : "PM";
        return String.format(java.util.Locale.getDefault(), "%d:%02d %s", hour12, m, ampm);
    }
}
