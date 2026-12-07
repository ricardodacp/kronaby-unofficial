package pt.ricardo.pulsowatch;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Hours of silence kept by the app: while they last, only calls and messages from the chosen contacts reach the
 * watch. The watch's own «dnd» has no exceptions, so the filter runs here, before an alert is sent.
 */
final class QuietHours {
    static final String ON = "quiet_on";
    static final String START = "quiet_start";
    static final String END = "quiet_end";
    static final String FAVORITES = "quiet_favorites";
    static final String CONTACTS = "quiet_contacts";
    static final int DAY = 24 * 60;

    /** A person who still gets through: the name shown by Android and the phone numbers of the contact. */
    record Contact(String name, List<String> numbers) {
        Contact {
            name = name == null ? "" : name.trim();
            List<String> kept = new ArrayList<>();
            if (numbers != null) {
                for (String number : numbers) {
                    if (number != null && number.replaceAll("[^0-9]", "").length() >= 6 && !kept.contains(number.trim())) kept.add(number.trim());
                }
            }
            numbers = List.copyOf(kept);
            if (name.isEmpty() && numbers.isEmpty()) throw new IllegalArgumentException("Contact with no name and no number");
        }

        /** The sender or caller of a notification is this person, by name or by number. */
        boolean matches(String title) {
            if (!name.isEmpty() && AlertRules.samePerson(name, title)) return true;
            for (String number : numbers) if (AlertRules.samePerson(number, title)) return true;
            return false;
        }

        boolean sameAs(Contact other) {
            return AlertRules.fold(name).equals(AlertRules.fold(other.name));
        }

        @Override public String toString() {
            return "Quiet hours contact";
        }
    }

    /**
     * @param start  minute of the day the silence begins
     * @param end    minute of the day it ends; earlier than {@code start} when it goes past midnight
     * @param favorites the contacts starred in Android also get through
     */
    record Settings(boolean enabled, int start, int end, boolean favorites, List<Contact> contacts) {
        static final Settings OFF = new Settings(false, 22 * 60, 7 * 60, true, List.of());

        Settings {
            start = Math.floorMod(start, DAY);
            end = Math.floorMod(end, DAY);
            contacts = contacts == null ? List.of() : List.copyOf(contacts);
        }

        boolean active(int minuteOfDay) {
            return enabled && inside(start, end, minuteOfDay);
        }

        /** Whether a notification or call may reach the watch at this minute of the day. */
        boolean allows(PhoneNotifications.Packet packet, int minuteOfDay, List<String> starred) {
            if (!active(minuteOfDay)) return true;
            return exception(packet, starred);
        }

        /** A call or message from one of the chosen contacts. */
        boolean exception(PhoneNotifications.Packet packet, List<String> starred) {
            String title = packet.title();
            if (title.isBlank()) return false;
            for (Contact contact : contacts) if (contact.matches(title)) return true;
            if (favorites && starred != null) {
                for (String person : starred) if (AlertRules.samePerson(person, title)) return true;
            }
            return false;
        }

        boolean usesFavorites() {
            return enabled && favorites;
        }

        @Override public String toString() {
            return "Quiet hours";
        }
    }

    private QuietHours() { }

    /**
     * Inside [start, end): a span that ends before it starts goes past midnight. Equal times are no silence at all.
     */
    static boolean inside(int start, int end, int minuteOfDay) {
        int now = Math.floorMod(minuteOfDay, DAY);
        start = Math.floorMod(start, DAY);
        end = Math.floorMod(end, DAY);
        if (start == end) return false;
        if (start < end) return now >= start && now < end;
        return now >= start || now < end;
    }

    /** «22:00–07:00», with «(dia seguinte)» left out: the dash already reads across midnight. */
    static String span(int start, int end) {
        return clock(start) + "–" + clock(end);
    }

    static String clock(int minutes) {
        int value = Math.floorMod(minutes, DAY);
        return String.format(Locale.ROOT, "%02d:%02d", value / 60, value % 60);
    }

    /** «Nobody», «Favourites», «Favourites and 2 contacts», «Mum», «Mum and Dad», «Mum and 2 more». */
    static String exceptions(Settings settings) {
        List<String> names = new ArrayList<>();
        if (settings.favorites()) names.add(Text.get(R.string.quiet_favorites));
        for (Contact contact : settings.contacts()) names.add(contact.name().isEmpty() ? contact.numbers().get(0) : contact.name());
        if (names.isEmpty()) return Text.get(R.string.quiet_nobody);
        if (settings.favorites() && names.size() > 1) {
            int others = names.size() - 1;
            return others == 1 ? Text.get(R.string.quiet_favorites_and, names.get(1))
                    : Text.plural(R.plurals.quiet_favorites_and_contacts, others);
        }
        if (names.size() == 1) return names.get(0);
        if (names.size() == 2) return Text.get(R.string.quiet_two_names, names.get(0), names.get(1));
        return Text.plural(R.plurals.quiet_name_and_more, names.size() - 1, names.get(0));
    }

    /** Adds a contact, replacing one with the same name. */
    static List<Contact> add(List<Contact> contacts, Contact added) {
        List<Contact> result = new ArrayList<>();
        for (Contact contact : contacts) if (!contact.sameAs(added)) result.add(contact);
        result.add(added);
        return result;
    }

    // ------------------------------------------------------------------ storage

    static List<Contact> readContacts(String json) {
        List<Contact> contacts = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(json == null || json.isEmpty() ? "[]" : json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject row = array.optJSONObject(i);
                if (row == null) continue;
                List<String> numbers = new ArrayList<>();
                JSONArray list = row.optJSONArray("numbers");
                if (list != null) for (int j = 0; j < list.length(); j++) numbers.add(list.optString(j));
                try {
                    contacts.add(new Contact(row.optString("name"), numbers));
                } catch (IllegalArgumentException ignored) { }
            }
        } catch (JSONException ignored) { }
        return contacts;
    }

    static String writeContacts(List<Contact> contacts) {
        JSONArray array = new JSONArray();
        try {
            for (Contact contact : contacts) {
                array.put(new JSONObject().put("name", contact.name()).put("numbers", new JSONArray(contact.numbers())));
            }
        } catch (JSONException error) {
            throw new IllegalStateException(error);
        }
        return array.toString();
    }

    /** Reads the settings saved by the app; defaults match the screen's first view. */
    static Settings read(android.content.SharedPreferences preferences) {
        return new Settings(preferences.getBoolean(ON, false), preferences.getInt(START, Settings.OFF.start()),
                preferences.getInt(END, Settings.OFF.end()), preferences.getBoolean(FAVORITES, true),
                readContacts(preferences.getString(CONTACTS, "[]")));
    }

    static void write(android.content.SharedPreferences.Editor editor, Settings settings) {
        editor.putBoolean(ON, settings.enabled()).putInt(START, settings.start()).putInt(END, settings.end())
                .putBoolean(FAVORITES, settings.favorites()).putString(CONTACTS, writeContacts(settings.contacts()));
    }
}
