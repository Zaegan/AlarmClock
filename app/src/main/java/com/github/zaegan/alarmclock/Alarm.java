package com.github.zaegan.alarmclock;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Calendar;

public class Alarm {

    public final long id;
    public int hour;       // 0..23
    public int minute;     // 0..59
    public String label;
    public boolean enabled;

    public Alarm(long id, int hour, int minute, String label, boolean enabled) {
        this.id = id;
        this.hour = clampHour(hour);
        this.minute = clampMinute(minute);
        this.label = label == null ? "" : label;
        this.enabled = enabled;
    }

    public static Alarm createNew(int hour, int minute, String label) {
        return new Alarm(System.currentTimeMillis(), hour, minute, label, true);
    }

    /** Next absolute wall-clock millis at which this alarm should fire. */
    public long nextTriggerMillis() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= System.currentTimeMillis()) {
            c.add(Calendar.DAY_OF_MONTH, 1);
        }
        return c.getTimeInMillis();
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("hour", hour);
        o.put("minute", minute);
        o.put("label", label);
        o.put("enabled", enabled);
        return o;
    }

    public static Alarm fromJson(JSONObject o) throws JSONException {
        return new Alarm(
                o.getLong("id"),
                o.getInt("hour"),
                o.getInt("minute"),
                o.optString("label", ""),
                o.optBoolean("enabled", true)
        );
    }

    private static int clampHour(int h) {
        if (h < 0) return 0;
        if (h > 23) return 23;
        return h;
    }

    private static int clampMinute(int m) {
        if (m < 0) return 0;
        if (m > 59) return 59;
        return m;
    }
}
