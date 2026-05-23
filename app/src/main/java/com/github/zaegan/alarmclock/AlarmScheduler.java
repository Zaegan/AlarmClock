package com.github.zaegan.alarmclock;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;

import java.util.List;

/**
 * Wraps AlarmManager for the alarm clock's needs. Uses setAlarmClock() —
 * the highest-priority scheduling method, exact even in Doze, surfaces
 * the system "next alarm" indicator on the lock screen / status bar.
 *
 * Each alarm's PendingIntent uses the alarm id (truncated to int) as
 * requestCode so scheduling/cancelling is per-alarm.
 */
public class AlarmScheduler {

    private static final String ACTION_FIRE = "com.github.zaegan.alarmclock.ACTION_FIRE";
    private static final String EXTRA_ALARM_ID = "alarm_id";

    // ── Scheduling ─────────────────────────────────────────────────────────

    public static void schedule(Context ctx, Alarm alarm) {
        if (!alarm.enabled) {
            cancel(ctx, alarm);
            return;
        }
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        long trigger = alarm.nextTriggerMillis();
        PendingIntent fireIntent = firePendingIntent(ctx, alarm.id);
        PendingIntent showIntent = showPendingIntent(ctx);

        AlarmManager.AlarmClockInfo info =
                new AlarmManager.AlarmClockInfo(trigger, showIntent);
        am.setAlarmClock(info, fireIntent);
    }

    /** Schedule a one-shot snooze for the given alarm, delayMs in the future. */
    public static void scheduleSnooze(Context ctx, Alarm alarm, long delayMs) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        long trigger = System.currentTimeMillis() + delayMs;
        PendingIntent fireIntent = firePendingIntent(ctx, alarm.id);
        PendingIntent showIntent = showPendingIntent(ctx);

        AlarmManager.AlarmClockInfo info =
                new AlarmManager.AlarmClockInfo(trigger, showIntent);
        am.setAlarmClock(info, fireIntent);
    }

    public static void cancel(Context ctx, Alarm alarm) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        am.cancel(firePendingIntent(ctx, alarm.id));
    }

    /** Reschedule every enabled alarm — call from BOOT_COMPLETED. */
    public static void rescheduleAll(Context ctx) {
        List<Alarm> alarms = new AlarmStorage(ctx).load();
        for (Alarm a : alarms) {
            if (a.enabled) schedule(ctx, a);
        }
    }

    // ── Intent plumbing ────────────────────────────────────────────────────

    public static long getAlarmIdFromIntent(Intent intent) {
        if (intent == null) return -1L;
        return intent.getLongExtra(EXTRA_ALARM_ID, -1L);
    }

    private static PendingIntent firePendingIntent(Context ctx, long alarmId) {
        Intent intent = new Intent(ctx, AlarmReceiver.class);
        intent.setAction(ACTION_FIRE);
        intent.putExtra(EXTRA_ALARM_ID, alarmId);
        // Unique data URI per alarm — prevents PendingIntent collisions
        // even when requestCodes happen to collide on truncation.
        intent.setData(Uri.parse("alarmclock://alarm/" + alarmId));

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(ctx, (int) alarmId, intent, flags);
    }

    private static PendingIntent showPendingIntent(Context ctx) {
        Intent intent = new Intent(ctx, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getActivity(ctx, 0, intent, flags);
    }
}
