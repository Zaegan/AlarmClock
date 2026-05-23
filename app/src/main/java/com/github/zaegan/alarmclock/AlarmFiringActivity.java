package com.github.zaegan.alarmclock;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;

/**
 * Full-screen activity surfaced when an alarm is firing. The service
 * (AlarmService) holds the actual ringtone / vibration; this activity
 * just shows the time + label and the Snooze / Dismiss buttons.
 *
 * The user can also dismiss by hitting the back button (which we treat
 * the same as the Dismiss button — pressing back to silence a screaming
 * phone is the obvious affordance).
 */
public class AlarmFiringActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Show on lock screen + turn screen on (programmatic for older APIs
        // where the manifest attributes don't apply).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
            KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
            if (km != null) km.requestDismissKeyguard(this, null);
        } else {
            getWindow().addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                  | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                  | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                  | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_alarm_firing);

        long alarmId = getIntent().getLongExtra(AlarmService.EXTRA_ALARM_ID, -1L);
        Alarm alarm  = alarmId >= 0 ? new AlarmStorage(this).findById(alarmId) : null;

        TextView tvTime  = findViewById(R.id.tvFireTime);
        TextView tvLabel = findViewById(R.id.tvFireLabel);

        if (alarm != null) {
            tvTime.setText(formatTime(alarm.hour, alarm.minute));
            if (alarm.label != null && !alarm.label.isEmpty()) {
                tvLabel.setVisibility(android.view.View.VISIBLE);
                tvLabel.setText(alarm.label);
            } else {
                tvLabel.setVisibility(android.view.View.GONE);
            }
        } else {
            // Fallback if the alarm somehow got deleted between scheduling
            // and firing — show generic copy and still let the user dismiss.
            tvTime.setText(R.string.alarm_firing_fallback_title);
            tvLabel.setVisibility(android.view.View.GONE);
        }

        Button btnSnooze  = findViewById(R.id.btnSnooze);
        Button btnDismiss = findViewById(R.id.btnDismiss);

        btnSnooze.setOnClickListener(v  -> sendToService(AlarmService.ACTION_SNOOZE, alarmId));
        btnDismiss.setOnClickListener(v -> sendToService(AlarmService.ACTION_DISMISS, alarmId));
    }

    @Override
    public void onBackPressed() {
        long alarmId = getIntent().getLongExtra(AlarmService.EXTRA_ALARM_ID, -1L);
        sendToService(AlarmService.ACTION_DISMISS, alarmId);
    }

    private void sendToService(String action, long alarmId) {
        Intent i = new Intent(this, AlarmService.class);
        i.setAction(action);
        i.putExtra(AlarmService.EXTRA_ALARM_ID, alarmId);
        startService(i);
        finish();
    }

    private String formatTime(int h, int m) {
        if (DateFormat.is24HourFormat(this)) {
            return String.format(Locale.getDefault(), "%02d:%02d", h, m);
        }
        int hour12 = h == 0 ? 12 : (h > 12 ? h - 12 : h);
        String ampm = h < 12 ? "AM" : "PM";
        return String.format(Locale.getDefault(), "%d:%02d %s", hour12, m, ampm);
    }
}
