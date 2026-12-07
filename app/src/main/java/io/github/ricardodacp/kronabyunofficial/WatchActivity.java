package io.github.ricardodacp.kronabyunofficial;

import android.os.Handler;
import android.os.Looper;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

final class WatchActivity {
    private static final long SYNC_INTERVAL = 30 * 60_000L;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final WatchLink link;
    private final StepHistory history;
    private final Runnable changed;
    private final Runnable periodic = () -> sync(false);
    private String watch;
    private int generation;
    private boolean syncing;
    private boolean synced;
    private int status;
    private LocalTime syncedAt;

    WatchActivity(WatchLink link, StepHistory history, Runnable changed) {
        this.link = link;
        this.history = history;
        this.changed = changed;
    }

    void connected(String watch) {
        disconnected();
        this.watch = watch;
        if (canSync()) main.postDelayed(() -> sync(true), 5000);
    }

    void disconnected() {
        main.removeCallbacksAndMessages(null);
        generation++;
        watch = null;
        syncing = false;
        synced = false;
        status = 0;
        syncedAt = null;
    }

    boolean canSync() {
        return watch != null && link.ready() && link.supports("steps_day");
    }

    boolean syncing() { return syncing; }

    /** True when the last sync read today's steps, so the status is the time of that sync. */
    boolean synced() { return synced; }
    String status() {
        if (status == 0) return "";
        return status == R.string.steps_synced_at ? Text.get(status, Text.time(syncedAt)) : Text.get(status);
    }

    void event(Object payload) {
        if (watch == null) return;
        LocalDate today = LocalDate.now();
        Integer count = StepHistory.decode(payload, today);
        if (count != null && history.save(watch, today, count, true)) changed.run();
    }

    void sync(boolean includeHistory) {
        if (!canSync() || syncing) return;
        main.removeCallbacksAndMessages(null);
        syncing = true;
        synced = false;
        status = R.string.steps_reading;
        changed.run();
        ZoneId zone = ZoneId.systemDefault();
        read(++generation, zone, LocalDate.now(zone), 0,
                includeHistory ? StepHistory.WATCH_HISTORY_DAYS : 0, 0);
    }

    private void read(int request, ZoneId zone, LocalDate today, int offset, int lastOffset, int received) {
        LocalDate date = today.minusDays(offset);
        link.query("steps_day", offset, payload -> {
            if (request != generation || watch == null) return;
            if (!zone.equals(ZoneId.systemDefault()) || !today.equals(LocalDate.now(zone))) {
                finish(R.string.steps_date_changed);
                main.post(periodic);
                return;
            }
            Integer count = StepHistory.decode(payload, date);
            if (count != null) history.save(watch, date, count, offset == 0);
            else android.util.Log.i("ChronabyService", "Steps from " + offset + " days ago not accepted: " + payload);
            int total = received + (count == null ? 0 : 1);
            if (offset < lastOffset) {
                main.post(() -> {
                    if (request == generation) read(request, zone, today, offset + 1, lastOffset, total);
                });
            } else {
                synced = total > lastOffset;
                if (synced) syncedAt = LocalTime.now(zone);
                finish(total == 0 ? R.string.steps_none_valid
                        : synced ? R.string.steps_synced_at : R.string.steps_some_missing);
            }
        });
    }

    private void finish(int message) {
        syncing = false;
        status = message;
        main.removeCallbacks(periodic);
        main.postDelayed(periodic, SYNC_INTERVAL);
        changed.run();
    }
}
