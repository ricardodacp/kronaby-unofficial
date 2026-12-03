package pt.ricardo.pulsowatch;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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
    static final String[] DAY_NAMES = {"Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom"};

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
                throw new IllegalArgumentException("Alarme inválido");
            }
        }

        String time() {
            return String.format(Locale.ROOT, "%02d:%02d", hour, minute);
        }

        String daysText() {
            if (days == ALL_DAYS) return "Todos os dias";
            if (days == WORKDAYS) return "Dias úteis";
            if (days == WEEKEND) return "Fim de semana";
            StringBuilder text = new StringBuilder();
            for (int day = 0; day < 7; day++) {
                if ((days & dayBit(day)) == 0) continue;
                if (text.length() > 0) text.append(", ");
                text.append(DAY_NAMES[day]);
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
            if (++count > MAX_ALARMS) throw new IllegalArgumentException("O relógio guarda até 8 alarmes");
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

    /** Get moving: a reminder after 60 min still, checked in a 10 min window, between two hours. Off = zeros. */
    static List<Integer> stillnessPayload(boolean enabled, int startHour, int endHour) {
        if (!enabled) return List.of(0, 0, 0, 0);
        if (startHour < 0 || startHour > 23 || endHour < 1 || endHour > 24 || startHour >= endHour) return null;
        return List.of(60, 10, startHour, endHour);
    }

    // ---------------------------------------------------------------- dials

    /** One dial: number of hands and the printed scales (cap field 21). Face 0 is the main dial. */
    record Face(int hands, int scales) { }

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
            case MODE_TIME -> "Horas";
            case MODE_WORLD -> "Hora mundial";
            case MODE_DATE -> "Data";
            case MODE_STEPS -> "Progresso de passos";
            case MODE_WEEKDAY -> "Dia da semana";
            default -> "Modo " + mode;
        };
    }

    static String faceName(int index) {
        return switch (index) {
            case 0 -> "Mostrador principal";
            case 1 -> "Mostrador pequeno 1";
            default -> "Mostrador pequeno " + index;
        };
    }

    /** World time on the watch is the zone's offset ahead of local time, wrapped into a day: [hours, minutes]. */
    static List<Integer> timezonePayload(ZoneId world, ZoneId local, Instant now) {
        int worldMinutes = world.getRules().getOffset(now).getTotalSeconds() / 60;
        int localMinutes = local.getRules().getOffset(now).getTotalSeconds() / 60;
        int ahead = Math.floorMod(worldMinutes - localMinutes, 24 * 60);
        return List.of(ahead / 60, ahead % 60);
    }

    static final String[][] CITIES = {
            {"Nova Iorque", "America/New_York"}, {"São Paulo", "America/Sao_Paulo"}, {"Los Angeles", "America/Los_Angeles"},
            {"Londres", "Europe/London"}, {"Lisboa", "Europe/Lisbon"}, {"Açores", "Atlantic/Azores"}, {"Madrid", "Europe/Madrid"},
            {"Paris", "Europe/Paris"}, {"Berlim", "Europe/Berlin"}, {"Atenas", "Europe/Athens"}, {"Dubai", "Asia/Dubai"},
            {"Luanda", "Africa/Luanda"}, {"Maputo", "Africa/Maputo"}, {"Praia", "Atlantic/Cape_Verde"},
            {"Índia (Nova Deli)", "Asia/Kolkata"}, {"Macau", "Asia/Macau"}, {"Tóquio", "Asia/Tokyo"}, {"Sydney", "Australia/Sydney"},
            {"UTC", "UTC"},
    };

    private static Object field(Map<?, ?> fields, int number) {
        Object value = fields.get((long) number);
        return value != null ? value : fields.get(number);
    }
}
