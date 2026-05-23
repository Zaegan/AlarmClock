package com.github.zaegan.alarmclock;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * SharedPreferences-backed list of alarms.
 *
 * Stored as a single JSON array under one key. Small enough that we can
 * load/save the whole list every time — the list is bounded by user
 * patience (~tens, not thousands).
 */
public class AlarmStorage {

    private static final String PREFS_NAME = "alarmclock_alarms";
    private static final String KEY_LIST   = "alarm_list";

    private final SharedPreferences prefs;

    public AlarmStorage(Context ctx) {
        this.prefs = ctx.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public synchronized List<Alarm> load() {
        String raw = prefs.getString(KEY_LIST, "[]");
        List<Alarm> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                out.add(Alarm.fromJson(arr.getJSONObject(i)));
            }
        } catch (JSONException e) {
            // Corrupt or missing — start fresh rather than crash.
            return new ArrayList<>();
        }
        sortByTimeOfDay(out);
        return out;
    }

    public synchronized void save(List<Alarm> alarms) {
        JSONArray arr = new JSONArray();
        for (Alarm a : alarms) {
            try {
                arr.put(a.toJson());
            } catch (JSONException ignored) {
                // Single bad alarm shouldn't block saving the rest.
            }
        }
        prefs.edit().putString(KEY_LIST, arr.toString()).apply();
    }

    public synchronized void upsert(Alarm alarm) {
        List<Alarm> list = load();
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id == alarm.id) {
                list.set(i, alarm);
                replaced = true;
                break;
            }
        }
        if (!replaced) list.add(alarm);
        save(list);
    }

    public synchronized void delete(long id) {
        List<Alarm> list = load();
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).id == id) {
                list.remove(i);
            }
        }
        save(list);
    }

    public synchronized Alarm findById(long id) {
        for (Alarm a : load()) {
            if (a.id == id) return a;
        }
        return null;
    }

    private static void sortByTimeOfDay(List<Alarm> list) {
        Collections.sort(list, new Comparator<Alarm>() {
            @Override public int compare(Alarm a, Alarm b) {
                int ah = a.hour * 60 + a.minute;
                int bh = b.hour * 60 + b.minute;
                return Integer.compare(ah, bh);
            }
        });
    }
}
