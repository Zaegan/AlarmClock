package com.github.zaegan.alarmclock;

import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class AlarmAdapter extends RecyclerView.Adapter<AlarmAdapter.VH> {

    public interface Listener {
        void onAlarmClicked(Alarm alarm);
        void onAlarmToggled(Alarm alarm, boolean enabled);
        void onAlarmLongPressed(Alarm alarm);
    }

    private final Listener listener;
    private List<Alarm> alarms;

    public AlarmAdapter(List<Alarm> initial, Listener listener) {
        this.alarms = new ArrayList<>(initial);
        this.listener = listener;
        setHasStableIds(true);
    }

    public void setAlarms(List<Alarm> next) {
        alarms = new ArrayList<>(next);
        notifyDataSetChanged();
    }

    @Override
    public long getItemId(int position) {
        return alarms.get(position).id;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_alarm, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Alarm a = alarms.get(position);

        h.tvTime.setText(formatTime(h.itemView.getContext(), a.hour, a.minute));
        if (a.label == null || a.label.isEmpty()) {
            h.tvLabel.setVisibility(View.GONE);
        } else {
            h.tvLabel.setVisibility(View.VISIBLE);
            h.tvLabel.setText(a.label);
        }

        // Set switch state without triggering the change listener.
        h.swEnabled.setOnCheckedChangeListener(null);
        h.swEnabled.setChecked(a.enabled);
        h.swEnabled.setOnCheckedChangeListener((btn, isChecked) ->
                listener.onAlarmToggled(a, isChecked));

        h.itemView.setOnClickListener(v -> listener.onAlarmClicked(a));
        h.itemView.setOnLongClickListener(v -> {
            listener.onAlarmLongPressed(a);
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return alarms.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView       tvTime;
        final TextView       tvLabel;
        final MaterialSwitch swEnabled;
        VH(@NonNull View v) {
            super(v);
            tvTime    = v.findViewById(R.id.tvTime);
            tvLabel   = v.findViewById(R.id.tvLabel);
            swEnabled = v.findViewById(R.id.swEnabled);
        }
    }

    private static String formatTime(android.content.Context ctx, int h, int m) {
        if (DateFormat.is24HourFormat(ctx)) {
            return String.format(Locale.getDefault(), "%02d:%02d", h, m);
        }
        int hour12 = h == 0 ? 12 : (h > 12 ? h - 12 : h);
        String ampm = h < 12 ? "AM" : "PM";
        return String.format(Locale.getDefault(), "%d:%02d %s", hour12, m, ampm);
    }
}
