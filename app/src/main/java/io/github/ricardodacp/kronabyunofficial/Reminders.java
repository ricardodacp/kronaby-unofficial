package io.github.ricardodacp.kronabyunofficial;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Reminders on the watch, timed by Android's alarm clock so they come on time while the phone sleeps: drink water and
 * move (pulses every so many minutes inside part of the day) and an hourly chime. Each fires, then sets the next.
 */
final class Reminders {
    enum Kind {
        WATER("reminder_water", 60, "2"), MOVE("reminder_move", 60, "longa"), CHIME("chime", 60, "1");

        final String key;
        final int defaultEvery;
        /** The {@link Vibration} spec each one plays. */
        final String vibration;

        Kind(String key, int defaultEvery, String vibration) {
            this.key = key;
            this.defaultEvery = defaultEvery;
            this.vibration = vibration;
        }
    }

    static final int DEFAULT_FROM = 9 * 60;
    static final int DEFAULT_TO = 21 * 60;
    static final int CHIME_FROM = 8 * 60;
    static final int CHIME_TO = 22 * 60;
    /** A reminder that comes later than this (the phone slept through it) is left out. */
    static final long LATE_MS = 5 * 60_000L;
    private static final String EXTRA_KIND = "kind";
    private static final String EXTRA_AT = "at";

    private Reminders() { }

    static boolean on(SharedPreferences prefs, Kind kind) {
        return prefs.getBoolean(kind.key + "_on", false);
    }

    static int every(SharedPreferences prefs, Kind kind) {
        return kind == Kind.CHIME ? 60 : Math.max(15, Math.min(240, prefs.getInt(kind.key + "_every", kind.defaultEvery)));
    }

    static int from(SharedPreferences prefs, Kind kind) {
        return prefs.getInt(kind == Kind.CHIME ? "chime_from" : "reminder_from", kind == Kind.CHIME ? CHIME_FROM : DEFAULT_FROM);
    }

    static int to(SharedPreferences prefs, Kind kind) {
        return prefs.getInt(kind == Kind.CHIME ? "chime_to" : "reminder_to", kind == Kind.CHIME ? CHIME_TO : DEFAULT_TO);
    }

    /** Sets or clears the next alarm of every reminder from the saved settings. */
    static void schedule(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PulsoDatabase.SETTINGS_FILE, Context.MODE_PRIVATE);
        for (Kind kind : Kind.values()) schedule(context, prefs, kind);
    }

    static void schedule(Context context, SharedPreferences prefs, Kind kind) {
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        if (alarms == null) return;
        PendingIntent cancel = intent(context, kind, 0, PendingIntent.FLAG_NO_CREATE);
        if (cancel != null) alarms.cancel(cancel);
        if (!on(prefs, kind)) return;
        ZonedDateTime now = ZonedDateTime.now();
        // The chime rings on the first hour too; the others come one interval after the start.
        int start = kind == Kind.CHIME ? from(prefs, kind) / 60 * 60 - 60 : from(prefs, kind);
        LocalDateTime next = next(now.toLocalDateTime(), start, to(prefs, kind), every(prefs, kind));
        long at = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        PendingIntent fire = intent(context, kind, at, PendingIntent.FLAG_UPDATE_CURRENT);
        if (alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire);
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire);
    }

    private static PendingIntent intent(Context context, Kind kind, long at, int flags) {
        Intent intent = new Intent(context, Receiver.class).putExtra(EXTRA_KIND, kind.name()).putExtra(EXTRA_AT, at);
        return PendingIntent.getBroadcast(context, 700 + kind.ordinal(), intent, flags | PendingIntent.FLAG_IMMUTABLE);
    }

    /**
     * The first time after {@code now} on the grid start + k·every (k ≥ 1) that is not past the end; the next day's
     * first when today has none left. For the chime, start is rounded to the hour and every is 60.
     */
    static LocalDateTime next(LocalDateTime now, int fromMinute, int toMinute, int every) {
        for (int day = 0; day < 3; day++) {
            LocalDate date = now.toLocalDate().plusDays(day);
            for (int minute = fromMinute + every; minute <= toMinute && minute < 24 * 60; minute += every) {
                LocalDateTime at = date.atTime(LocalTime.of(minute / 60, minute % 60));
                if (at.isAfter(now)) return at;
            }
        }
        return now.plusDays(1);
    }

    /** Fires one reminder: the service decides whether it may vibrate now, then the next is set. */
    public static final class Receiver extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            Kind kind;
            try {
                kind = Kind.valueOf(String.valueOf(intent.getStringExtra(EXTRA_KIND)));
            } catch (IllegalArgumentException unknown) {
                return;
            }
            long at = intent.getLongExtra(EXTRA_AT, 0);
            WatchService service = WatchService.active();
            if (service != null && System.currentTimeMillis() - at <= LATE_MS) service.reminder(kind);
            schedule(context, context.getSharedPreferences(PulsoDatabase.SETTINGS_FILE, Context.MODE_PRIVATE), kind);
        }
    }
}
