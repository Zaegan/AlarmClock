package com.github.zaegan.alarmclock;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;

/**
 * Foreground service that holds an alarm-firing's audible / haptic state.
 * Started by AlarmReceiver when an alarm goes off; stopped when the user
 * dismisses or snoozes via AlarmFiringActivity.
 *
 * One firing at a time. If a second alarm fires while one is already
 * ringing, the second one cancels and replaces the first — the service
 * is a singleton.
 */
public class AlarmService extends Service {

    public static final String ACTION_FIRE    = "com.github.zaegan.alarmclock.AlarmService.FIRE";
    public static final String ACTION_SNOOZE  = "com.github.zaegan.alarmclock.AlarmService.SNOOZE";
    public static final String ACTION_DISMISS = "com.github.zaegan.alarmclock.AlarmService.DISMISS";

    public static final String EXTRA_ALARM_ID = "alarm_id";

    private static final long SNOOZE_MS = 9L * 60L * 1000L;

    private static final String CHANNEL_ID  = "alarm_firing";
    private static final int    NOTIF_ID    = 9001;
    private static final String WAKE_TAG    = "Alarmclock:firing";

    private MediaPlayer            player;
    private Vibrator               vibrator;
    private PowerManager.WakeLock  wakeLock;
    private long                   currentAlarmId = -1L;

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || intent.getAction() == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        String action = intent.getAction();
        long alarmId  = intent.getLongExtra(EXTRA_ALARM_ID, currentAlarmId);

        if (ACTION_FIRE.equals(action)) {
            startFiring(alarmId);
        } else if (ACTION_SNOOZE.equals(action)) {
            handleSnooze(alarmId);
        } else if (ACTION_DISMISS.equals(action)) {
            handleDismiss(alarmId);
        } else {
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        stopAudible();
        releaseWakeLock();
        super.onDestroy();
    }

    // ── Firing path ────────────────────────────────────────────────────────

    private void startFiring(long alarmId) {
        currentAlarmId = alarmId;
        Alarm alarm = new AlarmStorage(this).findById(alarmId);

        ensureChannel();
        startForeground(NOTIF_ID, buildNotification(alarm));
        acquireWakeLock();
        startRingtone();
        startVibration();
        launchFiringActivity(alarm);
    }

    private void launchFiringActivity(Alarm alarm) {
        Intent i = new Intent(this, AlarmFiringActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TASK
                | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        if (alarm != null) {
            i.putExtra(EXTRA_ALARM_ID, alarm.id);
        }
        startActivity(i);
    }

    private void handleSnooze(long alarmId) {
        Alarm alarm = new AlarmStorage(this).findById(alarmId);
        if (alarm != null) {
            AlarmScheduler.scheduleSnooze(this, alarm, SNOOZE_MS);
        }
        stopSelfClean();
    }

    private void handleDismiss(long alarmId) {
        // Re-arm the daily cycle: schedule() picks "today if future, else tomorrow",
        // and we're just past the firing time, so this targets tomorrow.
        Alarm alarm = new AlarmStorage(this).findById(alarmId);
        if (alarm != null && alarm.enabled) {
            AlarmScheduler.schedule(this, alarm);
        }
        stopSelfClean();
    }

    private void stopSelfClean() {
        stopAudible();
        releaseWakeLock();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    // ── Audible / haptic ───────────────────────────────────────────────────

    private void startRingtone() {
        Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        if (uri == null) {
            uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        }
        if (uri == null) return;

        try {
            player = new MediaPlayer();
            player.setDataSource(this, uri);
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            player.setLooping(true);
            player.prepare();
            player.start();
        } catch (Exception e) {
            // If the ringtone fails (bad URI / permissions), don't crash —
            // the vibration alone still constitutes an "alarm" cue.
            player = null;
        }
    }

    private void startVibration() {
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (vibrator == null || !vibrator.hasVibrator()) return;

        long[] pattern = {0, 1000, 1000};   // 0ms wait, 1s on, 1s off — repeat
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            VibrationEffect e = VibrationEffect.createWaveform(pattern, 0);
            vibrator.vibrate(e);
        } else {
            vibrator.vibrate(pattern, 0);
        }
    }

    private void stopAudible() {
        if (player != null) {
            try { if (player.isPlaying()) player.stop(); } catch (Exception ignored) {}
            try { player.release(); } catch (Exception ignored) {}
            player = null;
        }
        if (vibrator != null) {
            try { vibrator.cancel(); } catch (Exception ignored) {}
            vibrator = null;
        }
    }

    // ── Wake lock ──────────────────────────────────────────────────────────

    private void acquireWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) return;
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm == null) return;
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_TAG);
        // 10-minute cap — well past snooze interval. The service's own
        // teardown will release sooner in the normal case.
        wakeLock.acquire(10L * 60L * 1000L);
    }

    private void releaseWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) {
            try { wakeLock.release(); } catch (Exception ignored) {}
        }
        wakeLock = null;
    }

    // ── Notification ───────────────────────────────────────────────────────

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm == null) return;
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return;

        NotificationChannel ch = new NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_firing),
                NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription(getString(R.string.notif_channel_firing_desc));
        // The service plays its own sound via MediaPlayer with USAGE_ALARM —
        // don't double up on a notification-channel sound.
        ch.setSound(null, null);
        ch.enableVibration(false);
        nm.createNotificationChannel(ch);
    }

    private Notification buildNotification(Alarm alarm) {
        String title = getString(R.string.notif_firing_title);
        String text;
        if (alarm != null && alarm.label != null && !alarm.label.isEmpty()) {
            text = alarm.label;
        } else {
            text = getString(R.string.notif_firing_text);
        }

        Intent contentIntent = new Intent(this, AlarmFiringActivity.class);
        contentIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (alarm != null) contentIntent.putExtra(EXTRA_ALARM_ID, alarm.id);

        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            piFlags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent contentPi = PendingIntent.getActivity(this, 0, contentIntent, piFlags);

        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            b = new Notification.Builder(this, CHANNEL_ID);
        } else {
            //noinspection deprecation
            b = new Notification.Builder(this);
        }
        b.setSmallIcon(R.drawable.ic_alarm_notification)
         .setContentTitle(title)
         .setContentText(text)
         .setContentIntent(contentPi)
         .setOngoing(true)
         .setAutoCancel(false)
         .setCategory(Notification.CATEGORY_ALARM)
         .setFullScreenIntent(contentPi, true);
        return b.build();
    }
}
