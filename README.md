# Alarmclock

A simple, fully-local Android alarm clock.

## Features

- Multiple alarms — add, edit, delete, individual on/off toggle
- Per-alarm label
- Exact wake-up scheduling via `AlarmManager.setAlarmClock()` — fires on time even in Doze
- Snooze (fixed 9-minute interval) and Dismiss when the alarm rings
- Default system alarm ringtone + vibration
- Light / dark / system theme picker
- Survives reboots — alarms reschedule on `BOOT_COMPLETED`
- **No network. No analytics. Nothing leaves the device.** App data lives only in private SharedPreferences.

## Building

### Via the build server (remote)

```bash
~/bin/buildserver.sh build Alarmclock
```

Other commands:

```bash
~/bin/buildserver.sh submit https://github.com/Zaegan/Alarmclock
~/bin/buildserver.sh status <job-id>
~/bin/buildserver.sh wait   <job-id>
~/bin/buildserver.sh log    <job-id>
```

## Permissions

- `USE_EXACT_ALARM` — schedule exact wake-up alarms (Android 14+; auto-granted to clock apps)
- `SCHEDULE_EXACT_ALARM` — same role on Android 12 / 13 (user-grantable)
- `POST_NOTIFICATIONS` — show the firing notification (Android 13+)
- `WAKE_LOCK` — keep CPU running long enough to surface the firing activity
- `VIBRATE` — vibration alongside the ringtone
- `RECEIVE_BOOT_COMPLETED` — reschedule alarms after device reboot
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` — the firing service holds the ringtone in a foreground service for the duration of the alarm

## Privacy

See [docs/privacy.html](docs/privacy.html), served at
<https://zaegan.github.io/Alarmclock/privacy.html> once GitHub Pages is
enabled (Settings → Pages → source `main`, folder `/docs`).
