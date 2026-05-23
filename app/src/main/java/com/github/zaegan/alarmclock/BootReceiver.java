package com.github.zaegan.alarmclock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Reschedules every enabled alarm after device reboot. Listens for the
 * standard BOOT_COMPLETED, the locked-boot variant (direct-boot-aware
 * devices that need to fire earlier), and the HTC QUICKBOOT_POWERON.
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (action == null) return;

        switch (action) {
            case Intent.ACTION_BOOT_COMPLETED:
            case Intent.ACTION_LOCKED_BOOT_COMPLETED:
            case "android.intent.action.QUICKBOOT_POWERON":
            case "com.htc.intent.action.QUICKBOOT_POWERON":
                AlarmScheduler.rescheduleAll(context);
                break;
            default:
                // ignore — manifest filters this out anyway
        }
    }
}
