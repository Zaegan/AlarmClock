package com.github.zaegan.alarmclock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * Receives the alarm PendingIntent broadcast and forwards control to
 * AlarmService — which holds the ringtone / vibration / notification and
 * surfaces AlarmFiringActivity. We keep almost no logic here because
 * BroadcastReceivers have a 10-second execution budget; the service is
 * where real work happens.
 */
public class AlarmReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        long alarmId = AlarmScheduler.getAlarmIdFromIntent(intent);

        Intent svc = new Intent(context, AlarmService.class);
        svc.setAction(AlarmService.ACTION_FIRE);
        svc.putExtra(AlarmService.EXTRA_ALARM_ID, alarmId);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(svc);
        } else {
            context.startService(svc);
        }
    }
}
