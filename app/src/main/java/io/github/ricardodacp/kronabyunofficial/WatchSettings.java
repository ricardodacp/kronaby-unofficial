package io.github.ricardodacp.kronabyunofficial;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Watch-owned settings of the official app: weekly alarms, Get moving and the content of each dial. */
final class WatchSettings {
    static final int MAX_ALARMS = 8;
    static final int ALL_DAYS = 0xfe;
    static final int WORKDAYS = 0x3e;
    static final int WEEKEND = 0xc0;
    private static final int[] DAY_NAMES = {R.string.day_mon, R.string.day_tue, R.string.day_wed, R.string.day_thu,
            R.string.day_fri, R.string.day_sat, R.string.day_sun};

    /** Short weekday name, Monday = 0 … Sunday = 6. */
    static String dayName(int day) { return Text.get(DAY_NAMES[day]); }

    static final int MODE_DATE = 0;
    static final int MODE_WORLD = 1;
    static final int MODE_STEPS = 4;
    static final int MODE_TIME = 5;
    static final int MODE_WEEKDAY = 28;

    private static final int SCALE_12 = 1;
    private static final int SCALE_24 = 1 << 1;
    private static final int SCALE_100 = 1 << 3;
    private static final int SCALE_31 = 1 << 4;
    private static final int SCALE_WEEKDAYS = 1 << 5;

    private WatchSettings() { }

    // ---------------------------------------------------------------- alarms

    /** Days: bit 1 = Monday … bit 7 = Sunday, as the watch expects. */
    record Alarm(int hour, int minute, int days, boolean enabled) {
        Alarm {
            if (hour < 0 || hour > 23 || minute < 0 || minute > 59 || days == 0 || (days & ~ALL_DAYS) != 0) {
                throw new IllegalArgumentException("Invalid alarm");
            }
        }

        String time() {
            return Text.time(hour * 60 + minute);
        }

        String daysText() {
            if (days == ALL_DAYS) return Text.get(R.string.days_all);
            if (days == WORKDAYS) return Text.get(R.string.days_workdays);
            if (days == WEEKEND) return Text.get(R.string.days_weekend);
            StringBuilder text = new StringBuilder();
            for (int day = 0; day < 7; day++) {
                if ((days & dayBit(day)) == 0) continue;
                if (text.length() > 0) text.append(", ");
                text.append(dayName(day));
            }
            return text.toString();
        }
    }

    /** Monday = 0 … Sunday = 6. */
    static int dayBit(int day) {
        return 1 << (day + 1);
    }

    /** Flat [hour, minute, days, …] of the enabled alarms; an empty list clears the watch. */
    static List<Integer> alarmsPayload(List<Alarm> alarms) {
        List<Integer> payload = new ArrayList<>();
        int count = 0;
        for (Alarm alarm : alarms) {
            if (!alarm.enabled()) continue;
            if (++count > MAX_ALARMS) throw new IllegalArgumentException(Text.plural(R.plurals.alarms_max, MAX_ALARMS));
            payload.add(alarm.hour());
            payload.add(alarm.minute());
            payload.add(alarm.days());
        }
        return payload;
    }

    static List<Alarm> readAlarms(String json) {
        List<Alarm> alarms = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(json == null || json.isEmpty() ? "[]" : json);
            for (int i = 0; i < array.length() && alarms.size() < MAX_ALARMS; i++) {
                JSONObject row = array.optJSONObject(i);
                if (row == null) continue;
                try {
                    alarms.add(new Alarm(row.optInt("hour", -1), row.optInt("minute", -1), row.optInt("days"), row.optBoolean("enabled", true)));
                } catch (IllegalArgumentException ignored) { }
            }
        } catch (JSONException ignored) { }
        return alarms;
    }

    static String writeAlarms(List<Alarm> alarms) {
        JSONArray array = new JSONArray();
        try {
            for (Alarm alarm : alarms) {
                array.put(new JSONObject().put("hour", alarm.hour()).put("minute", alarm.minute())
                        .put("days", alarm.days()).put("enabled", alarm.enabled()));
            }
        } catch (JSONException error) {
            throw new IllegalStateException(error);
        }
        return array.toString();
    }

    /**
     * Get moving: [minutes still, detection window, start hour, end hour], a reminder after 60 min still, checked in
     * a 10 min window, between two hours of the day (0–23). Off = zeros.
     */
    static List<Integer> stillnessPayload(boolean enabled, int startHour, int endHour) {
        if (!enabled) return List.of(0, 0, 0, 0);
        if (startHour < 0 || startHour > 23 || endHour < 1 || endHour > 23 || startHour >= endHour) return null;
        return List.of(60, 10, startHour, endHour);
    }

    // ---------------------------------------------------------------- dials

    /** One dial: number of hands and the printed scales (cap field 21). Face 0 is the main dial. */
    record Face(int hands, int scales) {
        boolean weekdays() { return (scales & SCALE_WEEKDAYS) != 0; }

        boolean percent() { return (scales & SCALE_100) != 0; }
    }

    /** The dials the watch last reported, kept so they can be named while it is away: [[hands, scales], …]. */
    static String facesJson(List<Face> faces) {
        JSONArray array = new JSONArray();
        for (Face face : faces) array.put(new JSONArray().put(face.hands()).put(face.scales()));
        return array.toString();
    }

    static List<Face> readFaces(String json) {
        List<Face> faces = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(json == null ? "[]" : json);
            for (int i = 0; i < array.length(); i++) {
                JSONArray face = array.getJSONArray(i);
                faces.add(new Face(face.getInt(0), face.getInt(1)));
            }
        } catch (JSONException malformed) {
            return List.of();
        }
        return List.copyOf(faces);
    }

    static List<Face> faces(Object capabilities) {
        if (!(capabilities instanceof Map<?, ?> fields)) return List.of();
        Object modern = field(fields, 21);
        Object reported = modern == null ? field(fields, 1) : modern;
        if (!(reported instanceof List<?> list) || list.isEmpty() || list.size() > 3) return List.of();
        List<Face> faces = new ArrayList<>(list.size());
        for (Object item : list) {
            if (!(item instanceof List<?> face) || face.isEmpty()) return List.of();
            Object hands = modern == null ? face : face.get(0);
            if (!(hands instanceof List<?> handList) || handList.isEmpty() || handList.size() > 2) return List.of();
            int scales = SCALE_12;
            if (modern != null && face.size() > 1 && face.get(1) instanceof Number mask) scales = mask.intValue();
            faces.add(new Face(handList.size(), scales));
        }
        return List.copyOf(faces);
    }

    static boolean remoteHands(Object capabilities) {
        return capabilities instanceof Map<?, ?> fields && Boolean.TRUE.equals(field(fields, 4));
    }

    /** Contents the watch can show on its own (without the phone) on this dial. */
    static List<Integer> modesFor(Face face, int index) {
        List<Integer> modes = new ArrayList<>();
        if (index == 0) {
            modes.add(MODE_TIME);
            modes.add(MODE_WORLD);
            modes.add(MODE_DATE);
            modes.add(MODE_STEPS);
            return modes;
        }
        int scales = face.scales();
        if ((scales & (SCALE_12 | SCALE_24)) != 0) {
            modes.add(MODE_TIME);
            modes.add(MODE_WORLD);
        }
        if ((scales & SCALE_31) != 0) modes.add(MODE_DATE);
        if ((scales & SCALE_WEEKDAYS) != 0) modes.add(MODE_WEEKDAY);
        if ((scales & SCALE_100) != 0) modes.add(MODE_STEPS);
        if (modes.isEmpty()) modes.add(MODE_TIME);
        return modes;
    }

    static String modeName(int mode) {
        return switch (mode) {
            case MODE_TIME -> Text.get(R.string.mode_time);
            case MODE_WORLD -> Text.get(R.string.mode_world);
            case MODE_DATE -> Text.get(R.string.mode_date);
            case MODE_STEPS -> Text.get(R.string.mode_steps);
            case MODE_WEEKDAY -> Text.get(R.string.mode_weekday);
            default -> Text.get(R.string.mode_other, mode);
        };
    }

    static String faceName(int index) {
        return faceName(index, -1);
    }

    /** «Main dial», or a small dial by its hour position on the watch («Small dial at 6 o’clock») when known. */
    static String faceName(int index, int hour) {
        if (index == 0) return Text.get(R.string.calibration_main_dial);
        return hour < 0 ? Text.get(R.string.dial_small, index) : Text.get(R.string.dial_small_at, hour == 0 ? 12 : hour);
    }

    /** World time on the watch is the zone's offset ahead of local time, wrapped into a day: [hours, minutes]. */
    static List<Integer> timezonePayload(ZoneId world, ZoneId local, Instant now) {
        int worldMinutes = world.getRules().getOffset(now).getTotalSeconds() / 60;
        int localMinutes = local.getRules().getOffset(now).getTotalSeconds() / 60;
        int ahead = Math.floorMod(worldMinutes - localMinutes, 24 * 60);
        return List.of(ahead / 60, ahead % 60);
    }

    /** World-time cities: their time zones, and their names in {@link #cityName}. */
    static final String[] CITY_ZONES = {"America/New_York", "America/Sao_Paulo", "America/Los_Angeles", "Europe/London",
            "Europe/Lisbon", "Atlantic/Azores", "Europe/Madrid", "Europe/Paris", "Europe/Berlin", "Europe/Athens", "Asia/Dubai",
            "Africa/Luanda", "Africa/Maputo", "Atlantic/Cape_Verde", "Asia/Kolkata", "Asia/Macau", "Asia/Tokyo",
            "Australia/Sydney", "UTC"};
    private static final int[] CITY_NAMES = {R.string.city_new_york, R.string.city_sao_paulo, R.string.city_los_angeles,
            R.string.city_london, R.string.city_lisbon, R.string.city_azores, R.string.city_madrid, R.string.city_paris,
            R.string.city_berlin, R.string.city_athens, R.string.city_dubai, R.string.city_luanda, R.string.city_maputo,
            R.string.city_praia, R.string.city_new_delhi, R.string.city_macau, R.string.city_tokyo, R.string.city_sydney,
            R.string.city_utc};

    static String cityName(int index) { return Text.get(CITY_NAMES[index]); }

    static List<String> cityNames() {
        List<String> names = new ArrayList<>(CITY_NAMES.length);
        for (int i = 0; i < CITY_NAMES.length; i++) names.add(cityName(i));
        return names;
    }

    private static Object field(Map<?, ?> fields, int number) {
        Object value = fields.get((long) number);
        return value != null ? value : fields.get(number);
    }
}
