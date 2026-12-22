package io.github.ricardodacp.kronabyunofficial;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * «Remind until read»: which notifications vibrate again while they stay on the phone, and when. Times are in ms of
 * the clock that goes on while the phone sleeps, and Android's alarm clock wakes the phone for the next one: a
 * Handler would only count the time the phone is awake. {@code T} is what the caller needs to remind again.
 */
final class UnreadReminders<T> {
    /** Notifications followed at once; one more drops the oldest. */
    static final int MAX = 8;
    private static final int REQUEST = 710;

    private static final class Followed<T> {
        final T what;
        final long every;
        int left;
        long due;

        Followed(T what, long every, int left, long due) {
            this.what = what;
            this.every = every;
            this.left = left;
            this.due = due;
        }
    }

    private final Map<String, Followed<T>> followed = new LinkedHashMap<>();

    /** Follows a notification from {@code now}: up to {@code times} reminders, one {@code every} ms. */
    void follow(String key, T what, long now, long every, int times) {
        followed.remove(key);
        if (followed.size() >= MAX) followed.remove(followed.keySet().iterator().next());
        followed.put(key, new Followed<>(what, every, times, now + every));
    }

    /** Whether the notification was being followed. */
    boolean stop(String key) {
        return followed.remove(key) != null;
    }

    /** When the next reminder is due, or -1 with none. */
    long nextDue() {
        long next = -1;
        for (Followed<T> one : followed.values()) if (next < 0 || one.due < next) next = one.due;
        return next;
    }

    /** A reminder to give now. */
    record Due<T>(String key, T what) { }

    /** The reminders due at {@code now}. Each counts as given; the last one stops following the notification. */
    List<Due<T>> take(long now) {
        List<Due<T>> due = new ArrayList<>();
        for (Map.Entry<String, Followed<T>> entry : List.copyOf(followed.entrySet())) {
            Followed<T> one = entry.getValue();
            if (one.due > now) continue;
            due.add(new Due<>(entry.getKey(), one.what));
            one.due = now + one.every;
            if (--one.left <= 0) followed.remove(entry.getKey());
        }
        return due;
    }

    /** Wakes the phone at {@code due} (elapsed real time), or not at all when it is negative. */
    static void setAlarm(Context context, long due) {
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        if (alarms == null) return;
        PendingIntent fire = PendingIntent.getBroadcast(context, REQUEST, new Intent(context, Receiver.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (due < 0) alarms.cancel(fire);
        else if (alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, due, fire);
        else alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, due, fire);
    }

    /** The service knows what is due. Without it there is no watch to vibrate. */
    public static final class Receiver extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            WatchService service = WatchService.active();
            if (service != null) service.remindUnread();
        }
    }
}
