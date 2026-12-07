package io.github.ricardodacp.kronabyunofficial;

import android.app.Notification;
import android.os.Bundle;
import android.os.Process;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.LruCache;

import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class PhoneNotifications extends NotificationListenerService {
    private static volatile Registration registration;
    /** Receives every score notification from the padel scorer, whatever the alert rules say. */
    private static volatile Consumer<Packet> padel;
    private static volatile PhoneNotifications instance;
    /** Told when the phone's ringing alarm goes away: stopped or snoozed on the phone. */
    private static volatile Runnable alarmEnded;
    /** Told the key of each notification that goes away, e.g. read or dismissed. */
    private static volatile Consumer<String> removed;

    static void setAlarmEndedListener(Runnable listener) { alarmEnded = listener; }
    static void setRemovedListener(Consumer<String> listener) { removed = listener; }

    /** The listener is bound: the app has notification access and Android started it. */
    static boolean connected() { return instance != null; }

    /** The clock app's ringing alarm notification, or null. */
    static StatusBarNotification ringingAlarm() {
        PhoneNotifications service = instance;
        if (service == null) return null;
        try {
            StatusBarNotification[] active = service.getActiveNotifications();
            if (active == null) return null;
            for (StatusBarNotification posted : active) {
                if (posted != null && Process.myUserHandle().equals(posted.getUser()) && PhoneAlarm.isRinging(posted.getNotification())) return posted;
            }
        } catch (RuntimeException unbound) {
            return null;
        }
        return null;
    }

    /** Whether the notification with this key is still on the phone; true when it cannot be told. */
    static boolean stillShown(String key) {
        PhoneNotifications service = instance;
        if (service == null || key == null) return true;
        try {
            StatusBarNotification[] active = service.getActiveNotifications(new String[]{key});
            return active != null && active.length > 0;
        } catch (RuntimeException unbound) {
            return true;
        }
    }

    /**
     * Whether the call notification {@code key} still rings. Answering turns it into an ongoing-call notification;
     * declining or missing the call removes it. Unknown (no notification access) counts as not ringing.
     */
    static boolean callRinging(String key) {
        PhoneNotifications service = instance;
        if (service == null || key == null) return false;
        try {
            StatusBarNotification[] active = service.getActiveNotifications(new String[]{key});
            return active != null && active.length > 0 && active[0] != null && active[0].getNotification() != null
                    && ringing(active[0].getNotification());
        } catch (RuntimeException unbound) {
            return false;
        }
    }

    @Override public void onListenerConnected() {
        instance = this;
    }

    public static void setPadelListener(Consumer<Packet> listener) {
        padel = listener;
    }

    private final LruCache<String, Seen> seen = new LruCache<>(128);
    private Object lastToken;

    public static void setListener(Consumer<Packet> listener) {
        setListener(packageName -> true, listener);
    }

    public static void setListener(Predicate<String> packageFilter, Consumer<Packet> listener) {
        registration = listener == null ? null
                : new Registration(new Object(), Objects.requireNonNull(packageFilter), listener);
    }

    @Override public void onNotificationPosted(StatusBarNotification posted) {
        Consumer<Packet> scorer = padel;
        if (scorer != null && posted != null && PadelLink.PACKAGE.equals(posted.getPackageName())
                && posted.getNotification() != null && Process.myUserHandle().equals(posted.getUser())) {
            Bundle extras = posted.getNotification().extras;
            scorer.accept(new Packet(PadelLink.PACKAGE, notificationText(extras, Notification.EXTRA_TITLE, Notification.EXTRA_TITLE),
                    notificationText(extras, Notification.EXTRA_TEXT, Notification.EXTRA_BIG_TEXT)));
        }
        Registration active = registration;
        Object token = active == null ? null : active.token;
        if (token != lastToken) {
            seen.evictAll();
            lastToken = token;
        }
        if (active == null || posted == null || !Process.myUserHandle().equals(posted.getUser())) return;

        String packageName = posted.getPackageName();
        Notification notification = posted.getNotification();
        if (packageName == null || notification == null || packageName.equals(getPackageName())) return;
        boolean call = ringing(notification);
        if (!active.packages.test(packageName) && !(call && (active.packages.test(AlertRules.CALLS)
                || active.packages.test(AlertRules.FAVORITE_CALLS)))) return;

        int flags = notification.flags;
        if ((flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        // Ongoing notifications are skipped, except a call that is ringing.
        if ((flags & Notification.FLAG_ONGOING_EVENT) != 0 && !call) return;

        String key = posted.getKey();
        Seen last = key == null ? null : seen.get(key);
        long postedAt = posted.getPostTime();
        if (last != null && (call || last.postedAt > postedAt || (flags & Notification.FLAG_ONLY_ALERT_ONCE) != 0)) return;

        Bundle extras = notification.extras;
        String title = notificationText(extras, Notification.EXTRA_TITLE, Notification.EXTRA_CONVERSATION_TITLE);
        String text = notificationText(extras, Notification.EXTRA_BIG_TEXT, Notification.EXTRA_TEXT);
        int fingerprint = Objects.hash(title, text);
        if (last != null && last.fingerprint == fingerprint) return;
        if (key != null) seen.put(key, new Seen(postedAt, fingerprint));

        if (active == registration) active.listener.accept(new Packet(packageName, title, text, call, key));
    }

    @Override public void onNotificationRemoved(StatusBarNotification gone) {
        if (gone == null) return;
        if (gone.getKey() != null) {
            seen.remove(gone.getKey());
            Consumer<String> listener = removed;
            if (listener != null) listener.accept(gone.getKey());
        }
        Runnable alarm = alarmEnded;
        if (alarm != null && Process.myUserHandle().equals(gone.getUser()) && PhoneAlarm.isRinging(gone.getNotification())) alarm.run();
    }

    @Override public void onListenerDisconnected() {
        seen.evictAll();
        if (instance == this) instance = null;
    }

    @Override public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    /** An incoming call that is still ringing: call style "incoming", or a call with a full-screen intent. */
    private static boolean ringing(Notification notification) {
        if (!Notification.CATEGORY_CALL.equals(notification.category)) return false;
        Bundle extras = notification.extras;
        int type = extras == null ? 0 : extras.getInt(Notification.EXTRA_CALL_TYPE, 0);
        if (type != 0) return type == Notification.CallStyle.CALL_TYPE_INCOMING;
        return notification.fullScreenIntent != null;
    }

    private static String notificationText(Bundle extras, String primary, String secondary) {
        if (extras == null) return "";
        CharSequence value = extras.getCharSequence(primary);
        if (value == null || value.length() == 0) value = extras.getCharSequence(secondary);
        return value == null ? "" : value.toString();
    }

    private record Registration(Object token, Predicate<String> packages, Consumer<Packet> listener) { }

    private record Seen(long postedAt, int fingerprint) { }

    /** {@code key}: the notification's key on the phone, to follow it until it is read; may be null. */
    public record Packet(String packageName, String title, String text, boolean call, String key) {
        public Packet {
            title = title == null ? "" : title;
            text = text == null ? "" : text;
        }

        public Packet(String packageName, String title, String text, boolean call) {
            this(packageName, title, text, call, null);
        }

        public Packet(String packageName, String title, String text) {
            this(packageName, title, text, false, null);
        }

        @Override public String toString() {
            return "Notification packet";
        }
    }

    /** {@code vibration} is an optional {@link Vibration} spec that replaces the pulse count. */
    public record Rule(String packageName, String textPattern, int pulses, String vibration) {
        public Rule {
            packageName = packageName == null ? "" : packageName.trim();
            textPattern = textPattern == null ? "" : textPattern.trim();
            vibration = vibration == null ? "" : vibration.trim();
            if (packageName.isEmpty() || pulses < 1 || pulses > 9) {
                throw new IllegalArgumentException("Expected an app package and one to nine pulses");
            }
            if (!vibration.isEmpty() && !Vibration.valid(vibration)) {
                throw new IllegalArgumentException("Invalid vibration pattern");
            }
        }

        public Rule(String packageName, String textPattern, int pulses) {
            this(packageName, textPattern, pulses, "");
        }

        /** The spec to send: the pattern when set, otherwise the pulse count. */
        public String vibrationSpec() {
            return vibration.isEmpty() ? Integer.toString(pulses) : vibration;
        }

        public boolean matches(Packet packet) {
            if (!packageName.equals(packet.packageName())) return false;
            if (textPattern.isEmpty()) return true;
            String pattern = textPattern.toLowerCase(Locale.ROOT);
            return packet.title().toLowerCase(Locale.ROOT).contains(pattern)
                    || packet.text().toLowerCase(Locale.ROOT).contains(pattern);
        }

        @Override public String toString() {
            return "Notification rule";
        }
    }
}
