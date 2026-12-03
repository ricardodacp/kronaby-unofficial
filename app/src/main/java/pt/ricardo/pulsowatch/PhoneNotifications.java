package pt.ricardo.pulsowatch;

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

        if (active == registration) active.listener.accept(new Packet(packageName, title, text, call));
    }

    @Override public void onNotificationRemoved(StatusBarNotification removed) {
        if (removed != null && removed.getKey() != null) seen.remove(removed.getKey());
    }

    @Override public void onListenerDisconnected() {
        seen.evictAll();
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

    public record Packet(String packageName, String title, String text, boolean call) {
        public Packet {
            title = title == null ? "" : title;
            text = text == null ? "" : text;
        }

        public Packet(String packageName, String title, String text) {
            this(packageName, title, text, false);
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
