package io.github.ricardodacp.kronabyunofficial;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Watch alerts for phone notifications and calls. Each alert is one hour on the dial with one vibration,
 * shared by a list of sources: apps, calls, or a person or word within them.
 */
final class AlertRules {
    /** Source key for incoming calls from any phone or calling app. */
    static final String CALLS = "chamadas";
    /** Source key for calls from contacts starred as favourites in Android. */
    // Saved identifiers: they stay as they were when rules were first saved.
    static final String FAVORITE_CALLS = "favoritos";
    static final int[] DURATIONS = {5, 8, 15, 30};

    private AlertRules() { }

    /**
     * What makes the watch react.
     *
     * @param source an app package, or {@link #CALLS}
     * @param person matched against the sender, conversation or caller; empty for anyone
     * @param text   matched against the title and text; empty for any
     */
    record Trigger(String source, String sourceName, String person, String text) {
        Trigger {
            source = source == null ? "" : source.trim();
            sourceName = sourceName == null || sourceName.isBlank() ? source : sourceName.trim();
            person = person == null ? "" : person.trim();
            text = text == null ? "" : text.trim();
            if (source.isEmpty()) throw new IllegalArgumentException(Text.get(R.string.rule_pick_source));
        }

        boolean calls() {
            return CALLS.equals(source) || FAVORITE_CALLS.equals(source);
        }

        boolean favorites() {
            return FAVORITE_CALLS.equals(source);
        }

        boolean matches(PhoneNotifications.Packet packet) {
            return matches(packet, List.of());
        }

        /** @param favorites names and numbers of the starred contacts */
        boolean matches(PhoneNotifications.Packet packet, List<String> favorites) {
            if (favorites() && (!packet.call() || favorites.stream().noneMatch(name -> samePerson(name, packet.title())))) return false;
            boolean sourceMatches = calls() ? packet.call() : source.equals(packet.packageName());
            if (!sourceMatches) return false;
            if (!person.isEmpty() && !samePerson(person, packet.title())) return false;
            return text.isEmpty() || contains(packet.title(), text) || contains(packet.text(), text);
        }

        /** Rules for one person beat rules for a word, which beat rules for the whole app. */
        int specificity() {
            return (person.isEmpty() && !favorites() ? 0 : 4) + (text.isEmpty() ? 0 : 2) + (calls() ? 1 : 0);
        }

        /** Same source and same filters, whatever the label. */
        boolean sameAs(Trigger other) {
            return source.equals(other.source) && fold(person).equals(fold(other.person)) && fold(text).equals(fold(other.text));
        }

        /** The app's name, or the localized name of calls (saved rules may keep an older language's label). */
        String sourceLabel() {
            if (CALLS.equals(source)) return Text.get(R.string.calls);
            if (FAVORITE_CALLS.equals(source)) return Text.get(R.string.calls_favorites);
            return sourceName;
        }

        String title() {
            if (!person.isEmpty()) return Text.get(R.string.rule_from_person, sourceLabel(), person);
            if (!text.isEmpty()) return Text.get(R.string.rule_with_text, sourceLabel(), text);
            return sourceLabel();
        }

        @Override public String toString() {
            return "Alert trigger";
        }
    }

    /**
     * @param position hour (1–12) both hands point to; 0 leaves the hands alone
     */
    record Alert(String id, List<Trigger> triggers, int position, String vibration, int seconds, boolean enabled) {
        Alert {
            id = id == null || id.isEmpty() ? UUID.randomUUID().toString() : id;
            triggers = triggers == null ? List.of() : List.copyOf(triggers);
            vibration = vibration == null ? "" : vibration.trim();
            if (position < 0 || position > 12) throw new IllegalArgumentException(Text.get(R.string.rule_position_range));
            if (!Vibration.valid(vibration)) throw new IllegalArgumentException(Text.get(R.string.vibration_invalid));
            if (seconds < 3 || seconds > 60) seconds = 8;
        }

        static Alert single(String source, String sourceName, String person, String text, int position, String vibration) {
            return new Alert(null, List.of(new Trigger(source, sourceName, person, text)), position, vibration, 8, true);
        }

        Alert withEnabled(boolean on) {
            return new Alert(id, triggers, position, vibration, seconds, on);
        }

        Alert withTriggers(List<Trigger> list) {
            return new Alert(id, list, position, vibration, seconds, enabled);
        }

        /** The most specific trigger of this alert for a notification, or null. */
        Trigger match(PhoneNotifications.Packet packet, List<String> favorites) {
            if (!enabled) return null;
            Trigger chosen = null;
            for (Trigger trigger : triggers) {
                if (trigger.matches(packet, favorites) && (chosen == null || trigger.specificity() > chosen.specificity())) chosen = trigger;
            }
            return chosen;
        }

        String name() {
            return position == 0 ? Text.get(R.string.alert_no_hands) : Text.get(R.string.alert_hour_short, position);
        }

        /** «in the 6 o'clock alert», «in the alert without hands». */
        String where() {
            if (position == 0) return Text.get(R.string.alert_where_no_hands);
            return Text.plural(R.plurals.alert_where, position);
        }

        /** «WhatsApp», or «WhatsApp and 2 more». */
        String sources() {
            if (triggers.isEmpty()) return "";
            String first = triggers.get(0).title();
            return triggers.size() == 1 ? first : Text.plural(R.plurals.quiet_name_and_more, triggers.size() - 1, first);
        }

        @Override public String toString() {
            return "Alert rule";
        }
    }

    /** The alert whose most specific matching trigger is the most specific; on a tie, the earlier alert. */
    static Alert best(List<Alert> alerts, PhoneNotifications.Packet packet) {
        return best(alerts, packet, List.of());
    }

    static Alert best(List<Alert> alerts, PhoneNotifications.Packet packet, List<String> favorites) {
        Alert chosen = null;
        int score = -1;
        for (Alert alert : alerts) {
            Trigger trigger = alert.match(packet, favorites);
            if (trigger != null && trigger.specificity() > score) {
                chosen = alert;
                score = trigger.specificity();
            }
        }
        return chosen;
    }

    /**
     * Saves one alert into the list: replaces it by id, and takes its triggers out of every other alert, so a
     * source lives in one hour only. Alerts left without triggers are dropped.
     */
    static List<Alert> put(List<Alert> alerts, Alert changed) {
        List<Alert> result = new ArrayList<>();
        boolean placed = false;
        for (Alert alert : alerts) {
            if (alert.id().equals(changed.id())) {
                result.add(changed);
                placed = true;
                continue;
            }
            List<Trigger> kept = new ArrayList<>();
            for (Trigger trigger : alert.triggers()) {
                if (changed.triggers().stream().noneMatch(trigger::sameAs)) kept.add(trigger);
            }
            if (!kept.isEmpty()) result.add(alert.withTriggers(kept));
        }
        if (!placed && !changed.triggers().isEmpty()) result.add(changed);
        result.removeIf(alert -> alert.triggers().isEmpty());
        return result;
    }

    /** The alert, other than {@code except}, that already holds this trigger, or null. */
    static Alert owner(List<Alert> alerts, Trigger trigger, String except) {
        for (Alert alert : alerts) {
            if (alert.id().equals(except)) continue;
            for (Trigger existing : alert.triggers()) if (existing.sameAs(trigger)) return alert;
        }
        return null;
    }

    static boolean usesFavorites(List<Alert> alerts) {
        return alerts.stream().anyMatch(alert -> alert.enabled() && alert.triggers().stream().anyMatch(Trigger::favorites));
    }

    /** «at 6 o'clock»; a plural, because Portuguese says «à 1 h» but «às 6 h». */
    static String at(int position) {
        return Text.plural(R.plurals.alert_at, position);
    }

    /** {@link #at} with a capital, to start a sentence or a label. */
    static String At(int position) {
        String text = at(position);
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    /** Minute mark (0–59) for an hour position; 12 o'clock is 0. */
    static int mark(int position) {
        return (position % 12) * 5;
    }

    /** Fewer digits than this in a title are a count or a date («Family (2 messages)»), not a phone number. */
    private static final int MIN_NUMBER_DIGITS = 6;

    /**
     * Whether a notification's title names this person: by phone number, whatever the prefix, or by the whole name
     * somewhere in the title. «Ana» is in «Ana (2 messages)» but not in «Mariana».
     */
    static boolean samePerson(String wanted, String title) {
        if (title == null || title.isBlank()) return false;
        String digitsWanted = wanted.replaceAll("[^0-9]", "");
        String digitsTitle = title.replaceAll("[^0-9]", "");
        if (digitsWanted.length() >= MIN_NUMBER_DIGITS && digitsTitle.length() >= MIN_NUMBER_DIGITS
                && (digitsTitle.endsWith(lastDigits(digitsWanted)) || digitsWanted.endsWith(lastDigits(digitsTitle)))) {
            return true;
        }
        return containsName(fold(title), fold(wanted));
    }

    private static boolean containsName(String title, String name) {
        if (name.isEmpty()) return false;
        for (int at = title.indexOf(name); at >= 0; at = title.indexOf(name, at + 1)) {
            int end = at + name.length();
            if ((at == 0 || !sameWord(title.codePointBefore(at), title.codePointAt(at)))
                    && (end == title.length() || !sameWord(title.codePointBefore(end), title.codePointAt(end)))) return true;
        }
        return false;
    }

    private static boolean sameWord(int before, int after) {
        return Character.isLetterOrDigit(before) && Character.isLetterOrDigit(after)
                && !unspaced(before) && !unspaced(after);
    }

    /** Scripts that write names next to other words with no space, such as «田中さん»: any place there may end a name. */
    private static boolean unspaced(int letter) {
        return switch (Character.UnicodeScript.of(letter)) {
            case HAN, HIRAGANA, KATAKANA, HANGUL, THAI, LAO, KHMER, MYANMAR -> true;
            default -> false;
        };
    }

    private static String lastDigits(String digits) {
        return digits.length() > 9 ? digits.substring(digits.length() - 9) : digits;
    }

    static boolean contains(String haystack, String needle) {
        if (haystack == null) return false;
        return fold(haystack).contains(fold(needle));
    }

    /** Lower case without accents, so «Mãe» matches «mae». */
    static String fold(String value) {
        String decomposed = Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).trim();
    }

    // ------------------------------------------------------------------ storage

    static List<Alert> read(String json) {
        List<Alert> alerts = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(json == null || json.isEmpty() ? "[]" : json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject row = array.optJSONObject(i);
                if (row == null) continue;
                try {
                    List<Trigger> triggers = new ArrayList<>();
                    JSONArray list = row.optJSONArray("triggers");
                    if (list != null) {
                        for (int j = 0; j < list.length(); j++) {
                            JSONObject item = list.optJSONObject(j);
                            if (item == null) continue;
                            try {
                                triggers.add(new Trigger(item.optString("source"), item.optString("name"), item.optString("person"), item.optString("text")));
                            } catch (IllegalArgumentException ignored) { }
                        }
                    } else {
                        // One source per alert, as saved by version 0.4.
                        triggers.add(new Trigger(row.optString("source"), row.optString("name"), row.optString("person"), row.optString("text")));
                    }
                    if (triggers.isEmpty()) continue;
                    alerts.add(new Alert(row.optString("id"), triggers, row.optInt("position", 0),
                            row.optString("vibration"), row.optInt("seconds", 8), row.optBoolean("enabled", true)));
                } catch (IllegalArgumentException ignored) { }
            }
        } catch (JSONException ignored) { }
        return alerts;
    }

    static String write(List<Alert> alerts) {
        JSONArray array = new JSONArray();
        try {
            for (Alert alert : alerts) {
                JSONArray triggers = new JSONArray();
                for (Trigger trigger : alert.triggers()) {
                    triggers.put(new JSONObject().put("source", trigger.source()).put("name", trigger.sourceName())
                            .put("person", trigger.person()).put("text", trigger.text()));
                }
                array.put(new JSONObject().put("id", alert.id()).put("triggers", triggers).put("position", alert.position())
                        .put("vibration", alert.vibration()).put("seconds", alert.seconds()).put("enabled", alert.enabled()));
            }
        } catch (JSONException error) {
            throw new IllegalStateException(error);
        }
        return array.toString();
    }

    /** Older rules (app, text, pulses or pattern) become alerts that leave the hands alone. */
    static List<Alert> migrate(String oldJson) {
        List<Alert> alerts = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(oldJson == null || oldJson.isEmpty() ? "[]" : oldJson);
            for (int i = 0; i < array.length(); i++) {
                JSONObject row = array.optJSONObject(i);
                if (row == null) continue;
                String vibration = row.optString("vibration");
                if (vibration.isEmpty()) vibration = Integer.toString(Math.max(1, Math.min(9, row.optInt("pulses", 1))));
                try {
                    alerts.add(Alert.single(row.optString("package"), row.optString("package"), "", row.optString("text"), 0, vibration));
                } catch (IllegalArgumentException ignored) { }
            }
        } catch (JSONException ignored) { }
        return alerts;
    }
}
