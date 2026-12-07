package io.github.ricardodacp.kronabyunofficial;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.service.notification.StatusBarNotification;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The phone's alarm clock seen from the watch: its next alarm copied into the watch's list, and the ringing alarm
 * stopped or snoozed through the clock app's own notification buttons, so the clock app does the work.
 */
final class PhoneAlarm {
    /** The watch rings its copy on the weekday and time; further away than a week it could not tell. */
    private static final Duration MIRROR_AHEAD = Duration.ofDays(6).plusHours(23);
    private static final String[] SNOOZE_WORDS = {"snooze", "adiar", "suspend", "soneca", "repetir", "mais tarde", "later"};
    private static final String[] STOP_WORDS = {"stop", "dismiss", "parar", "ignorar", "desligar", "dispensar", "terminar", "off"};

    private PhoneAlarm() { }

    /** The next alarm of the phone's clock app as [hour, minute, weekday bit], or null when none is due this week. */
    static int[] next(Context context) {
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        AlarmManager.AlarmClockInfo info = alarms == null ? null : alarms.getNextAlarmClock();
        return info == null ? null : mirror(info.getTriggerTime(), Instant.now(), ZoneId.systemDefault());
    }

    static int[] mirror(long triggerMillis, Instant now, ZoneId zone) {
        Instant trigger = Instant.ofEpochMilli(triggerMillis);
        if (trigger.isBefore(now) || trigger.isAfter(now.plus(MIRROR_AHEAD))) return null;
        ZonedDateTime local = trigger.atZone(zone);
        return new int[]{local.getHour(), local.getMinute(), WatchSettings.dayBit(local.getDayOfWeek().getValue() - 1)};
    }

    /** The watch's list: the app's alarms that are on, plus the phone's next one; with a copy, seven of the app's at most. */
    static List<Integer> payload(List<WatchSettings.Alarm> own, int[] mirror) {
        List<WatchSettings.Alarm> enabled = new ArrayList<>();
        for (WatchSettings.Alarm alarm : own) if (alarm.enabled()) enabled.add(alarm);
        int room = WatchSettings.MAX_ALARMS - (mirror == null ? 0 : 1);
        if (enabled.size() > room) enabled = enabled.subList(0, room);
        List<WatchSettings.Alarm> all = new ArrayList<>(enabled);
        if (mirror != null) all.add(new WatchSettings.Alarm(mirror[0], mirror[1], mirror[2], true));
        return WatchSettings.alarmsPayload(all);
    }

    static String describe(int[] mirror) {
        if (mirror == null) return Text.get(R.string.phone_alarm_none_week);
        int day = Integer.numberOfTrailingZeros(mirror[2]) - 1;
        return Text.get(R.string.labeled_detail, WatchSettings.dayName(Math.max(0, Math.min(6, day))),
                Text.time(mirror[0] * 60 + mirror[1]));
    }

    /** Stops the phone's ringing alarm with its own Stop button. */
    static String dismiss() {
        return press(false);
    }

    /** Snoozes the phone's ringing alarm with its own Snooze button. */
    static String snooze() {
        return press(true);
    }

    private static String press(boolean snooze) {
        StatusBarNotification ringing = PhoneNotifications.ringingAlarm();
        if (ringing == null) {
            return PhoneNotifications.connected() ? Text.get(R.string.phone_alarm_none_ringing)
                    : Text.get(R.string.phone_alarm_need_access);
        }
        Notification.Action action = button(ringing.getNotification().actions, snooze);
        if (action == null || action.actionIntent == null) return Text.get(R.string.phone_alarm_no_button);
        try {
            action.actionIntent.send();
        } catch (PendingIntent.CanceledException gone) {
            return Text.get(R.string.phone_alarm_already_stopped);
        }
        return Text.get(snooze ? R.string.phone_alarm_snoozed : R.string.phone_alarm_stopped);
    }

    /** The button whose title says snooze or stop; otherwise the first for snooze and the last for stop. */
    static Notification.Action button(Notification.Action[] actions, boolean snooze) {
        if (actions == null || actions.length == 0) return null;
        for (Notification.Action action : actions) {
            String title = action.title == null ? "" : action.title.toString().toLowerCase(Locale.ROOT);
            for (String word : snooze ? SNOOZE_WORDS : STOP_WORDS) if (title.contains(word)) return action;
        }
        if (actions.length == 1) return snooze ? null : actions[0];
        return snooze ? actions[0] : actions[actions.length - 1];
    }

    /** A ringing alarm: the clock app's full-screen, ongoing alarm notification, not the «upcoming alarm» one. */
    static boolean isRinging(Notification notification) {
        return notification != null && Notification.CATEGORY_ALARM.equals(notification.category)
                && notification.fullScreenIntent != null && (notification.flags & Notification.FLAG_ONGOING_EVENT) != 0;
    }
}
